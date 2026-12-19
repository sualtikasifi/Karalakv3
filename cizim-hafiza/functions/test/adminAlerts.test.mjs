import test from "node:test";
import assert from "node:assert/strict";
import admin from "firebase-admin";
import {
  dueAlerts, alertMessage, parsePhones, jobAlerts, backlogAlerts, economyAlert, dayFigures, digestAlert, sendAdminAlerts,
  runAdminWatch, runAdminDigest, quietHours, istanbulDay, fmt, money, since, trDay, JOBS, STATE, LOG_SIZE,
} from "../lib/adminAlerts.js";
import { fakeDb } from "./fakeDb.mjs";

const HOUR = 3_600_000;
const DAY = 24 * HOUR;
/** 09:47 in Istanbul on 18 December 2026: the hourly run that sends the digest. */
const MORNING = Date.UTC(2026, 11, 18, 6, 47);
const ts = (ms) => admin.firestore.Timestamp.fromMillis(ms);

/** A sender that records what it was asked to send; tokens in [dead] are reported as gone. */
function recorder(dead = []) {
  const calls = [];
  const send = async (tokens, data) => {
    calls.push({ tokens, data });
    return { sent: tokens.filter((t) => !dead.includes(t)).length, dead: tokens.filter((t) => dead.includes(t)) };
  };
  return { calls, send };
}

// ---------------------------------------------------------------- small pieces

test("numbers, money and durations read the Turkish way", () => {
  assert.equal(fmt(1234567), "1.234.567");
  assert.equal(fmt(999), "999");
  assert.equal(money(3_420_000), "3,42");
  assert.equal(money(1_234_560_000), "1.234,56");
  assert.equal(since(3 * HOUR + 10), "3 saattir");
  assert.equal(since(10 * 60_000), "1 saattir");
  assert.equal(since(3 * DAY), "3 gündür");
  assert.equal(trDay("2026-12-17"), "17 Aralık");
  assert.equal(trDay("2026-01-05"), "5 Ocak");
});

test("the quiet hours are midnight to eight in Istanbul", () => {
  assert.equal(quietHours(Date.UTC(2026, 11, 18, 1, 29)), true, "04:29 Istanbul");
  assert.equal(quietHours(Date.UTC(2026, 11, 17, 21, 0)), true, "00:00 Istanbul");
  assert.equal(quietHours(Date.UTC(2026, 11, 17, 20, 59)), false, "23:59 Istanbul");
  assert.equal(quietHours(Date.UTC(2026, 11, 18, 5, 0)), false, "08:00 Istanbul");
  assert.equal(istanbulDay(Date.UTC(2026, 11, 17, 21, 30)), "2026-12-18");
});

test("an alert goes out once per key and cooldown, and only the digest in the quiet hours", () => {
  const a = { key: "queue", title: "t", body: "b", cooldownHours: 12 };
  const b = { key: "digest-x", title: "t", body: "b", digest: true, cooldownHours: 20 };
  assert.deepEqual(dueAlerts([a, a, b], {}, MORNING).map((x) => x.key), ["queue", "digest-x"], "the same key twice is one alert");
  assert.deepEqual(dueAlerts([a], { queue: MORNING - 11 * HOUR }, MORNING), [], "within its cooldown");
  assert.deepEqual(dueAlerts([a], { queue: MORNING - 12 * HOUR }, MORNING).length, 1, "the cooldown is over");
  const night = Date.UTC(2026, 11, 18, 1, 47);
  assert.deepEqual(dueAlerts([a, b], {}, night).map((x) => x.key), ["digest-x"]);
  assert.equal(dueAlerts([{ key: "k", title: "t", body: "b" }], { k: MORNING - 11 * HOUR }, MORNING).length, 0, "twelve hours by default");
});

test("the push carries strings only, short enough for a notification", () => {
  const m = alertMessage({ key: "k", title: "x".repeat(200), body: "y".repeat(5000), tab: "Jobs" });
  assert.equal(m.type, "admin_alert");
  assert.equal(m.tab, "Jobs");
  assert.equal(m.digest, "0");
  assert.equal(m.title.length, 80);
  assert.equal(m.body.length, 1000);
  for (const v of Object.values(m)) assert.equal(typeof v, "string");
  assert.equal(alertMessage({ key: "d", title: "t", body: "b", digest: true }).digest, "1");
  assert.equal(alertMessage({ key: "d", title: "t", body: "b" }).tab, "");
});

test("phones without a token are left out, and the switches are read strictly", () => {
  const phones = parsePhones([
    { id: "a", data: { token: "ta", alerts: true, digest: false } },
    { id: "b", data: { token: "", alerts: true, digest: true } },
    { id: "c", data: { token: "tc", alerts: "yes", digest: true } },
  ]);
  assert.deepEqual(phones, [
    { id: "a", token: "ta", alerts: true, digest: false },
    { id: "c", token: "tc", alerts: false, digest: true },
  ]);
});

// ---------------------------------------------------------------- what is worth an alert

test("a failed job is an alert, once a night for the nightly ones; a quiet one is another", () => {
  const now = MORNING;
  const alerts = jobAlerts([
    { name: "economy-watch", lastRunAt: now - 5 * HOUR, ok: false, error: "  boom  " },
    { name: "notify-duels", lastRunAt: now - 3 * HOUR, ok: true, error: "" },
    { name: "notify-duels-old", lastRunAt: now - 3 * HOUR, ok: true, error: "" },
    { name: "build-global-leaderboard", lastRunAt: now - 2 * HOUR, ok: true, error: "" },
    { name: "process-admin-commands", lastRunAt: now - 10 * 60_000, ok: false, error: "" },
    { name: "rollup-stats", lastRunAt: 0, ok: null, error: "" },
  ], now);
  assert.deepEqual(alerts.map((a) => a.key), ["job-economy-watch", "stale-notify-duels", "job-process-admin-commands"]);
  const [econ, duels, commands] = alerts;
  assert.equal(econ.body, "Ekonomi bekçisi: boom");
  assert.equal(econ.cooldownHours, 20);
  assert.equal(econ.tab, "Jobs");
  assert.equal(duels.body, "Düello bildirimi 3 saattir çalışmıyor.");
  assert.equal(duels.cooldownHours, 24);
  assert.equal(commands.body, "Panel komutları: hata");
  assert.equal(commands.cooldownHours, 6);
});

test("every job the panel lists is watched", () => {
  for (const name of ["notify-duels", "process-admin-commands", "build-global-leaderboard", "refresh-coupons", "prune-coupons",
    "rollup-stats", "cleanup-abandoned-rooms", "finalize-league-period", "grant-referral-rewards", "process-deletions", "economy-watch"]) {
    assert.ok(JOBS[name], name);
  }
});

test("the backlogs alert at the dashboard's critical marks", () => {
  assert.deepEqual(backlogAlerts(49, 9), []);
  assert.deepEqual(backlogAlerts(null, null), []);
  const [queue, reports] = backlogAlerts(1250, 10);
  assert.equal(queue.key, "queue");
  assert.equal(queue.body, "1.250 tur karar bekliyor.");
  assert.equal(queue.tab, "Queue");
  assert.equal(reports.key, "reports");
  assert.equal(reports.tab, "Reports");
});

test("the night's economy findings are one push, the low ones left to the panel", () => {
  const at = Date.UTC(2026, 11, 18, 1, 31);
  const summary = {
    lastRunAt: at,
    newAlerts: 6,
    alerts: [
      { id: "wallet_a", severity: "high", title: "Ali: kaynaksız 50.000 altın" },
      { id: "pair_a_b", severity: "medium", title: "Ali ← Banu: bahislerle 8.000 altın" },
      { id: "x", severity: "medium", title: "Üç" },
      { id: "y", severity: "medium", title: "Dört" },
      { id: "z", severity: "low", title: "Düşük" },
    ],
  };
  const a = economyAlert(summary, MORNING);
  assert.equal(a.key, `econ-${at}`);
  assert.equal(a.title, "Ekonomi bekçisi: yüksek önemde bulgu");
  assert.equal(a.tab, "EconWatch");
  assert.deepEqual(a.body.split("\n"), [
    "• Ali: kaynaksız 50.000 altın", "• Ali ← Banu: bahislerle 8.000 altın", "• Üç", "Toplam 6 yeni veya yeniden açılan bulgu.",
  ]);
  assert.equal(economyAlert({ ...summary, alerts: [{ severity: "low", title: "x" }] }, MORNING), null);
  assert.equal(economyAlert({ ...summary, alerts: [] }, MORNING), null);
  assert.equal(economyAlert(summary, at + 27 * HOUR), null, "yesterday's run is old news");
  assert.equal(economyAlert(undefined, MORNING), null);
  assert.equal(economyAlert({ ...summary, alerts: [{ severity: "medium", title: "Tek" }], newAlerts: 1 }, MORNING).title, "Ekonomi bekçisi: yeni bulgu");
});

// ---------------------------------------------------------------- the digest

function summaryDoc(day, players, over = {}) {
  return {
    day, players, newPlayers: Math.round(players / 10), devices: players, final: true, d1Return: 0.3,
    counts: { games__finished__solo: players * 2, games__finished__duel: players, rev__menu__micros: players * 10_000, revcur__USD: players, revcur__EUR: 1 },
    ...over,
  };
}

const days = (from, n, players) => Array.from({ length: n }, (_, i) => {
  const day = new Date(Date.parse(`${from}T00:00:00Z`) + i * DAY).toISOString().slice(0, 10);
  return [day, players(i)];
});

test("one roll-up becomes the panel's own figures", () => {
  const f = dayFigures("2026-12-17", summaryDoc("2026-12-17", 400));
  assert.equal(f.games, 1200);
  assert.equal(f.revMicros, 4_000_000);
  assert.equal(f.players, 400);
  assert.equal(f.newPlayers, 40);
  assert.equal(f.d1Return, 0.3);
  assert.deepEqual(f.currencies, { USD: 400, EUR: 1 });
  assert.equal(dayFigures("d", {}).d1Return, null);
});

test("the digest: yesterday, what waits, what is wrong; falls against the week before are called out", () => {
  const rows = days("2026-12-10", 8, (i) => (i === 7 ? 400 : 1000)).map(([day, p]) => dayFigures(day, summaryDoc(day, p, i7(day))));
  function i7(day) { return day === "2026-12-17" ? { d1Return: 0.12 } : {}; }
  const d = digestAlert({
    day: "2026-12-17",
    days: rows,
    pending: { queue: 12, daily: 0, reports: 3, feedback: 5 },
    econOpen: { high: 2, medium: 0, low: 1 },
    problems: ["Düello bildirimi 3 saattir çalışmıyor."],
  }, MORNING);
  assert.equal(d.key, "digest-2026-12-18");
  assert.equal(d.title, "Sabah özeti · 17 Aralık");
  assert.equal(d.digest, true);
  assert.equal(d.tab, "Dashboard");
  assert.deepEqual(d.body.split("\n"), [
    "Dün 400 oyuncu (40 yeni) · 1.200 oyun · 4,00 USD reklam",
    "Ertesi gün dönen oyuncu: %12",
    "Dikkat, önceki 7 güne göre düşüş: oyuncu %60, reklam geliri %60, ertesi gün dönüş %60.",
    "Bekleyen: 12 tur · 3 şikayet · 5 geri bildirim",
    "Ekonomi bekçisi: 2 yüksek, 1 düşük önemde açık bulgu",
    "Sorun: Düello bildirimi 3 saattir çalışmıyor.",
  ]);
});

test("a quiet morning reads short, and a missing roll-up is said plainly", () => {
  const steady = days("2026-12-10", 8, () => 1000).map(([day, p]) => dayFigures(day, summaryDoc(day, p)));
  const calm = digestAlert({ day: "2026-12-17", days: steady, pending: { queue: 0, daily: null, reports: 0, feedback: 0 }, econOpen: { high: 0, medium: 0, low: 0 }, problems: [] }, MORNING);
  assert.deepEqual(calm.body.split("\n"), [
    "Dün 1.000 oyuncu (100 yeni) · 3.000 oyun · 10,00 USD reklam",
    "Ertesi gün dönen oyuncu: %30",
    "Bekleyen iş yok.",
    "Arka plan işleri yolunda.",
  ]);
  const none = digestAlert({ day: "2026-12-17", days: [], pending: { queue: null, daily: null, reports: null, feedback: null }, econOpen: null, problems: [] }, MORNING);
  assert.match(none.body, /^Dünün istatistik özeti yok/);
  // two days before are not enough to call a fall
  const short = digestAlert({ day: "2026-12-17", days: steady.slice(-3).map((r, i) => (i === 2 ? { ...r, players: 10 } : r)), pending: {}, econOpen: null, problems: [] }, MORNING);
  assert.doesNotMatch(short.body, /Dikkat/);
});

// ---------------------------------------------------------------- sending, against an in-memory Firestore

const phones = {
  "adminDevices/p1": { token: "t1", name: "Pixel", alerts: true, digest: true, updatedAt: 1 },
  "adminDevices/p2": { token: "t2", name: "Tablet", alerts: false, digest: true, updatedAt: 1 },
  "adminDevices/p3": { token: "t3", name: "Old", alerts: true, digest: false, updatedAt: 1 },
};

test("alerts go to the phones that asked for them, are logged, and wait out their cooldown", async () => {
  const db = fakeDb({ ...phones });
  const r = recorder();
  const alert = { key: "queue", title: "Onay kuyruğu birikti", body: "60 tur", tab: "Queue" };
  const digest = { key: "digest-2026-12-18", title: "Sabah özeti", body: "…", tab: "Dashboard", digest: true, cooldownHours: 20 };
  assert.deepEqual(await sendAdminAlerts(db, [alert, digest], MORNING, r.send), { due: 2, sent: 4 });
  assert.deepEqual(r.calls.map((c) => c.tokens), [["t1", "t3"], ["t1", "t2"]]);
  assert.equal(r.calls[0].data.type, "admin_alert");
  assert.equal(r.calls[0].data.tab, "Queue");
  const state = db.store.get(STATE);
  assert.deepEqual(state.sent, { queue: MORNING, "digest-2026-12-18": MORNING });
  assert.deepEqual(state.log.map((e) => [e.key, e.sent]), [["digest-2026-12-18", 2], ["queue", 2]]);

  // an hour later the same problem is not pushed again
  assert.deepEqual(await sendAdminAlerts(db, [alert, digest], MORNING + HOUR, r.send), { due: 0, sent: 0 });
  assert.equal(r.calls.length, 2);
  // past the cooldown it is
  assert.equal((await sendAdminAlerts(db, [alert], MORNING + 13 * HOUR, r.send)).sent, 2);
});

test("a dead token forgets its phone; with no phone the alert is still logged", async () => {
  const db = fakeDb({ ...phones });
  const r = recorder(["t3"]);
  await sendAdminAlerts(db, [{ key: "a", title: "t", body: "b" }], MORNING, r.send);
  assert.equal(db.store.has("adminDevices/p3"), false);
  assert.equal(db.store.has("adminDevices/p1"), true);

  const empty = fakeDb({});
  const calls = recorder();
  assert.deepEqual(await sendAdminAlerts(empty, [{ key: "a", title: "t", body: "b" }], MORNING, calls.send), { due: 1, sent: 0 });
  assert.deepEqual(empty.store.get(STATE).log.map((e) => [e.key, e.sent]), [["a", 0]]);
});

test("an alert that could not be sent is logged with its error and tried again next time", async () => {
  const db = fakeDb({ ...phones });
  const failing = async () => { throw new Error("FCM down"); };
  await sendAdminAlerts(db, [{ key: "a", title: "t", body: "b" }], MORNING, failing);
  const state = db.store.get(STATE);
  assert.deepEqual(state.sent, {});
  assert.equal(state.log[0].error, "FCM down");
  const r = recorder();
  assert.equal((await sendAdminAlerts(db, [{ key: "a", title: "t", body: "b" }], MORNING + HOUR, r.send)).due, 1);
});

test("the log keeps the last fifty, and old cooldowns are forgotten", async () => {
  const old = Array.from({ length: LOG_SIZE }, (_, i) => ({ at: i, key: `k${i}`, title: "", body: "", tab: "", digest: false, sent: 0 }));
  const db = fakeDb({ ...phones, [STATE]: { sent: { ancient: MORNING - 9 * DAY, recent: MORNING - HOUR }, log: old } });
  await sendAdminAlerts(db, [{ key: "new", title: "t", body: "b" }], MORNING, recorder().send);
  const state = db.store.get(STATE);
  assert.equal(state.log.length, LOG_SIZE);
  assert.equal(state.log[0].key, "new");
  assert.deepEqual(Object.keys(state.sent).sort(), ["new", "recent"]);
});

// ---------------------------------------------------------------- the hourly run

function world(now) {
  const seed = { ...phones };
  seed["adminJobs/economy-watch"] = { lastRunAt: ts(now - 5 * HOUR), ok: false, error: "quota" };
  seed["adminJobs/notify-duels"] = { lastRunAt: ts(now - 2 * HOUR), ok: true, error: "" };
  seed["adminJobs/build-global-leaderboard"] = { lastRunAt: ts(now - 30 * 60_000), ok: true, error: "" };
  seed["adminJobs/maintenance-on"] = { lastRunAt: ts(now - 90 * DAY), ok: true, error: "" };
  seed["econWatch/summary"] = {
    lastRunAt: now - 5 * HOUR, newAlerts: 1, open: { high: 1, medium: 2, low: 0 },
    alerts: [{ id: "wallet_a", severity: "high", title: "Ali: kaynaksız 50.000 altın" }],
  };
  for (let i = 0; i < 55; i++) seed[`pendingRuns/r${i}`] = { uid: `u${i}` };
  seed["drawingReports/x"] = { reason: "x" };
  seed["pendingDailyChallenges/d1"] = { uid: "u" };
  seed["bugReports/b1"] = { text: "a" };
  seed["bugReports/b2"] = { text: "b", seenAtMillis: 5 };
  for (const [day, p] of days("2026-12-10", 8, () => 500)) seed[`adminSummary/${day}`] = summaryDoc(day, p);
  return seed;
}

test("the hourly run pushes what is wrong and, in the morning, the digest; the next hour stays quiet", async () => {
  const db = fakeDb(world(MORNING));
  const r = recorder();
  const first = await runAdminWatch(db, MORNING, r.send);
  const keys = r.calls.map((c) => c.data.key);
  assert.deepEqual(keys.sort(), ["digest-2026-12-18", `econ-${MORNING - 5 * HOUR}`, "job-economy-watch", "queue", "stale-notify-duels"].sort());
  assert.equal(first.due, 5);
  const digest = r.calls.find((c) => c.data.key.startsWith("digest-"));
  assert.deepEqual(digest.tokens, ["t1", "t2"]);
  assert.equal(digest.data.digest, "1");
  assert.match(digest.data.body, /Dün 500 oyuncu \(50 yeni\) · 1\.500 oyun · 5,00 USD reklam/);
  assert.match(digest.data.body, /Bekleyen: 55 tur · 1 günlük meydan okuma · 1 şikayet · 1 geri bildirim/);
  assert.match(digest.data.body, /Ekonomi bekçisi: 1 yüksek, 2 orta önemde açık bulgu/);
  assert.match(digest.data.body, /Sorun: Ekonomi bekçisi: quota · Düello bildirimi 2 saattir çalışmıyor\./);

  const later = recorder();
  assert.deepEqual(await runAdminWatch(db, MORNING + HOUR, later.send), { due: 0, sent: 0 });
  assert.equal(later.calls.length, 0, "nothing new: every key is in its cooldown and the digest went out today");
});

test("at night nothing is pushed; what is still true goes out after eight", async () => {
  const night = Date.UTC(2026, 11, 18, 1, 47); // 04:47 Istanbul
  const db = fakeDb(world(night));
  const r = recorder();
  assert.deepEqual(await runAdminWatch(db, night, r.send), { due: 0, sent: 0 });
  assert.equal(r.calls.length, 0);
  const eight = Date.UTC(2026, 11, 18, 5, 47); // 08:47 Istanbul: before the digest hour
  await runAdminWatch(db, eight, r.send);
  const keys = r.calls.map((c) => c.data.key);
  assert.ok(keys.includes(`econ-${night - 5 * HOUR}`), "the night's findings in the morning");
  assert.ok(!keys.some((k) => k.startsWith("digest-")), "the digest waits for nine");
});

test("the digest by hand goes out whatever the hour, and again when asked again", async () => {
  const night = Date.UTC(2026, 11, 18, 1, 47);
  const db = fakeDb(world(night));
  const r = recorder();
  await runAdminDigest(db, night, r.send);
  await runAdminDigest(db, night + 60_000, r.send);
  assert.equal(r.calls.length, 2);
  assert.ok(r.calls.every((c) => c.data.digest === "1" && c.data.title === "Sabah özeti · 17 Aralık"));
});
