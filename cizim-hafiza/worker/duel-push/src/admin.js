// What the developer panel asks of the server side (gold or XP gifts to one player, a push to everyone or to one phone) and the XP
// events planned ahead, run every few minutes here instead of hourly on GitHub's cron. The same job as
// functions/src/adminTasks.ts' runProcessAdminCommands, over REST.
import { session, SUBREQUEST_BUDGET } from "./google.js";

export const BROADCAST_TOPIC = "news";
/** How long a finished command or started XP plan stays in the developer panel's history before the job deletes it. */
const KEEP_DONE_MS = 7 * 24 * 3_600_000;
export const BROADCAST_LANGS = ["tr", "en", "pt", "es"];
export const SEEN_MARKER = "seen_v1";
const MAX_GRANT = 100_000;

/** The week topic for [date]: seen_<ISO week-based year>w<week> (the name the app subscribes to). */
export function weekTopic(date) {
  const d = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate()));
  const day = d.getUTCDay() || 7;
  d.setUTCDate(d.getUTCDate() + 4 - day);
  const yearStart = Date.UTC(d.getUTCFullYear(), 0, 1);
  const week = Math.ceil(((d.getTime() - yearStart) / 86_400_000 + 1) / 7);
  return `seen_${d.getUTCFullYear()}w${String(week).padStart(2, "0")}`;
}

function cleanText(v) {
  const title = String(v?.title ?? "").trim().slice(0, 60);
  const body = String(v?.body ?? "").trim().slice(0, 200);
  return title && body ? { title, body } : null;
}

/** One broadcast command → the sends it needs (see planBroadcast in adminTasks.ts). */
export function planBroadcast(cmd, now) {
  const base = cleanText({ title: cmd.title, body: cmd.body });
  const raw = cmd.texts ?? {};
  const texts = {};
  for (const lang of BROADCAST_LANGS) {
    const t = cleanText(raw[lang]);
    if (t) texts[lang] = t;
  }
  if (!texts.tr && base) texts.tr = base;
  const turkish = texts.tr;
  if (!turkish) return [];
  const lapsed = cmd.audience === "lapsed";
  const hasExtra = Object.keys(texts).length > 1 || Object.keys(raw).length > 0;
  if (!lapsed && !hasExtra) return [{ topic: BROADCAST_TOPIC, title: turkish.title, body: turkish.body, label: "everyone" }];
  const week0 = weekTopic(now);
  const week1 = weekTopic(new Date(now.getTime() - 7 * 86_400_000));
  const suffix = lapsed ? ` && '${SEEN_MARKER}' in topics && !('${week0}' in topics) && !('${week1}' in topics)` : "";
  const sends = [];
  const covered = [];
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

const clampInt = (v, lo, hi) => Math.min(Math.max(Number(v ?? 0) | 0, lo), hi);

const COMMANDS = [{ collectionId: "adminCommands" }];

/**
 * The two counts that tell whether any command is still to be run: all of them, and the finished ones (every command the
 * job finishes, or gives up on, is stamped with a doneAt time; a waiting one has no doneAt at all, which no query can select).
 * A count costs one read per thousand documents; reading the commands cost one per command kept for the panel's seven-day
 * history, every five minutes (dozens of commands came to thousands of reads a day, of Firestore's free 50,000).
 */
export function commandCountQueries() {
  return [
    { from: COMMANDS },
    { from: COMMANDS, where: { fieldFilter: { field: { fieldPath: "doneAt" }, op: "GREATER_THAN", value: { timestampValue: "1970-01-01T00:00:00Z" } } } },
  ];
}

/** The finished commands older than the panel's history, which the job deletes. */
export function staleCommandsQuery(nowMs) {
  return {
    from: COMMANDS,
    where: { fieldFilter: { field: { fieldPath: "doneAt" }, op: "LESS_THAN", value: { timestampValue: new Date(nowMs - KEEP_DONE_MS).toISOString() } } },
    limit: 100,
  };
}

/** What one command costs in fetches: the write that carries it out (one per broadcast send) and the stamp. */
export function commandCost(c, now = new Date()) {
  if (c.doneAt) return now.getTime() - c.doneAt > KEEP_DONE_MS ? 1 : 0;
  if (Number(c.sendAtMillis ?? 0) > now.getTime()) return 0;
  if (c.type === "grant") return 2;
  if (c.type === "broadcast") return Math.max(1, planBroadcast(c, now).length) + 1;
  if (c.type === "test" || c.type === "admin_test") return 3;
  return 1;
}

// ------------------------------------------------------------------ the developer's alerts

const HOUR = 3_600_000;
export const ALERT_STATE = "adminAlerts/state";
/** The test alert the panel's "Telefon uyarıları" asks for (functions/src/adminTasks.ts sends the same). */
export const ADMIN_TEST_ALERT = {
  type: "admin_alert",
  key: "test",
  title: "Test uyarısı",
  body: "Bu telefon geliştirici uyarılarını alıyor. Dokununca panelin uyarı sayfası açılır.",
  tab: "Alerts",
  digest: "0",
};

/** 00:00–08:00 in Istanbul (UTC+3): an alert waits for the morning (functions/src/adminAlerts.ts quietHours). */
export function quietHours(nowMs) {
  return new Date(nowMs + 3 * HOUR).getUTCHours() < 8;
}

/** GitHub's hourly admin-watch is quiet for this long: its schedule has stopped. */
export const GITHUB_QUIET_MS = 3 * HOUR;

/**
 * Pure: the alert about the GitHub side, or null while it runs. admin-watch (functions/src/adminAlerts.ts) is what sends
 * the developer's alerts; when GitHub stops running the schedule (a repository quiet for 60 days has its schedules switched
 * off, an outage) or that task keeps failing, nothing there can say so, and the league digest, the statistics and the
 * economy watchdog have stopped with it.
 */
export function githubAlert(record, nowMs) {
  if (!record) return null;
  const last = Number(record.lastRunAt ?? 0);
  if (last > 0 && nowMs - last > GITHUB_QUIET_MS) {
    const hours = Math.floor((nowMs - last) / HOUR);
    return {
      key: "github-quiet",
      title: "GitHub zamanlanmış işleri durdu",
      body: `Saatlik kontrol ${hours < 48 ? `${hours} saattir` : `${Math.floor(hours / 24)} gündür`} çalışmıyor: lig özeti, istatistikler, ` +
        "ekonomi bekçisi ve uyarılar da durmuş olabilir. GitHub'da Actions sekmesine bak.",
      tab: "Jobs",
      cooldownHours: 24,
    };
  }
  if (record.ok === false) {
    return {
      key: "github-watch-failing",
      title: "Uyarı işi hata veriyor",
      body: `Saatlik kontrol (admin-watch) hata verdi: ${String(record.error ?? "").slice(0, 160) || "hata"}`,
      tab: "Jobs",
      cooldownHours: 24,
    };
  }
  return null;
}

/** Pure: the panel's log and the cooldowns after [alert] went to [sent] phones (the same shape adminAlerts.ts writes). */
export function noteAlert(state, alert, sent, nowMs) {
  const kept = Object.fromEntries(Object.entries(state?.sent ?? {}).filter(([, t]) => Number(t) > 0 && nowMs - Number(t) < 8 * 24 * HOUR));
  const log = [
    { at: nowMs, key: alert.key, title: alert.title, body: alert.body, tab: alert.tab ?? "", digest: false, sent },
    ...(Array.isArray(state?.log) ? state.log : []),
  ].slice(0, 50);
  return { sent: { ...kept, [alert.key]: nowMs }, log, updatedAt: nowMs };
}

/**
 * Once an hour: whether GitHub's side still runs (one read), and if not, a push to the signed-up phones. Spends from the
 * caller's budget: a read normally; the state, the phones, one send per phone and the write when it alerts.
 */
export async function watchGithub(g, spend, nowMs = Date.now()) {
  if (!spend(1)) return;
  const alert = githubAlert(await g.get("adminJobs/admin-watch"), nowMs);
  if (!alert || quietHours(nowMs) || !spend(2)) return;
  const state = (await g.get(ALERT_STATE)) ?? {};
  const last = Number(state.sent?.[alert.key] ?? 0);
  if (last > 0 && nowMs - last < alert.cooldownHours * HOUR) return;
  const phones = (await g.query({ from: [{ collectionId: "adminDevices" }], limit: 10 }))
    .map((d) => d.data)
    .filter((p) => p.alerts === true && typeof p.token === "string" && p.token);
  const data = { type: "admin_alert", key: alert.key, title: alert.title, body: alert.body, tab: alert.tab, digest: "0" };
  let sent = 0;
  for (const p of phones) {
    if (!spend(1)) break;
    const res = await g.send({ token: p.token, data, android: { priority: "HIGH" } });
    if (res.ok) sent++;
    else console.warn(`alert ${alert.key}: ${res.status} ${(await res.text()).slice(0, 120)}`);
  }
  if (!spend(1)) return;
  await g.patch(ALERT_STATE, noteAlert(state, alert, sent, nowMs));
  console.log(`Alert ${alert.key}: sent to ${sent} phone(s)`);
}

export async function runProcessAdminCommands(env) {
  const g = await session(env);
  let done = 0;
  // A free invocation allows 50 fetches; past them every one throws. Spent here on the counts, the reads and the commands;
  // what does not fit waits five minutes (the access token and the run record are outside it).
  let budget = SUBREQUEST_BUDGET;
  const spend = (n) => { if (n > budget) return false; budget -= n; return true; };
  spend(2);

  // Once an hour (the job runs every five minutes): whether GitHub still runs its side, which sends the developer's alerts.
  if (new Date().getUTCMinutes() < 5) await watchGithub(g, spend).catch((e) => console.error("watchGithub", e));

  // Usually nothing is waiting: then the commands are not read at all. If counting fails they are read as before.
  const waiting = await Promise.all(commandCountQueries().map((q) => g.count(q)))
    .then(([all, finished]) => all - finished)
    .catch((e) => { console.warn("Counting the admin commands failed; reading them", e); return 1; });

  // The newest 200, handled oldest first (finished ones are pruned on the way, and hourly below when nothing is waiting)
  const commands = waiting > 0 && spend(1) ? (await g.query({
    from: COMMANDS,
    orderBy: [{ field: { fieldPath: "createdAt" }, direction: "DESCENDING" }],
    limit: 200,
  })).reverse() : [];
  if (waiting <= 0 && new Date().getUTCMinutes() < 5 && spend(1)) {
    // once an hour (the job runs every five minutes): the finished commands past the panel's history, as many as fit
    for (const old of await g.query(staleCommandsQuery(Date.now()))) {
      if (!spend(1)) break;
      await g.delete(`adminCommands/${old.id}`).catch((e) => console.error("prune", e));
    }
  }

  // the XP event plans are read below whatever happens here: one fetch, plus a write for a plan that starts
  const reserve = 3;
  for (const cmd of commands) {
    const c = cmd.data;
    if (budget - reserve < commandCost(c)) break;
    spend(commandCost(c));
    if (c.doneAt) {
      // Handled long ago: delete it, or the 200 newest commands are read on every run for ever (Firestore's free tier allows 50,000 reads a day).
      if (Date.now() - c.doneAt > KEEP_DONE_MS) await g.delete(`adminCommands/${cmd.id}`).catch((e) => console.error("prune", e));
      continue;
    }
    if (Number(c.sendAtMillis ?? 0) > Date.now()) continue;
    try {
      if (c.type === "grant") {
        const uid = String(c.uid ?? "");
        const gold = clampInt(c.gold, 0, MAX_GRANT);
        const xp = clampInt(c.xp, 0, MAX_GRANT);
        if (!uid || gold + xp <= 0) throw new Error("grant without a player or an amount");
        const now = Date.now();
        const entries = [];
        if (gold > 0) entries.push({ amount: gold, currency: "gold", reason: "admin", sourceUid: "panel", createdAt: now });
        if (xp > 0) entries.push({ amount: xp, currency: "xp", reason: "admin", sourceUid: "panel", createdAt: now });
        await g.arrayUnion(`users/${uid}/private/pendingRewards`, "pending", entries);
      } else if (c.type === "broadcast") {
        const sends = planBroadcast(c, new Date());
        if (sends.length === 0) throw new Error("broadcast without text");
        // Data-only, like the invite push: the app builds the notification itself.
        for (const send of sends) {
          const res = await g.send({
            ...(send.topic ? { topic: send.topic } : { condition: send.condition }),
            data: { type: "broadcast", title: send.title, body: send.body },
            android: { priority: "HIGH" },
          });
          if (!res.ok) throw new Error(`broadcast "${send.label}" ${res.status}: ${(await res.text()).slice(0, 120)}`);
          console.log(`Broadcast ${cmd.id}: sent "${send.label}"`);
        }
      } else if (c.type === "test") {
        const uid = String(c.uid ?? "");
        const title = String(c.title ?? "").slice(0, 60);
        const body = String(c.body ?? "").slice(0, 200);
        if (!uid || !title || !body) throw new Error("test without a device or a text");
        const token = (await g.get(`users/${uid}/private/device`))?.fcmToken;
        if (!token) throw new Error("this account has no push token (notifications off, or never registered)");
        const res = await g.send({ token, data: { type: "broadcast", title, body }, android: { priority: "HIGH" } });
        if (!res.ok) throw new Error(`test push ${res.status}: ${(await res.text()).slice(0, 120)}`);
      } else if (c.type === "admin_test") {
        // A developer alert to one signed-up phone, to see that it arrives and opens the panel.
        const deviceId = String(c.deviceId ?? "");
        if (!deviceId) throw new Error("admin_test without a phone");
        const token = (await g.get(`adminDevices/${deviceId}`))?.token;
        if (!token) throw new Error("this phone is not signed up for alerts (or its token is gone)");
        const res = await g.send({ token, data: ADMIN_TEST_ALERT, android: { priority: "HIGH" } });
        if (!res.ok) throw new Error(`test alert ${res.status}: ${(await res.text()).slice(0, 120)}`);
      } else {
        throw new Error(`unknown command type ${String(c.type)}`);
      }
      await g.patch(`adminCommands/${cmd.id}`, { doneAt: { __ts: Date.now() } });
      done++;
    } catch (e) {
      console.error(`Admin command ${cmd.id} failed`, e);
      await g.patch(`adminCommands/${cmd.id}`, {
        doneAt: { __ts: Date.now() },
        error: String(e instanceof Error ? e.message : e).slice(0, 200),
      });
    }
  }

  // XP events planned ahead: switch one on when its time has come (the app's own xpEvent document, same shape).
  const now = Date.now();
  spend(1);
  const plans = (await g.query({
    from: [{ collectionId: "xpEventPlans" }],
    orderBy: [{ field: { fieldPath: "startAtMillis" }, direction: "DESCENDING" }],
    limit: 100,
  })).reverse();
  let started = 0;
  for (const plan of plans) {
    const p = plan.data;
    if (p.startedAt) {
      if (now - p.startedAt > KEEP_DONE_MS && spend(1)) await g.delete(`xpEventPlans/${plan.id}`).catch((e) => console.error("prune", e));
      continue;
    }
    const startAt = Number(p.startAtMillis ?? 0);
    const hours = Math.min(Math.max(Number(p.durationHours ?? 0), 1), 168);
    const multiplier = Math.min(Math.max(Number(p.multiplier ?? 2), 1), 10);
    if (!startAt || now < startAt) continue;
    if (!spend(2)) break;
    const endsAt = startAt + hours * 3_600_000;
    if (now < endsAt) {
      await g.put("config/xpEvent", { active: true, multiplier, startedAtMillis: now, endsAtMillis: endsAt, label: p.label ?? null });
      started++;
    }
    await g.patch(`xpEventPlans/${plan.id}`, { startedAt: now });
  }
  console.log(`Admin commands: ${done} run, ${started} planned XP event(s) started`);
}

/** Leaves a job's last run where the developer panel's "Arka plan işleri" tab can read it (adminJobs/<task>). */
export async function recordRun(env, task, ok, error) {
  try {
    const g = await session(env);
    await g.put(`adminJobs/${task}`, {
      lastRunAt: { __ts: Date.now() }, ok, error: ok ? "" : String(error instanceof Error ? error.message : error).slice(0, 300),
    });
  } catch (e) { console.error("Could not record the run", e); }
}
