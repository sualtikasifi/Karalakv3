import test from "node:test";
import assert from "node:assert/strict";
import { planDuelPushes, plain, owedQuery, DUEL_PUSH_WINDOW_MS } from "../src/index.js";

const now = 1_000_000_000_000;
test("a fresh pending duel is announced to the opponent", () => {
  const [p] = planDuelPushes([{ id: "a", data: { opponentUid: "u2", challengerName: "Ayşe", createdAt: now - 60_000, status: "AWAITING_OPPONENT" } }], [], now);
  assert.deepEqual([p.toUid, p.fromNickname, p.type, p.stamp, p.send], ["u2", "Ayşe", "duel", "pushedAt", true]);
});
test("an old duel is stamped without a push", () => {
  const [p] = planDuelPushes([{ id: "a", data: { opponentUid: "u2", challengerName: "Ayşe", createdAt: now - DUEL_PUSH_WINDOW_MS - 1 } }], [], now);
  assert.equal(p.send, false);
});
test("a played duel tells the challenger", () => {
  const [p] = planDuelPushes([], [{ id: "b", data: { challengerUid: "u1", opponentName: "Can", completedAt: now - 1000 } }], now);
  assert.deepEqual([p.toUid, p.fromNickname, p.type, p.stamp, p.send], ["u1", "Can", "duel_result", "resultPushedAt", true]);
});
test("firestore values become plain numbers and strings", () => {
  assert.equal(plain({ integerValue: "42" }), 42);
  assert.equal(plain({ stringValue: "x" }), "x");
  assert.equal(plain({ nullValue: null }), undefined);
});

import { planBroadcast, weekTopic } from "../src/admin.js";
import { decode, encode } from "../src/google.js";

test("a plain broadcast goes to the news topic", () => {
  const sends = planBroadcast({ title: "Merhaba", body: "Yeni bir güncelleme var" }, new Date("2026-11-16T12:00:00Z"));
  assert.deepEqual(sends.map((s) => [s.topic, s.title]), [["news", "Merhaba"]]);
});
test("per-language texts go to their own topic, with the Turkish one as the fallback", () => {
  const sends = planBroadcast({ texts: { tr: { title: "T", body: "b" }, en: { title: "E", body: "e" } } }, new Date("2026-11-16T12:00:00Z"));
  assert.deepEqual(sends.map((s) => s.label), ["tr", "en", "fallback"]);
  assert.match(sends[2].condition, /!\('news_tr' in topics\)/);
});
test("a lapsed audience has no fallback", () => {
  const sends = planBroadcast({ title: "T", body: "b", audience: "lapsed" }, new Date("2026-11-16T12:00:00Z"));
  assert.deepEqual(sends.map((s) => s.label), ["tr"]);
  assert.match(sends[0].condition, /seen_v1/);
});
test("a broadcast without text sends nothing", () => assert.deepEqual(planBroadcast({}, new Date()), []));
test("the ISO week topic", () => assert.equal(weekTopic(new Date("2026-11-16T12:00:00Z")), "seen_2026w47"));
test("values survive an encode and decode", () => {
  const x = { a: 5, b: "s", c: true, d: null, e: [1, "z"], f: { g: 2.5 } };
  assert.deepEqual(decode(encode(x)), x);
});

test("the owed-duels query tests the marker with IS_NULL, not with an EQUAL on a null value (which matches nothing in Firestore REST)", () => {
  const q = owedQuery("AWAITING_OPPONENT", "pushedAt");
  const [status, marker] = q.where.compositeFilter.filters;
  assert.equal(status.fieldFilter.value.stringValue, "AWAITING_OPPONENT");
  assert.deepEqual(marker, { unaryFilter: { op: "IS_NULL", field: { fieldPath: "pushedAt" } } });
  assert.ok(!JSON.stringify(q.where).includes("nullValue"));
});

import { commandCountQueries, staleCommandsQuery } from "../src/admin.js";

test("the waiting commands are found by counting all of them and the finished ones", () => {
  const [all, finished] = commandCountQueries();
  assert.deepEqual(all, { from: [{ collectionId: "adminCommands" }] });
  assert.equal(finished.where.fieldFilter.field.fieldPath, "doneAt");
  assert.equal(finished.where.fieldFilter.op, "GREATER_THAN");
  // a timestamp: doneAt is stamped as one by both this job and the hourly GitHub fallback
  assert.equal(finished.where.fieldFilter.value.timestampValue, "1970-01-01T00:00:00Z");
});
test("only finished commands past the seven-day history are pruned", () => {
  const q = staleCommandsQuery(Date.parse("2026-12-17T12:00:00Z"));
  assert.equal(q.where.fieldFilter.field.fieldPath, "doneAt");
  assert.equal(q.where.fieldFilter.op, "LESS_THAN");
  assert.equal(q.where.fieldFilter.value.timestampValue, "2026-12-10T12:00:00.000Z");
  assert.equal(q.limit, 100);
});

import { withinBudget, ADMIN_CRON } from "../src/index.js";
import { commandCost } from "../src/admin.js";
import { SUBREQUEST_BUDGET } from "../src/google.js";
import { readFileSync } from "node:fs";

test("a busy moment is spread over runs, oldest duels first, within the fetch budget", () => {
  const planned = Array.from({ length: 30 }, (_, i) => ({ duelId: `d${i}`, send: i % 3 !== 0, at: 1000 - i }));
  const run = withinBudget(planned, 20);
  const cost = run.reduce((n, p) => n + (p.send ? 4 : 1), 0);
  assert.ok(cost <= 20, `spent ${cost}`);
  assert.equal(run[0].duelId, "d29", "the oldest goes first");
  assert.ok(run.length < planned.length, "the rest waits for the next run");
  assert.equal(withinBudget([], 20).length, 0);
  // a run's own work stays well inside a free invocation's 50 fetches
  assert.ok(SUBREQUEST_BUDGET + 6 <= 50);
});

test("the admin job's cron is the one wrangler.toml schedules", () => {
  const toml = readFileSync(new URL("../wrangler.toml", import.meta.url), "utf8");
  const crons = JSON.parse(toml.match(/crons = (\[.*\])/)[1]);
  assert.equal(crons.length, 2);
  assert.ok(crons.includes(ADMIN_CRON));
});

test("a command costs its writes, nothing when it is not due or already handled", () => {
  const now = new Date("2026-12-18T12:00:00Z");
  assert.equal(commandCost({ type: "grant" }, now), 2);
  assert.equal(commandCost({ type: "test" }, now), 3);
  assert.equal(commandCost({ type: "broadcast", texts: { tr: { title: "T", body: "b" }, en: { title: "E", body: "e" } } }, now), 4);
  assert.equal(commandCost({ type: "grant", sendAtMillis: now.getTime() + 60_000 }, now), 0);
  assert.equal(commandCost({ doneAt: now.getTime() - 1000 }, now), 0);
  assert.equal(commandCost({ doneAt: now.getTime() - 8 * 86_400_000 }, now), 1);
});

// ------------------------------------------------------------------ the developer's alerts

import { githubAlert, noteAlert, watchGithub, quietHours, GITHUB_QUIET_MS, ADMIN_TEST_ALERT, ALERT_STATE } from "../src/admin.js";

const H = 3_600_000;
/** 10:02 in Istanbul, when the worker's hourly look happens. */
const DAYTIME = Date.UTC(2026, 11, 18, 7, 2);

test("a test alert costs a read, the push and the stamp, and opens the panel's alerts page", () => {
  assert.equal(commandCost({ type: "admin_test", deviceId: "p1" }), 3);
  assert.equal(ADMIN_TEST_ALERT.type, "admin_alert");
  assert.equal(ADMIN_TEST_ALERT.tab, "Alerts");
  for (const v of Object.values(ADMIN_TEST_ALERT)) assert.equal(typeof v, "string", "FCM data values are strings");
});

test("GitHub's side counts as stopped after three quiet hours, or when its watch keeps failing", () => {
  assert.equal(githubAlert(null, DAYTIME), null, "before admin-watch ever ran");
  assert.equal(githubAlert({ lastRunAt: DAYTIME - 2 * H, ok: true }, DAYTIME), null);
  const quiet = githubAlert({ lastRunAt: DAYTIME - GITHUB_QUIET_MS - H, ok: true }, DAYTIME);
  assert.equal(quiet.key, "github-quiet");
  assert.match(quiet.body, /^Saatlik kontrol 4 saattir çalışmıyor/);
  assert.match(githubAlert({ lastRunAt: DAYTIME - 3 * 24 * H, ok: true }, DAYTIME).body, /3 gündür/);
  const failing = githubAlert({ lastRunAt: DAYTIME - H, ok: false, error: "PERMISSION_DENIED" }, DAYTIME);
  assert.equal(failing.key, "github-watch-failing");
  assert.match(failing.body, /PERMISSION_DENIED/);
  assert.equal(quietHours(Date.UTC(2026, 11, 18, 2, 2)), true, "05:02 Istanbul");
  assert.equal(quietHours(DAYTIME), false);
});

test("an alert sent from here lands in the same log and cooldowns as GitHub's", () => {
  const state = { sent: { old: DAYTIME - 9 * 24 * H, recent: DAYTIME - H }, log: Array.from({ length: 50 }, (_, i) => ({ key: `k${i}` })) };
  const next = noteAlert(state, { key: "github-quiet", title: "t", body: "b", tab: "Jobs" }, 2, DAYTIME);
  assert.deepEqual(next.sent, { recent: DAYTIME - H, "github-quiet": DAYTIME });
  assert.equal(next.log.length, 50);
  assert.deepEqual(next.log[0], { at: DAYTIME, key: "github-quiet", title: "t", body: "b", tab: "Jobs", digest: false, sent: 2 });
  assert.equal(noteAlert(undefined, { key: "a", title: "t", body: "b" }, 0, DAYTIME).log.length, 1);
});

/** A REST session that answers from [docs] and records what it was asked. */
function fakeSession(docs) {
  const calls = { get: [], send: [], patch: [] };
  return {
    calls,
    async get(path) { calls.get.push(path); return docs[path] ?? null; },
    async query(q) {
      const id = q.from[0].collectionId;
      return Object.entries(docs).filter(([p]) => p.startsWith(`${id}/`)).map(([p, data]) => ({ id: p.split("/")[1], data }));
    },
    async send(message) { calls.send.push(message); return { ok: true, status: 200, text: async () => "" }; },
    async patch(path, fields) { calls.patch.push({ path, fields }); docs[path] = { ...(docs[path] ?? {}), ...fields }; },
  };
}
const budget = (n) => { let left = n; return { spend: (k) => { if (k > left) return false; left -= k; return true; }, left: () => left }; };

test("when GitHub has stopped, the phones that want alerts hear it once a day", async () => {
  const docs = {
    "adminJobs/admin-watch": { lastRunAt: DAYTIME - 5 * H, ok: true },
    "adminDevices/p1": { token: "t1", alerts: true, digest: true },
    "adminDevices/p2": { token: "t2", alerts: false, digest: true },
  };
  const g = fakeSession(docs);
  const b = budget(40);
  await watchGithub(g, b.spend, DAYTIME);
  assert.deepEqual(g.calls.send.map((m) => m.token), ["t1"]);
  assert.equal(g.calls.send[0].data.key, "github-quiet");
  assert.equal(g.calls.send[0].data.type, "admin_alert");
  assert.equal(g.calls.patch[0].path, ALERT_STATE);
  assert.equal(b.left(), 40 - 5, "the record, the state, the phones, one send and the write");

  // an hour later: within the day's cooldown, nothing more
  await watchGithub(g, budget(40).spend, DAYTIME + H);
  assert.equal(g.calls.send.length, 1);
  assert.equal(g.calls.patch.length, 1);
});

test("a running GitHub costs one read; at night or out of budget nothing is sent", async () => {
  const fine = fakeSession({ "adminJobs/admin-watch": { lastRunAt: DAYTIME - H, ok: true }, "adminDevices/p1": { token: "t1", alerts: true } });
  const b = budget(40);
  await watchGithub(fine, b.spend, DAYTIME);
  assert.equal(b.left(), 39);
  assert.equal(fine.calls.send.length, 0);

  const stopped = { "adminJobs/admin-watch": { lastRunAt: DAYTIME - 10 * H, ok: true }, "adminDevices/p1": { token: "t1", alerts: true } };
  const night = fakeSession({ ...stopped });
  await watchGithub(night, budget(40).spend, Date.UTC(2026, 11, 18, 1, 2));
  assert.equal(night.calls.send.length, 0, "04:02 Istanbul: waits for the morning");

  const broke = fakeSession({ ...stopped });
  await watchGithub(broke, budget(2).spend, DAYTIME);
  assert.equal(broke.calls.send.length, 0);
  assert.equal(broke.calls.patch.length, 0);
});
