/**
 * What the developer panel asks of the server side, run from functions/src/cli.ts on a GitHub Actions runner:
 *  - process-admin-commands: the requests the panel writes to adminCommands (a gift of gold or XP to one player, a push
 *    to everyone) and the XP events planned ahead (xpEventPlans);
 *  - rollup-stats: folds each day's adminStats rows into one small adminSummary document, so the panel reads 14
 *    documents instead of thousands of device rows (Firestore's free tier allows 50,000 reads a day).
 */
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";
import { adNumbers, isAdOutlier } from "./watchdog";

const MAX_DEVICE_ROWS = 5000;
const MAX_DEVICE_EVENTS = 2000;
/** Firestore-read counters (rd__*, see ReadMeter.kt) run far past the event scale. */
const MAX_DEVICE_READS = 500_000;
/** 20 units of the account currency in one day from one device. */
const MAX_DEVICE_REVENUE_MICROS = 20_000_000;
/** The push topic every app with notifications on (and not a child account) subscribes to — see BroadcastTopic.kt. */
export const BROADCAST_TOPIC = "news";
/**
 * The topics the app also joins (BroadcastTopic.kt): `news_<language>` for its language, `seen_v1` as the mark of an app
 * version that keeps the weekly topics, and `seen_<ISO week>` for the weeks it has been opened in (this one and the last).
 */
export const BROADCAST_LANGS = ["tr", "en", "pt", "es"] as const;
export const SEEN_MARKER = "seen_v1";
const MAX_GRANT = 100_000;

/** What one device can plausibly add to a counter in a day (the same limits as the panel's own ConsoleData.kt had). */
export function capPerDevice(key: string, value: unknown): number {
  const n = typeof value === "number" && Number.isFinite(value) ? value : 0;
  const cap = key.endsWith("__micros") ? MAX_DEVICE_REVENUE_MICROS : key.startsWith("rd__") ? MAX_DEVICE_READS : MAX_DEVICE_EVENTS;
  return Math.min(Math.max(n, 0), cap);
}

/** Share of [before] that is also in [after], 0..1, or null when nobody was there to come back. */
export function returnRate(before: ReadonlySet<string>, after: ReadonlySet<string>): number | null {
  if (before.size === 0) return null;
  let back = 0;
  for (const uid of before) if (after.has(uid)) back++;
  return Math.round((back / before.size) * 1000) / 1000;
}

function isoDay(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function shiftDay(day: string, delta: number): string {
  const d = new Date(`${day}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + delta);
  return isoDay(d);
}

// ------------------------------------------------------------------ broadcast planning

export interface BroadcastText {
  title: string;
  body: string;
}

/** One send: to a topic or to a topic condition, with the text that group reads. */
export interface BroadcastSend {
  topic?: string;
  condition?: string;
  title: string;
  body: string;
  /** What this send is, for the log. */
  label: string;
}

/** The week topic for [date]: seen_<ISO week-based year>w<week>, e.g. seen_2026w45 (the same name the app subscribes to). */
export function weekTopic(date: Date): string {
  // ISO 8601: the week belongs to the year of its Thursday
  const d = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate()));
  const day = d.getUTCDay() || 7;
  d.setUTCDate(d.getUTCDate() + 4 - day);
  const yearStart = Date.UTC(d.getUTCFullYear(), 0, 1);
  const week = Math.ceil(((d.getTime() - yearStart) / 86_400_000 + 1) / 7);
  return `seen_${d.getUTCFullYear()}w${String(week).padStart(2, "0")}`;
}

function cleanText(v: unknown): BroadcastText | null {
  const o = v as { title?: unknown; body?: unknown } | null | undefined;
  const title = String(o?.title ?? "").trim().slice(0, 60);
  const body = String(o?.body ?? "").trim().slice(0, 200);
  return title && body ? { title, body } : null;
}

/**
 * Turns one broadcast command into the sends it needs. A command with no per-language texts and for everyone is the old
 * single send to the `news` topic. Otherwise each language that has a text is sent its own to the devices in its language
 * topic; unless [fallback] is off, the Turkish text also goes to everyone else in `news` (languages without a text, and app
 * versions from before the language topics). `audience: "lapsed"` keeps to devices that report the weekly topics but were
 * not opened this week or last (there is no room in a topic condition for a fallback too, so none is sent then).
 * A condition holds at most five topics; every one built here stays within that.
 */
export function planBroadcast(cmd: {
  title?: unknown; body?: unknown; texts?: unknown; audience?: unknown; fallback?: unknown
}, now: Date): BroadcastSend[] {
  const base = cleanText({ title: cmd.title, body: cmd.body });
  const raw = (cmd.texts ?? {}) as Record<string, unknown>;
  const texts: Partial<Record<(typeof BROADCAST_LANGS)[number], BroadcastText>> = {};
  for (const lang of BROADCAST_LANGS) {
    const t = cleanText(raw[lang]);
    if (t) texts[lang] = t;
  }
  if (!texts.tr && base) texts.tr = base;
  const turkish = texts.tr;
  if (!turkish) return [];
  const lapsed = cmd.audience === "lapsed";
  const hasExtra = Object.keys(texts).length > 1 || Object.keys(raw).length > 0;
  if (!lapsed && !hasExtra) {
    return [{ topic: BROADCAST_TOPIC, title: turkish.title, body: turkish.body, label: "everyone" }];
  }
  const week0 = weekTopic(now);
  const week1 = weekTopic(new Date(now.getTime() - 7 * 86_400_000));
  const suffix = lapsed ? ` && '${SEEN_MARKER}' in topics && !('${week0}' in topics) && !('${week1}' in topics)` : "";
  const sends: BroadcastSend[] = [];
  const covered: string[] = [];
  for (const lang of BROADCAST_LANGS) {
    const t = texts[lang];
    if (!t) continue;
    covered.push(lang);
    sends.push({ condition: `'${BROADCAST_TOPIC}' in topics && 'news_${lang}' in topics${suffix}`, title: t.title, body: t.body, label: lang });
  }
  if (!lapsed && cmd.fallback !== false) {
    const without = covered.map((l) => ` && !('news_${l}' in topics)`).join("");
    sends.push({ condition: `'${BROADCAST_TOPIC}' in topics${without}`, title: turkish.title, body: turkish.body, label: "fallback" });
  }
  return sends;
}

// ------------------------------------------------------------------ commands

/**
 * The Cloudflare worker (worker/duel-push) runs the commands every five minutes; this hourly job is the fallback for when
 * the worker is down. It leaves alone a command that came due (was made, or reached its send time) less than this long
 * ago: otherwise both could pick up the same command at the same moment and send a gift or a push twice.
 */
export const FALLBACK_GRACE_MS = 20 * 60_000;

/** Whether this job may run a command made at [createdAtMs] (0 if unknown) and held until [sendAtMs] (0 for at once). */
export function fallbackMayRun(createdAtMs: number, sendAtMs: number, nowMs: number): boolean {
  return nowMs - Math.max(createdAtMs, sendAtMs) >= FALLBACK_GRACE_MS;
}

/** The test alert the panel's "Telefon uyarıları" asks for (worker/duel-push/src/admin.js sends the same). */
export const ADMIN_TEST_ALERT = {
  type: "admin_alert",
  key: "test",
  title: "Test uyarısı",
  body: "Bu telefon geliştirici uyarılarını alıyor. Dokununca panelin uyarı sayfası açılır.",
  tab: "Alerts",
  digest: "0",
};

export async function runProcessAdminCommands(): Promise<void> {
  const db = admin.firestore();
  let done = 0;

  // The newest 200, handled oldest first: an unordered limit would stop reaching new commands once 200 old, finished ones
  // piled up (a command that is not done has no doneAt at all, so a query cannot pick the waiting ones out).
  const commands = await db.collection("adminCommands").orderBy("createdAt", "desc").limit(200).get();
  for (const doc of [...commands.docs].reverse()) {
    if (doc.get("doneAt")) continue;
    // a command with a send time stays waiting until that time has come, and then for the worker's grace (see FALLBACK_GRACE_MS)
    const sendAt = Number(doc.get("sendAtMillis") ?? 0);
    const createdAt = (doc.get("createdAt") as admin.firestore.Timestamp | undefined)?.toMillis?.() ?? 0;
    if (!fallbackMayRun(createdAt, sendAt, Date.now())) continue;
    const type = doc.get("type");
    try {
      if (type === "grant") {
        const uid = String(doc.get("uid") ?? "");
        const gold = Math.min(Math.max(Number(doc.get("gold") ?? 0) | 0, 0), MAX_GRANT);
        const xp = Math.min(Math.max(Number(doc.get("xp") ?? 0) | 0, 0), MAX_GRANT);
        if (!uid || gold + xp <= 0) throw new Error("grant without a player or an amount");
        const entries: object[] = [];
        const now = Date.now();
        if (gold > 0) entries.push({ amount: gold, currency: "gold", reason: "admin", sourceUid: "panel", createdAt: now });
        if (xp > 0) entries.push({ amount: xp, currency: "xp", reason: "admin", sourceUid: "panel", createdAt: now });
        await db
          .doc(`users/${uid}/private/pendingRewards`)
          .set({ pending: admin.firestore.FieldValue.arrayUnion(...entries) }, { merge: true });
      } else if (type === "broadcast") {
        const sends = planBroadcast(
          { title: doc.get("title"), body: doc.get("body"), texts: doc.get("texts"), audience: doc.get("audience"), fallback: doc.get("fallback") },
          new Date()
        );
        if (sends.length === 0) throw new Error("broadcast without text");
        // Data-only, like the invite push: the app builds the notification itself (right channel, own icon).
        for (const send of sends) {
          await admin.messaging().send({
            ...(send.topic ? { topic: send.topic } : { condition: send.condition }),
            data: { type: "broadcast", title: send.title, body: send.body },
            android: { priority: "high" },
          } as admin.messaging.Message);
          logger.info(`Broadcast ${doc.id}: sent "${send.label}"`);
        }
      } else if (type === "test") {
        // One push to one device (the reviewer's own phone), to see it arrive before it goes to everyone.
        const uid = String(doc.get("uid") ?? "");
        const title = String(doc.get("title") ?? "").slice(0, 60);
        const body = String(doc.get("body") ?? "").slice(0, 200);
        if (!uid || !title || !body) throw new Error("test without a device or a text");
        const token = (await db.doc(`users/${uid}/private/device`).get()).get("fcmToken") as string | undefined;
        if (!token) throw new Error("this account has no push token (notifications off, or never registered)");
        await admin.messaging().send({ token, data: { type: "broadcast", title, body }, android: { priority: "high" } });
      } else if (type === "admin_test") {
        // A developer alert to one signed-up phone (the panel's "Telefon uyarıları"), to see that it arrives and opens the panel.
        const deviceId = String(doc.get("deviceId") ?? "");
        if (!deviceId) throw new Error("admin_test without a phone");
        const token = (await db.doc(`adminDevices/${deviceId}`).get()).get("token") as string | undefined;
        if (!token) throw new Error("this phone is not signed up for alerts (or its token is gone)");
        await admin.messaging().send({ token, data: ADMIN_TEST_ALERT, android: { priority: "high" } });
      } else {
        throw new Error(`unknown command type ${String(type)}`);
      }
      await doc.ref.update({ doneAt: admin.firestore.FieldValue.serverTimestamp() });
      done++;
    } catch (e) {
      logger.error(`Admin command ${doc.id} failed`, e);
      await doc.ref.update({
        doneAt: admin.firestore.FieldValue.serverTimestamp(),
        error: String(e instanceof Error ? e.message : e).slice(0, 200),
      });
    }
  }

  // XP events planned ahead: switch one on when its time has come (the app's own xpEvent document, same shape).
  const now = Date.now();
  const plans = await db.collection("xpEventPlans").orderBy("startAtMillis", "desc").limit(100).get();
  let started = 0;
  // oldest start first, so when two are due at once the later one is the one left switched on
  for (const plan of [...plans.docs].reverse()) {
    if (plan.get("startedAt")) continue;
    const startAt = Number(plan.get("startAtMillis") ?? 0);
    const hours = Math.min(Math.max(Number(plan.get("durationHours") ?? 0), 1), 168);
    const multiplier = Math.min(Math.max(Number(plan.get("multiplier") ?? 2), 1), 10);
    if (!startAt || now < startAt) continue;
    const endsAt = startAt + hours * 3_600_000;
    if (now < endsAt) {
      await db.doc("config/xpEvent").set({
        active: true,
        multiplier,
        startedAtMillis: now,
        endsAtMillis: endsAt,
        label: plan.get("label") ?? null,
      });
      started++;
    }
    await plan.ref.update({ startedAt: now });
  }
  logger.info(`Admin commands: ${done} run, ${started} planned XP event(s) started`);
}

// ------------------------------------------------------------------ stats roll-up

export interface DaySummary {
  day: string;
  players: number;
  devices: number;
  counts: Record<string, number>;
  newPlayers: number;
  d1Return: number | null;
  d3Return: number | null;
  d7Return: number | null;
  final: boolean;
  /** The day's most notable ad devices (many clicks, many rewarded ads, a big share of the revenue), for the economy watchdog. */
  adOutliers?: Array<{ uid: string } & ReturnType<typeof adNumbers>>;
  /** The day's ad revenue, in micros of the account currency (per device capped like the counters). */
  adRevMicros?: number;
}

/** How many notable ad devices a day keeps (adminSummary stays small). */
export const MAX_AD_OUTLIERS = 30;

/** The [max] most notable ad devices of a day, most notable first: clicks weigh most, then rewarded ads, then revenue. */
export function topAdOutliers(rows: Array<{ uid: string } & ReturnType<typeof adNumbers>>, max = MAX_AD_OUTLIERS) {
  const score = (r: ReturnType<typeof adNumbers>) => r.clicks * 1_000_000 + r.rewarded * 1_000 + r.revMicros / 10_000;
  return rows.filter((r) => isAdOutlier(r)).sort((a, b) => score(b) - score(a)).slice(0, max);
}

/** Reads one day's rows and folds them (and the day's retention against earlier days) into adminSummary/{day}. */
export async function rollupDay(db: admin.firestore.Firestore, day: string): Promise<DaySummary> {
  const counts: Record<string, number> = {};
  const rows = await db.collection(`adminStats/${day}/devices`).limit(MAX_DEVICE_ROWS).get();
  const adRows: Array<{ uid: string } & ReturnType<typeof adNumbers>> = [];
  for (const row of rows.docs) {
    const c = row.get("counts") as Record<string, unknown> | undefined;
    if (!c) continue;
    const capped: Record<string, number> = {};
    for (const [key, value] of Object.entries(c)) {
      capped[key] = capPerDevice(key, value);
      counts[key] = (counts[key] ?? 0) + capped[key];
    }
    // per device, for the economy watchdog: the same rows, no extra reads
    adRows.push({ uid: (row.get("uid") as string | undefined) ?? row.id, ...adNumbers(capped) });
  }
  // Totals older app versions kept on the day document itself.
  const legacy = (await db.doc(`adminStats/${day}`).get()).get("counts") as Record<string, unknown> | undefined;
  if (legacy) for (const [key, value] of Object.entries(legacy)) counts[key] = (counts[key] ?? 0) + capPerDevice(key, value);

  const markers = await db.collection(`adminStats/${day}/users`).get();
  const today = new Set(markers.docs.map((m) => (m.get("uid") as string | undefined) ?? m.id));

  const uidsOf = async (d: string): Promise<Set<string>> => {
    const snap = await db.doc(`adminSummaryUids/${d}`).get();
    return new Set<string>((snap.get("uids") as string[] | undefined) ?? []);
  };
  const yesterday = await uidsOf(shiftDay(day, -1));
  const threeDaysAgo = await uidsOf(shiftDay(day, -3));
  const weekAgo = await uidsOf(shiftDay(day, -7));
  // "New" = not seen in any of the 30 days before: a first visit, or someone who has been away a month.
  const seenBefore = new Set<string>();
  for (let i = 1; i <= 30; i++) for (const uid of await uidsOf(shiftDay(day, -i))) seenBefore.add(uid);
  let newPlayers = 0;
  for (const uid of today) if (!seenBefore.has(uid)) newPlayers++;

  // who was active that day, and who of them was new (the panel's coupon card counts a code's new players from the second list)
  const newUids = [...today].filter((uid) => !seenBefore.has(uid));
  await db.doc(`adminSummaryUids/${day}`).set({ uids: [...today].slice(0, 20000), newUids: newUids.slice(0, 20000) });
  const summary: DaySummary = {
    day,
    players: today.size,
    devices: rows.size,
    counts,
    newPlayers,
    d1Return: returnRate(yesterday, today),
    d3Return: returnRate(threeDaysAgo, today),
    d7Return: returnRate(weekAgo, today),
    final: true,
    adOutliers: topAdOutliers(adRows),
    adRevMicros: adRows.reduce((sum, r) => sum + r.revMicros, 0),
  };
  await db.doc(`adminSummary/${day}`).set({ ...summary, rolledAt: admin.firestore.FieldValue.serverTimestamp() });
  return summary;
}

/** How long the per-device rows of a day are kept: the day's roll-up (adminSummary) is all the panel needs after that. */
export const STATS_KEEP_DAYS = 60;

/** The days whose per-device rows are due for deletion: older than [keep] days, going back [catchUp] days so a missed night is made up. */
export function staleStatDays(today: string, keep: number = STATS_KEEP_DAYS, catchUp = 10): string[] {
  return Array.from({ length: catchUp }, (_, i) => shiftDay(today, -(keep + 1 + i)));
}

async function deleteAll(db: admin.firestore.Firestore, collectionPath: string): Promise<number> {
  let total = 0;
  for (;;) {
    const snap = await db.collection(collectionPath).limit(400).get();
    if (snap.empty) return total;
    const batch = db.batch();
    snap.docs.forEach((d) => batch.delete(d.ref));
    await batch.commit();
    total += snap.size;
  }
}

/**
 * Keeps the statistics from growing for ever (Firestore's free plan holds 1 GiB): the per-device rows and the player markers
 * of days older than [STATS_KEEP_DAYS] go. The day's adminSummary and adminSummaryUids stay; they are small and are what the
 * panel reads for closed days.
 */
export async function runPruneStats(db: admin.firestore.Firestore, today: string): Promise<number> {
  let removed = 0;
  for (const day of staleStatDays(today)) {
    removed += await deleteAll(db, `adminStats/${day}/devices`);
    removed += await deleteAll(db, `adminStats/${day}/users`);
    await db.doc(`adminStats/${day}`).delete();
  }
  return removed;
}

export async function runRollupStats(): Promise<void> {
  const db = admin.firestore();
  const today = isoDay(new Date());
  // The last two days are redone every night (a phone can flush a day late); anything missing before that is filled in.
  const days = Array.from({ length: 31 }, (_, i) => shiftDay(today, -(31 - i)));
  const have = new Set((await db.collection("adminSummary").where("day", ">=", days[0]).get()).docs.map((d) => d.id));
  const todo = days.filter((d, i) => !have.has(d) || i >= days.length - 2);
  for (const day of todo) {
    const s = await rollupDay(db, day);
    logger.info(`Rolled up ${day}: ${s.players} player(s), ${s.devices} device row(s), ${s.newPlayers} new`);
  }
  // Housekeeping after the roll-up; it never fails the night's job.
  try {
    const removed = await runPruneStats(db, today);
    if (removed > 0) logger.info(`Pruned ${removed} statistics row(s) older than ${STATS_KEEP_DAYS} days`);
  } catch (e) {
    logger.warn("Statistics pruning failed", e);
  }
}

/** Switches maintenance mode (config/maintenance, see the app's MaintenanceGate) without the app: maintenance.yml. */
export async function runSetMaintenance(on: boolean): Promise<void> {
  const db = admin.firestore();
  await db.doc("config/maintenance").set({ on, untilMillis: 0, setAt: Date.now() });
  console.log(`Maintenance mode ${on ? "ON" : "OFF"}`);
}

/** One open code in config/coupons, as the apps read it (CouponLive.kt): its creation time as an id, and its expiry (0: none). */
export interface LiveCoupon { id: number; e: number }

/**
 * The codes still open, from the coupons' own documents: not ended, not used up, giving something, oldest first. Their
 * names never leave the coupons collection (they are the secret); only their creation time and expiry are listed.
 */
export function liveCoupons(docs: Array<Record<string, unknown>>, now: number): LiveCoupon[] {
  const n = (v: unknown, d = 0) => (typeof v === "number" && Number.isFinite(v) ? v : d);
  return docs
    .filter((c) => {
      const expires = n(c.expiresAt);
      const gives = n(c.gold) > 0 || n(c.xp) > 0 || n(c.chestSilver) + n(c.chestGold) + n(c.chestRare) > 0;
      return (expires === 0 || expires > now) && n(c.usedCount) < n(c.maxUses, 1) && gives && n(c.createdAt) > 0;
    })
    .sort((a, b) => n(a.createdAt) - n(b.createdAt))
    .map((c) => ({ id: n(c.createdAt), e: n(c.expiresAt) }));
}

/** How long a code that has ended (or been used up) is kept before the nightly job deletes it. */
export const COUPON_KEEP_MILLIS = 7 * 86_400_000;

/** The push a new code earns, in each language of the app (one code, or several found in the same run). */
export function couponNotice(count: number): Record<(typeof BROADCAST_LANGS)[number], BroadcastText> {
  const many = count > 1;
  return {
    tr: many
      ? { title: "Yeni kupon kodları! 🎁", body: "Kodlar sosyal medyamızda. Süreli, hemen bak!" }
      : { title: "Yeni kupon kodu! 🎁", body: "Kod sosyal medyamızda. Süreli, hemen bak!" },
    en: many
      ? { title: "New coupon codes! 🎁", body: "The codes are on our social media. They won't last, go look!" }
      : { title: "New coupon code! 🎁", body: "The code is on our social media. It won't last, go look!" },
    pt: many
      ? { title: "Novos códigos de cupom! 🎁", body: "Os códigos estão nas nossas redes sociais. É por tempo limitado!" }
      : { title: "Novo código de cupom! 🎁", body: "O código está nas nossas redes sociais. É por tempo limitado!" },
    es: many
      ? { title: "¡Nuevos códigos de cupón! 🎁", body: "Los códigos están en nuestras redes sociales. ¡Son por tiempo limitado!" }
      : { title: "¡Nuevo código de cupón! 🎁", body: "El código está en nuestras redes sociales. ¡Es por tiempo limitado!" },
  };
}

/** The ids in [live] that are still open at [now] and that [told] does not hold yet: the codes a push has not announced. */
export function newCouponIds(live: ReadonlyArray<{ id: number; e: number }>, told: ReadonlySet<number>, now: number): number[] {
  return live.filter((c) => !told.has(c.id) && (c.e === 0 || c.e > now)).map((c) => c.id);
}

/**
 * Hourly: tells the players with notifications on that a new coupon code is out. Two documents are read, whatever the
 * number of codes: config/coupons (the open codes, kept by the developer panel and rewritten nightly) and
 * config/couponNotify (the ids already announced, written only here). The first run only records what is open now.
 */
export async function runRefreshCoupons(): Promise<void> {
  const db = admin.firestore();
  const now = Date.now();
  const live = parseLive((await db.doc("config/coupons").get()).get("live"));
  const toldSnap = await db.doc("config/couponNotify").get();
  if (!toldSnap.exists) {
    await db.doc("config/couponNotify").set({ ids: live.map((c) => c.id), updatedAt: now });
    logger.info(`config/couponNotify: started with ${live.length} open code(s), nothing sent`);
    return;
  }
  const told = new Set<number>(((toldSnap.get("ids") as unknown[] | undefined) ?? []).filter((x): x is number => typeof x === "number"));
  const fresh = newCouponIds(live, told, now);
  if (fresh.length > 0) {
    const sends = planBroadcast({ texts: couponNotice(fresh.length) }, new Date(now));
    for (const send of sends) {
      await admin.messaging().send({
        ...(send.topic ? { topic: send.topic } : { condition: send.condition }),
        data: { type: "broadcast", title: send.title, body: send.body },
        android: { priority: "high" },
      } as admin.messaging.Message);
      logger.info(`New coupon code(s): sent "${send.label}"`);
    }
  }
  // only the codes still open are kept, so the list stays as short as the list of open codes
  const keep = live.map((c) => c.id);
  if (fresh.length > 0 || keep.length !== told.size) await db.doc("config/couponNotify").set({ ids: keep, updatedAt: now });
  logger.info(`Coupon notice: ${fresh.length} new, ${live.length} open`);
}

function parseLive(v: unknown): Array<{ id: number; e: number }> {
  if (!Array.isArray(v)) return [];
  const out: Array<{ id: number; e: number }> = [];
  for (const x of v) {
    const m = x as { id?: unknown; e?: unknown } | null;
    if (m && typeof m.id === "number") out.push({ id: m.id, e: typeof m.e === "number" ? m.e : 0 });
  }
  return out;
}

/** Whether a code is due for deletion: ended more than a week ago, or used up and made more than a week ago. */
export function couponDue(c: Record<string, unknown>, now: number): boolean {
  const n = (v: unknown, d = 0) => (typeof v === "number" && Number.isFinite(v) ? v : d);
  const cutoff = now - COUPON_KEEP_MILLIS;
  const expires = n(c.expiresAt);
  if (expires > 0 && expires < cutoff) return true;
  return n(c.createdAt) > 0 && n(c.createdAt) < cutoff && n(c.usedCount) >= n(c.maxUses, 1);
}

/**
 * Nightly: deletes the codes (with their redemption records) that ended, or were used up, more than a week ago, then
 * rewrites config/coupons from what is left. Both queries read only documents that are old enough to be candidates.
 */
export async function runPruneCoupons(): Promise<void> {
  const db = admin.firestore();
  const now = Date.now();
  const cutoff = now - COUPON_KEEP_MILLIS;
  const ended = await db.collection("coupons").where("expiresAt", ">", 0).where("expiresAt", "<", cutoff).limit(500).get();
  const old = await db.collection("coupons").where("createdAt", ">", 0).where("createdAt", "<", cutoff).limit(500).get();
  const due = new Map<string, admin.firestore.DocumentReference>();
  for (const d of [...ended.docs, ...old.docs]) if (couponDue(d.data(), now)) due.set(d.id, d.ref);
  for (const ref of due.values()) await db.recursiveDelete(ref);
  // what is left is about a week of codes, so reading it all is cheap
  const rest = await db.collection("coupons").limit(1000).get();
  const live = liveCoupons(rest.docs.map((d) => d.data()), now);
  await db.doc("config/coupons").set({ live, updatedAt: now });
  logger.info(`Coupons: ${due.size} deleted, ${live.length} open`);
}
