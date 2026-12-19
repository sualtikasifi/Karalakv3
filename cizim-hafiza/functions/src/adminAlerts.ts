/**
 * Pushes to the developer's own phones: an alert when something should not wait until the panel is next opened (a
 * scheduled job failed or went quiet, the review queue piled up, the economy watchdog found something) and a short digest
 * every morning. Rule-based and free: Firestore reads and FCM sends, nothing paid. The thresholds are the panel
 * dashboard's own (the app's presentation/reports/console/DashboardAlerts.kt), so a push means the dashboard shows it too.
 *
 *  - adminDevices/{id}  the phones signed up in the panel's "Telefon uyarıları" tool: {token, name, alerts, digest, updatedAt}.
 *  - adminAlerts/state  when each alert last went out (a stuck problem is one push per cooldown, not one an hour) and the
 *                       last 50 alerts, which the panel lists. Written by the jobs only.
 *
 * It all runs from the hourly admin-watch task, which looks at what the jobs left behind instead of being told by each: a
 * job that crashed before it could say anything still left its adminJobs record (or stopped refreshing it), and what the
 * economy watchdog found at four in the night waits for the morning instead of waking the phone. The Cloudflare worker
 * watches admin-watch in turn (worker/duel-push/src/admin.js, watchGithub): if GitHub stopped running the schedule,
 * nothing here would run to say so.
 */
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";
import { ANR_LIMIT, CRASH_LIMIT, VITALS } from "./playVitals";
import { SUMMARY as REVIEWS_SUMMARY } from "./playReviews";
import { GROWTH } from "./playGrowth";

type Db = admin.firestore.Firestore;

const HOUR = 3_600_000;
const DAY = 24 * HOUR;

export const DEVICES = "adminDevices";
export const STATE = "adminAlerts/state";
/** More phones than this is a mistake: only the first ones are sent to. */
export const MAX_DEVICES = 10;
export const LOG_SIZE = 50;
export const DEFAULT_COOLDOWN_HOURS = 12;
/** How long a sent key is remembered: past every cooldown. */
const KEEP_SENT_MS = 8 * DAY;

/** The dashboard's thresholds (DashboardAlerts.kt QUEUE_CRITICAL, REPORTS_CRITICAL, DROP_WARN). */
export const QUEUE_CRITICAL = 50;
export const REPORTS_CRITICAL = 10;
export const DROP_WARN = 0.3;
/** The digest goes out once a day from this hour on (Istanbul time); the hourly run at :47 makes it 09:47. */
export const DIGEST_HOUR = 9;
/** An economy watch older than this is not news any more. */
const ECON_FRESH_MS = 26 * HOUR;
/** The hourly review run, and the nightly vitals, older than this are not news either. */
const REVIEWS_FRESH_MS = 3 * HOUR;
const VITALS_FRESH_MS = 30 * HOUR;

export interface AdminAlert {
  /** Same key, same problem: it goes out once per cooldown however often it is found. */
  key: string;
  title: string;
  body: string;
  /** The developer panel tab the notification opens (a ReportsTab name in the app). */
  tab?: string;
  cooldownHours?: number;
  /** The morning digest: goes to the phones that asked for it, and is not held back by the quiet hours. */
  digest?: boolean;
}

export interface AlertLogEntry {
  at: number;
  key: string;
  title: string;
  body: string;
  tab: string;
  digest: boolean;
  /** How many phones took it (0 when none is signed up). */
  sent: number;
  error?: string;
}

export interface Phone { id: string; token: string; alerts: boolean; digest: boolean }

/** Sends one data message to some phones; says how many took it and which tokens are dead (the app was removed). */
export type Sender = (tokens: string[], data: Record<string, string>) => Promise<{ sent: number; dead: string[] }>;

const DEAD_TOKEN = new Set(["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]);

export function fcmSender(messaging: admin.messaging.Messaging = admin.messaging()): Sender {
  return async (tokens, data) => {
    if (tokens.length === 0) return { sent: 0, dead: [] };
    // Data-only and high priority, like the other pushes: the app builds the notification itself, on its own channel.
    const res = await messaging.sendEachForMulticast({ tokens, data, android: { priority: "high" } });
    const dead = res.responses.flatMap((r, i) => (r.error && DEAD_TOKEN.has(r.error.code) ? [tokens[i]] : []));
    return { sent: res.successCount, dead };
  };
}

const num = (v: unknown): number => (typeof v === "number" && Number.isFinite(v) ? v : 0);
const str = (v: unknown): string => (typeof v === "string" ? v : "");
const clip = (s: string, n: number): string => (s.length > n ? s.slice(0, n - 1) + "…" : s);
const millis = (v: unknown): number =>
  v && typeof (v as admin.firestore.Timestamp).toMillis === "function" ? (v as admin.firestore.Timestamp).toMillis() : num(v);

/** 12.345: Turkish grouping. */
export function fmt(n: number): string {
  return Math.round(n).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
}

/** 1.234,56: micros of a currency, the Turkish way. */
export function money(micros: number): string {
  const [whole, cents] = (Math.max(0, micros) / 1_000_000).toFixed(2).split(".");
  return `${fmt(Number(whole))},${cents}`;
}

const pct = (x: number): string => `%${Math.round(x * 100)}`;

/** The hour in Istanbul (UTC+3 all year: no daylight saving since 2016). */
export function istanbulHour(ms: number): number {
  return new Date(ms + 3 * HOUR).getUTCHours();
}

/** The Istanbul calendar day of [ms], as 2026-12-18. */
export function istanbulDay(ms: number): string {
  return new Date(ms + 3 * HOUR).toISOString().slice(0, 10);
}

/** 00:00–08:00 in Istanbul: an alert waits for the morning instead of waking the phone. */
export function quietHours(ms: number): boolean {
  return istanbulHour(ms) < 8;
}

/** "3 saattir", "2 gündür" */
export function since(ms: number): string {
  const hours = Math.floor(ms / HOUR);
  return hours < 48 ? `${Math.max(1, hours)} saattir` : `${Math.floor(hours / 24)} gündür`;
}

const MONTHS = ["Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"];

/** 2026-12-17 → "17 Aralık". */
export function trDay(day: string): string {
  const [, m, d] = day.split("-").map(Number);
  return `${d} ${MONTHS[(m - 1) % 12] ?? ""}`.trim();
}

function shiftDay(day: string, delta: number): string {
  return new Date(Date.parse(`${day}T00:00:00Z`) + delta * DAY).toISOString().slice(0, 10);
}

// ---------------------------------------------------------------- sending

/** Pure: the alerts that go out now: one per key, not again within its cooldown, and in the quiet hours only the digest. */
export function dueAlerts(alerts: AdminAlert[], sent: Record<string, number>, now: number): AdminAlert[] {
  const seen = new Set<string>();
  const quiet = quietHours(now);
  return alerts.filter((a) => {
    if (seen.has(a.key)) return false;
    seen.add(a.key);
    if (quiet && !a.digest) return false;
    const last = sent[a.key];
    return last === undefined || now - last >= (a.cooldownHours ?? DEFAULT_COOLDOWN_HOURS) * HOUR;
  });
}

/** Pure: the data message a phone gets (FCM data values are strings only). */
export function alertMessage(a: AdminAlert): Record<string, string> {
  return { type: "admin_alert", key: a.key, title: clip(a.title, 80), body: clip(a.body, 1000), tab: a.tab ?? "", digest: a.digest ? "1" : "0" };
}

/** Pure: the signed-up phones that have a token. */
export function parsePhones(docs: Array<{ id: string; data: Record<string, unknown> }>): Phone[] {
  return docs
    .map(({ id, data }) => ({ id, token: str(data.token), alerts: data.alerts === true, digest: data.digest === true }))
    .filter((p) => p.token.length > 0);
}

function sentMap(v: unknown, now: number): Record<string, number> {
  const out: Record<string, number> = {};
  if (v && typeof v === "object") {
    for (const [k, t] of Object.entries(v as Record<string, unknown>)) if (num(t) > 0 && now - num(t) < KEEP_SENT_MS) out[k] = num(t);
  }
  return out;
}

const logOf = (v: unknown): AlertLogEntry[] =>
  Array.isArray(v) ? (v.filter((e) => e && typeof e === "object") as AlertLogEntry[]) : [];

/**
 * Sends the [alerts] that are due to the phones that asked for them, remembers them (the cooldowns, the panel's log) and
 * forgets the phones whose token is dead. With no phone signed up an alert is still logged, so the panel shows it; one that
 * could not be sent is logged with the error and tried again on the next run.
 */
export async function sendAdminAlerts(db: Db, alerts: AdminAlert[], now: number, send?: Sender): Promise<{ due: number; sent: number }> {
  if (alerts.length === 0) return { due: 0, sent: 0 };
  const ref = db.doc(STATE);
  const snap = await ref.get();
  const sent = sentMap(snap.get("sent"), now);
  const due = dueAlerts(alerts, sent, now);
  if (due.length === 0) return { due: 0, sent: 0 };
  const devices = await db.collection(DEVICES).limit(MAX_DEVICES).get();
  const phones = parsePhones(devices.docs.map((d) => ({ id: d.id, data: (d.data() ?? {}) as Record<string, unknown> })));
  const sender = send ?? fcmSender();
  const dead = new Set<string>();
  const log = logOf(snap.get("log"));
  let total = 0;
  for (const a of due) {
    const tokens = phones.filter((p) => (a.digest ? p.digest : p.alerts) && !dead.has(p.token)).map((p) => p.token);
    const entry: AlertLogEntry = { at: now, key: a.key, title: a.title, body: a.body, tab: a.tab ?? "", digest: !!a.digest, sent: 0 };
    try {
      const r = await sender(tokens, alertMessage(a));
      entry.sent = r.sent;
      r.dead.forEach((t) => dead.add(t));
      sent[a.key] = now;
    } catch (e) {
      entry.error = String(e instanceof Error ? e.message : e).slice(0, 200);
      logger.error(`Alert ${a.key} could not be sent`, e);
    }
    total += entry.sent;
    log.unshift(entry);
  }
  await ref.set({ sent, log: log.slice(0, LOG_SIZE), updatedAt: now });
  for (const p of phones) {
    if (dead.has(p.token)) await db.doc(`${DEVICES}/${p.id}`).delete().catch((e) => logger.warn(`Could not forget phone ${p.id}`, e));
  }
  return { due: due.length, sent: total };
}

// ---------------------------------------------------------------- what is worth an alert

/**
 * The scheduled jobs whose adminJobs record is watched: the panel's name for each (AdminPanels.kt JOBS) and how long it may
 * be quiet. The worker's run every five minutes (notify-duels); the panel's commands every five minutes on the worker and
 * hourly on GitHub; the hourly ones on GitHub's cron, which runs late at busy times; the nightly ones once a day.
 */
export const JOBS: Record<string, { label: string; maxQuietHours: number }> = {
  "notify-duels": { label: "Düello bildirimi", maxQuietHours: 1 },
  "process-admin-commands": { label: "Panel komutları", maxQuietHours: 2 },
  "build-global-leaderboard": { label: "Küresel lig özeti", maxQuietHours: 4 },
  "refresh-coupons": { label: "Yeni kupon bildirimi", maxQuietHours: 4 },
  "prune-coupons": { label: "Eski kuponların silinmesi", maxQuietHours: 36 },
  "rollup-stats": { label: "Günlük istatistik özeti", maxQuietHours: 36 },
  "cleanup-abandoned-rooms": { label: "Oda ve düello temizliği", maxQuietHours: 36 },
  "finalize-league-period": { label: "Lig dönemi kapanışı", maxQuietHours: 36 },
  "grant-referral-rewards": { label: "Davet ödülleri", maxQuietHours: 36 },
  "process-deletions": { label: "Hesap silme talepleri", maxQuietHours: 36 },
  "economy-watch": { label: "Ekonomi bekçisi", maxQuietHours: 36 },
  "play-reviews": { label: "Play yorumları", maxQuietHours: 4 },
  "play-vitals": { label: "Play çökme ve ANR verisi", maxQuietHours: 36 },
  "play-growth": { label: "Büyüme verileri", maxQuietHours: 36 },
};

export interface JobRecord { name: string; lastRunAt: number; ok: boolean | null; error: string }

/** Pure: a job that failed, or stopped running (the dashboard's "Arka plan işi" warnings). A job that never ran is left out. */
export function jobAlerts(jobs: JobRecord[], now: number): AdminAlert[] {
  const out: AdminAlert[] = [];
  for (const j of jobs) {
    const spec = JOBS[j.name];
    if (!spec || j.lastRunAt <= 0) continue;
    if (j.ok === false) {
      // a nightly job stays failed until the next night: one push for it, not one every few hours
      const cooldownHours = spec.maxQuietHours >= 24 ? 20 : 6;
      out.push({ key: `job-${j.name}`, title: "Arka plan işi hata verdi", body: `${spec.label}: ${clip(j.error.trim() || "hata", 200)}`, tab: "Jobs", cooldownHours });
    } else if (now - j.lastRunAt > spec.maxQuietHours * HOUR) {
      out.push({ key: `stale-${j.name}`, title: "Arka plan işi çalışmıyor", body: `${spec.label} ${since(now - j.lastRunAt)} çalışmıyor.`, tab: "Jobs", cooldownHours: 24 });
    }
  }
  return out;
}

/** Pure: the review queue or the drawing reports piled up past the dashboard's critical mark. */
export function backlogAlerts(queue: number | null, reports: number | null): AdminAlert[] {
  const out: AdminAlert[] = [];
  if (queue !== null && queue >= QUEUE_CRITICAL) {
    out.push({ key: "queue", title: "Onay kuyruğu birikti", body: `${fmt(queue)} tur karar bekliyor.`, tab: "Queue", cooldownHours: 12 });
  }
  if (reports !== null && reports >= REPORTS_CRITICAL) {
    out.push({ key: "reports", title: "Çizim şikayetleri birikti", body: `${fmt(reports)} şikayet karara bağlanmayı bekliyor.`, tab: "Reports", cooldownHours: 12 });
  }
  return out;
}

/**
 * Pure: what the night's economy watch found that is worth a push: the new and reopened findings of medium and high weight
 * (econWatch/summary.alerts, most severe first). The low ones wait for the panel and the digest's count. One push per run.
 */
export function economyAlert(summary: Record<string, unknown> | undefined, now: number): AdminAlert | null {
  const at = num(summary?.lastRunAt);
  if (!at || now - at > ECON_FRESH_MS) return null;
  const items = (Array.isArray(summary?.alerts) ? summary?.alerts : []) as Array<Record<string, unknown>>;
  const worth = items.filter((a) => a && (a.severity === "high" || a.severity === "medium"));
  if (worth.length === 0) return null;
  const high = worth.some((a) => a.severity === "high");
  const total = Math.max(num(summary?.newAlerts), items.length);
  const lines = worth.slice(0, 3).map((a) => `• ${clip(str(a.title), 120)}`);
  if (total > lines.length) lines.push(`Toplam ${fmt(total)} yeni veya yeniden açılan bulgu.`);
  return {
    key: `econ-${at}`,
    title: high ? "Ekonomi bekçisi: yüksek önemde bulgu" : "Ekonomi bekçisi: yeni bulgu",
    body: lines.join("\n"),
    tab: "EconWatch",
    cooldownHours: 48,
  };
}

/** 0.0109 → "%1,09". */
export const rate = (x: number): string => `%${(x * 100).toFixed(2).replace(".", ",")}`;

/**
 * Pure: Play reviews that wait for the developer's reply (playMeta/reviews, left by the play-reviews run just before):
 * the newest ones, once per new review at the top (and again two days on, while they still wait).
 */
export function reviewsAlert(summary: Record<string, unknown> | undefined, now: number): AdminAlert | null {
  const at = num(summary?.lastRunAt);
  if (!at || now - at > REVIEWS_FRESH_MS) return null;
  const pending = num(summary?.pending);
  const newest = (Array.isArray(summary?.newest) ? summary?.newest : []) as Array<Record<string, unknown>>;
  if (pending <= 0 || newest.length === 0 || !str(newest[0]?.id)) return null;
  const lines = newest.slice(0, 3).map((r) => `${"★".repeat(Math.max(1, Math.min(5, num(r.stars))))} ${clip(str(r.text).replace(/\s+/g, " "), 110)}`);
  if (pending > lines.length) lines.push(`Toplam ${fmt(pending)} yorum bekliyor.`);
  return {
    key: `reviews-${str(newest[0].id)}`,
    title: pending === 1 ? "Play: bir yorum yanıt bekliyor" : `Play: ${fmt(pending)} yorum yanıt bekliyor`,
    body: lines.join("\n"),
    tab: "PlayReviews",
    cooldownHours: 48,
  };
}

/** Pure: the night's vitals: a rate over Google's limit (every three days while it lasts), and each GitHub issue opened. */
export function vitalsAlerts(summary: Record<string, unknown> | undefined, now: number): AdminAlert[] {
  const at = num(summary?.lastRunAt);
  if (!at || now - at > VITALS_FRESH_MS) return [];
  const out: AdminAlert[] = [];
  const latest = (part: unknown): number | null => {
    const v = (part as { latest?: unknown } | null)?.latest;
    return typeof v === "number" && Number.isFinite(v) ? v : null;
  };
  const crash = latest(summary?.crash);
  if (crash !== null && crash > CRASH_LIMIT) {
    out.push({
      key: "vitals-crash", title: "Play: çökme oranı sınırın üstünde", tab: "Vitals", cooldownHours: 72,
      body: `Oyuncuların gördüğü çökme oranı (28 gün) ${rate(crash)}; Google'ın sınırı ${rate(CRASH_LIMIT)}. Sürerse Play mağazada uyarı gösterir ve uygulamayı geri plana atabilir.`,
    });
  }
  const anr = latest(summary?.anr);
  if (anr !== null && anr > ANR_LIMIT) {
    out.push({
      key: "vitals-anr", title: "Play: donma (ANR) oranı sınırın üstünde", tab: "Vitals", cooldownHours: 72,
      body: `Oyuncuların gördüğü ANR oranı (28 gün) ${rate(anr)}; Google'ın sınırı ${rate(ANR_LIMIT)}. Sürerse Play mağazada uyarı gösterir ve uygulamayı geri plana atabilir.`,
    });
  }
  for (const f of (Array.isArray(summary?.newFiled) ? summary?.newFiled : []) as Array<Record<string, unknown>>) {
    if (!num(f?.number)) continue;
    out.push({
      key: `vitals-filed-${num(f.number)}`, title: "Yeni çökme kaydı açıldı", tab: "Vitals", cooldownHours: 24 * 7,
      body: clip(`#${num(f.number)} ${str(f.title)}`, 300),
    });
  }
  return out;
}

// ---------------------------------------------------------------- the morning digest

export interface DayFigures {
  day: string;
  players: number;
  newPlayers: number;
  games: number;
  revMicros: number;
  d1Return: number | null;
  /** How often each currency was reported (revcur__<CODE>), to name the revenue's. */
  currencies: Record<string, number>;
}

/** Pure: one adminSummary document → the digest's figures (the panel's own sums: ConsoleData.games, revenueMicros). */
export function dayFigures(day: string, d: Record<string, unknown>): DayFigures {
  const counts = (d.counts && typeof d.counts === "object" ? d.counts : {}) as Record<string, unknown>;
  let games = 0;
  let revMicros = 0;
  const currencies: Record<string, number> = {};
  for (const [k, v] of Object.entries(counts)) {
    if (k.startsWith("games__finished__")) games += num(v);
    else if (k.startsWith("rev__") && k.endsWith("__micros")) revMicros += num(v);
    else if (k.startsWith("revcur__")) currencies[k.slice("revcur__".length)] = (currencies[k.slice("revcur__".length)] ?? 0) + num(v);
  }
  return {
    day, players: num(d.players), newPlayers: num(d.newPlayers), games, revMicros,
    d1Return: typeof d.d1Return === "number" ? d.d1Return : null, currencies,
  };
}

/** How far [now] is below [base], 0..1 (DashboardAlerts.drop). */
export function drop(now: number, base: number): number {
  return base <= 0 ? 0 : Math.min(1, Math.max(0, (base - now) / base));
}

export interface DigestInput {
  /** The UTC day the digest is about (yesterday). */
  day: string;
  /** That day and up to seven before it, any order; a day that was never rolled up is simply missing. */
  days: DayFigures[];
  pending: { queue: number | null; daily: number | null; reports: number | null; feedback: number | null };
  econOpen: { high: number; medium: number; low: number } | null;
  /** The jobs that failed or stopped (jobAlerts' texts). */
  problems: string[];
  /** Play reviews: waiting for a reply, and the week's count and average. */
  reviews?: { pending: number; count: number; avg: number } | null;
  /** Play's 28-day perceived crash and ANR rates. */
  vitals?: { crash: number | null; anr: number | null } | null;
  /** The latest day of Play's install report (it comes a few days late) and of Google Analytics (yesterday, as a rule). */
  growth?: { play: { d: string; installs: number; uninstalls: number } | null; ga4: { d: string; active: number; newUsers: number } | null } | null;
}

/** Pure: the morning digest: yesterday in figures, what is waiting, what is wrong. */
export function digestAlert(input: DigestInput, now: number): AdminAlert {
  const lines: string[] = [];
  const y = input.days.find((d) => d.day === input.day);
  const before = input.days.filter((d) => d.day < input.day).sort((a, b) => (a.day < b.day ? -1 : 1)).slice(-7);
  if (y) {
    const currencies: Record<string, number> = {};
    for (const d of input.days) for (const [c, n] of Object.entries(d.currencies)) currencies[c] = (currencies[c] ?? 0) + n;
    const currency = Object.entries(currencies).sort((a, b) => b[1] - a[1])[0]?.[0];
    const revenue = y.revMicros > 0 ? ` · ${money(y.revMicros)}${currency ? ` ${currency}` : ""} reklam` : "";
    lines.push(`Dün ${fmt(y.players)} oyuncu (${fmt(y.newPlayers)} yeni) · ${fmt(y.games)} oyun${revenue}`);
    if (y.d1Return !== null) lines.push(`Ertesi gün dönen oyuncu: ${pct(y.d1Return)}`);
    // against the week before, as on the dashboard: only when there are a few days to compare with
    if (before.length >= 3) {
      const avg = (rows: DayFigures[], f: (d: DayFigures) => number) => rows.reduce((s, d) => s + f(d), 0) / rows.length;
      const falls: string[] = [];
      const players = drop(y.players, avg(before, (d) => d.players));
      if (players >= DROP_WARN) falls.push(`oyuncu ${pct(players)}`);
      const revenueFall = drop(y.revMicros, avg(before, (d) => d.revMicros));
      if (revenueFall >= DROP_WARN) falls.push(`reklam geliri ${pct(revenueFall)}`);
      const withReturn = before.filter((d) => d.d1Return !== null);
      if (y.d1Return !== null && withReturn.length >= 3) {
        const returns = drop(y.d1Return, avg(withReturn, (d) => d.d1Return ?? 0));
        if (returns >= DROP_WARN) falls.push(`ertesi gün dönüş ${pct(returns)}`);
      }
      if (falls.length > 0) lines.push(`Dikkat, önceki 7 güne göre düşüş: ${falls.join(", ")}.`);
    }
  } else {
    lines.push("Dünün istatistik özeti yok: gece istatistik işi çalışmamış olabilir.");
  }
  const g = input.growth;
  const growth = [
    g?.play ? `Play ${trDay(g.play.d)}: ${fmt(g.play.installs)} yükleme, ${fmt(g.play.uninstalls)} kaldırma` : "",
    g?.ga4 ? `Analytics ${trDay(g.ga4.d)}: ${fmt(g.ga4.active)} aktif, ${fmt(g.ga4.newUsers)} yeni kullanıcı` : "",
  ].filter(Boolean);
  if (growth.length > 0) lines.push(growth.join(" · "));
  const p = input.pending;
  const waiting = [
    p.queue ? `${fmt(p.queue)} tur` : "",
    p.daily ? `${fmt(p.daily)} günlük meydan okuma` : "",
    p.reports ? `${fmt(p.reports)} şikayet` : "",
    p.feedback ? `${fmt(p.feedback)} geri bildirim` : "",
    input.reviews?.pending ? `${fmt(input.reviews.pending)} Play yorumu` : "",
  ].filter(Boolean);
  lines.push(waiting.length > 0 ? `Bekleyen: ${waiting.join(" · ")}` : "Bekleyen iş yok.");
  if (input.reviews && input.reviews.count > 0) {
    lines.push(`Play yorumları (7 gün): ${fmt(input.reviews.count)} yorum, ortalama ${input.reviews.avg.toFixed(1).replace(".", ",")} yıldız`);
  }
  const v = input.vitals;
  if (v && (v.crash !== null || v.anr !== null)) {
    const over = (v.crash ?? 0) > CRASH_LIMIT || (v.anr ?? 0) > ANR_LIMIT;
    lines.push(`${over ? "Dikkat, " : ""}Çökme ${v.crash !== null ? rate(v.crash) : "?"} · ANR ${v.anr !== null ? rate(v.anr) : "?"} (28 gün; sınır ${rate(CRASH_LIMIT)} / ${rate(ANR_LIMIT)})`);
  }
  const e = input.econOpen;
  if (e && e.high + e.medium + e.low > 0) {
    const parts = [e.high ? `${e.high} yüksek` : "", e.medium ? `${e.medium} orta` : "", e.low ? `${e.low} düşük` : ""].filter(Boolean);
    lines.push(`Ekonomi bekçisi: ${parts.join(", ")} önemde açık bulgu`);
  }
  lines.push(input.problems.length > 0 ? `Sorun: ${input.problems.slice(0, 3).join(" · ")}` : "Arka plan işleri yolunda.");
  return {
    key: `digest-${istanbulDay(now)}`,
    title: `Sabah özeti · ${trDay(input.day)}`,
    body: lines.join("\n"),
    tab: "Dashboard",
    cooldownHours: 20,
    digest: true,
  };
}

// ---------------------------------------------------------------- the jobs

async function countOf(db: Db, path: string, where?: [string, admin.firestore.WhereFilterOp, unknown]): Promise<number | null> {
  try {
    const q = where ? db.collection(path).where(...where) : db.collection(path);
    return (await q.count().get()).data().count;
  } catch (e) {
    logger.warn(`Counting ${path} failed`, e);
    return null;
  }
}

interface Watched {
  jobs: JobRecord[];
  econ: Record<string, unknown> | undefined;
  queue: number | null;
  reports: number | null;
  reviews: Record<string, unknown> | undefined;
  vitals: Record<string, unknown> | undefined;
}

/** What every run looks at: the jobs' records, the economy watch's, reviews' and vitals' summaries and the two backlogs (about 20 reads). */
async function look(db: Db): Promise<Watched> {
  const [jobs, econ, queue, reports, reviews, vitals] = await Promise.all([
    db.collection("adminJobs").get(),
    db.doc("econWatch/summary").get(),
    countOf(db, "pendingRuns"),
    countOf(db, "drawingReports"),
    db.doc(REVIEWS_SUMMARY).get(),
    db.doc(VITALS).get(),
  ]);
  return {
    jobs: jobs.docs.map((d) => ({
      name: d.id,
      lastRunAt: millis(d.get("lastRunAt")),
      ok: typeof d.get("ok") === "boolean" ? (d.get("ok") as boolean) : null,
      error: str(d.get("error")),
    })),
    econ: econ.data() as Record<string, unknown> | undefined,
    queue,
    reports,
    reviews: reviews.data() as Record<string, unknown> | undefined,
    vitals: vitals.data() as Record<string, unknown> | undefined,
  };
}

/** Pure: the digest's Play lines from the three summaries; a summary from before yesterday says nothing. */
export function playDigest(
  reviews: Record<string, unknown> | undefined,
  vitals: Record<string, unknown> | undefined,
  growth: Record<string, unknown> | undefined,
  now: number,
): Pick<DigestInput, "reviews" | "vitals" | "growth"> {
  const fresh = (d: Record<string, unknown> | undefined, ms: number) => !!d && now - num(d.lastRunAt) <= ms;
  const week = (reviews?.week ?? {}) as Record<string, unknown>;
  const latest = (part: unknown): number | null => {
    const x = (part as { latest?: unknown } | null)?.latest;
    return typeof x === "number" && Number.isFinite(x) ? x : null;
  };
  const lastOf = (part: unknown): Record<string, unknown> | null => {
    const days = ((part ?? {}) as { days?: unknown }).days;
    return Array.isArray(days) && days.length > 0 ? (days[days.length - 1] as Record<string, unknown>) : null;
  };
  const play = fresh(growth, 2 * DAY) ? lastOf(growth?.play) : null;
  const ga4 = fresh(growth, 2 * DAY) ? lastOf(growth?.ga4) : null;
  return {
    reviews: fresh(reviews, DAY) && !(reviews?.setup as { needed?: boolean } | null)?.needed
      ? { pending: num(reviews?.pending), count: num(week.count), avg: num(week.avg) }
      : null,
    vitals: fresh(vitals, 2 * DAY) ? { crash: latest(vitals?.crash), anr: latest(vitals?.anr) } : null,
    growth: play || ga4 ? {
      play: play ? { d: str(play.d), installs: num(play.installs), uninstalls: num(play.uninstalls) } : null,
      // the property's own day: yesterday, or the day before in a time zone behind ours; older is not news
      ga4: ga4 && str(ga4.d) >= new Date(now - 3 * DAY).toISOString().slice(0, 10)
        ? { d: str(ga4.d), active: num(ga4.active), newUsers: num(ga4.newUsers) }
        : null,
    } : null,
  };
}

/** The digest for the morning of [now]: yesterday's roll-up with the week before it, and what waits (about 15 reads more). */
async function buildDigest(db: Db, now: number, w: Watched): Promise<AdminAlert> {
  const day = new Date(now - DAY).toISOString().slice(0, 10);
  const [summaries, daily, feedbackAll, feedbackSeen, growth] = await Promise.all([
    db.collection("adminSummary").where("day", ">=", shiftDay(day, -7)).where("day", "<=", day).get(),
    countOf(db, "pendingDailyChallenges"),
    countOf(db, "bugReports"),
    // an unseen report has no seenAtMillis at all: all of them, minus those that have one (BugReportRepositoryImpl.unseenCount)
    countOf(db, "bugReports", ["seenAtMillis", ">", 0]),
    db.doc(GROWTH).get(),
  ]);
  const open = w.econ?.open as Record<string, unknown> | undefined;
  return digestAlert({
    day,
    days: summaries.docs.map((d) => dayFigures(str(d.get("day")) || d.id, (d.data() ?? {}) as Record<string, unknown>)),
    pending: {
      queue: w.queue,
      daily,
      reports: w.reports,
      feedback: feedbackAll !== null && feedbackSeen !== null ? Math.max(0, feedbackAll - feedbackSeen) : null,
    },
    econOpen: open ? { high: num(open.high), medium: num(open.medium), low: num(open.low) } : null,
    problems: jobAlerts(w.jobs, now).map((a) => a.body),
    ...playDigest(w.reviews, w.vitals, growth.data() as Record<string, unknown> | undefined, now),
  }, now);
}

/**
 * Hourly (with the panel's commands, at :47): the alerts that are due, and once a day from 09:00 in Istanbul the morning
 * digest. Nothing is pushed between midnight and eight; what is still true then goes out on the first run after.
 */
export async function runAdminWatch(db: Db = admin.firestore(), now = Date.now(), send?: Sender): Promise<{ due: number; sent: number }> {
  const w = await look(db);
  const alerts: AdminAlert[] = [...jobAlerts(w.jobs, now), ...backlogAlerts(w.queue, w.reports), ...vitalsAlerts(w.vitals, now)];
  const econ = economyAlert(w.econ, now);
  if (econ) alerts.push(econ);
  const reviews = reviewsAlert(w.reviews, now);
  if (reviews) alerts.push(reviews);
  if (istanbulHour(now) >= DIGEST_HOUR) {
    const sent = (await db.doc(STATE).get()).get("sent") as Record<string, unknown> | undefined;
    if (!num(sent?.[`digest-${istanbulDay(now)}`])) alerts.push(await buildDigest(db, now, w));
  }
  const result = await sendAdminAlerts(db, alerts, now, send);
  logger.info(`admin-watch: ${alerts.length} alert(s) found, ${result.due} due, sent to ${result.sent} phone(s)`);
  return result;
}

/** By hand (the workflow's "admin-digest"): the morning digest now, whatever the hour and whether it went out today. */
export async function runAdminDigest(db: Db = admin.firestore(), now = Date.now(), send?: Sender): Promise<{ due: number; sent: number }> {
  const digest = await buildDigest(db, now, await look(db));
  return sendAdminAlerts(db, [{ ...digest, key: `digest-manual-${now}`, cooldownHours: 0 }], now, send);
}
