import test from "node:test";
import assert from "node:assert/strict";
import admin from "firebase-admin";
import {
  WATCH, backupView, compareWallet, nextWalletState, walletFindings, deviceFinding, wagerOutcome, addWager, pairTotals,
  pairFindings, parseGiftStatsId, addGift, dayKeyToIndex, flowsOf, hubFindings, referralFindings, leagueFindings, adFindings,
  adNumbers, isAdOutlier, mergeFinding, withHistory, shardOf, trimShard, periodAt, periodStartMs, istanbulDayKey, prunePair,
  runEconomyWatch,
} from "../lib/watchdog.js";
import { topAdOutliers } from "../lib/adminTasks.js";

const HOUR = 3_600_000;
const DAY = 86_400_000;
const NOW = Date.UTC(2026, 11, 18, 1, 30); // 04:30 in Istanbul, 18 December 2026
const P = periodAt(NOW);
const ts = (ms) => admin.firestore.Timestamp.fromMillis(ms);
const names = (uid) => uid.toUpperCase();

function backup(uid, over = {}) {
  return backupView(uid, {
    client: "android", walletId: "w1", earnedPeriod: P, goldBalance: 1000, goldSources: { game: 2000 }, goldOut: { rune: 1000 },
    lifetimeXp: 5000, xpSources: { game: 4000 }, lifetimeGamesPlayed: 40, periodXp: 4000, periodId: P, sealedAt: ts(NOW - DAY), nickname: uid,
    ...over,
  });
}

// ---------------------------------------------------------------- wallets

test("the league month and the gift day follow Istanbul time", () => {
  assert.equal(P, 2026 * 12 + 11);
  assert.equal(periodStartMs(P), Date.UTC(2026, 11, 1) - 3 * HOUR);
  assert.equal(istanbulDayKey(Date.UTC(2026, 11, 17, 21, 1)), "20261218");
  assert.equal(istanbulDayKey(Date.UTC(2026, 11, 17, 20, 59)), "20261217");
});

test("honest play balances: what came in minus what went out is the change in the balance", () => {
  const prev = nextWalletState(undefined, backup("a"));
  const cur = backup("a", { goldBalance: 1500, goldSources: { game: 2500, ad: 500 }, goldOut: { rune: 1000, store: 500 }, sealedAt: ts(NOW) });
  const c = compareWallet(prev, cur);
  assert.equal(c.comparable, true);
  assert.equal(c.unexplainedGold, 0);
  assert.deepEqual(c.minted, { game: 500, ad: 500 });
  assert.deepEqual(c.burned, { store: 500 });
  assert.deepEqual(walletFindings("a", "A", c, NOW), []);
});

test("gold that was neither earned nor accounted for is found, even when it was spent before the next backup", () => {
  const prev = nextWalletState(undefined, backup("a"));
  // 50,000 typed in, 30,000 of it spent on runes right away
  const cur = backup("a", { goldBalance: 21_000, goldSources: { game: 2000 }, goldOut: { rune: 31_000 }, sealedAt: ts(NOW) });
  const c = compareWallet(prev, cur);
  assert.equal(c.unexplainedGold, 50_000);
  const [f] = walletFindings("a", "Ali", c, NOW);
  assert.equal(f.kind, "wallet");
  assert.equal(f.severity, "high");
  assert.equal(f.id, "wallet_a");
  assert.equal(f.intervalEnd, NOW);
  assert.match(f.lines.join(" "), /Açıklanamayan altın: \+50\.000/);
});

test("XP beyond the logged earnings and the rune bonus is found; within the rune bonus it is not", () => {
  const prev = nextWalletState(undefined, backup("a"));
  const fine = compareWallet(prev, backup("a", { lifetimeXp: 6300, xpSources: { game: 5000 }, sealedAt: ts(NOW) }));
  assert.ok(fine.unexplainedXp <= 0);
  const bad = compareWallet(prev, backup("a", { lifetimeXp: 25_000, xpSources: { game: 5000 }, sealedAt: ts(NOW) }));
  const found = walletFindings("a", "A", bad, NOW).find((f) => f.kind === "xp");
  assert.equal(found.severity, "high");
});

test("nothing is compared across a browser save, another wallet, a reset log or a gap of months", () => {
  const prev = nextWalletState(undefined, backup("a"));
  assert.equal(compareWallet(prev, backup("a", { client: "web", goldBalance: 99_999, sealedAt: ts(NOW) })).reason, "web");
  assert.equal(compareWallet(prev, backup("a", { walletId: "w2", goldBalance: 99_999, sealedAt: ts(NOW) })).reason, "lineage");
  assert.equal(compareWallet(prev, backup("a", { goldSources: { game: 10 }, goldBalance: 99_999, sealedAt: ts(NOW) })).reason, "log-reset");
  assert.equal(compareWallet(prev, backup("a", { earnedPeriod: P + 2, sealedAt: ts(NOW) })).reason, "period-gap");
  assert.equal(compareWallet(undefined, backup("a")).reason, "first");
  assert.equal(compareWallet(prev, backup("a")).reason, "stale");
});

test("a browser save moves the latest balance but keeps the phone's baseline", () => {
  const prev = nextWalletState(undefined, backup("a"));
  const web = nextWalletState(prev, backup("a", { client: "web", goldBalance: 7000, sealedAt: ts(NOW - HOUR) }));
  assert.equal(web.g, 1000);
  assert.equal(web.b, 7000);
  const c = compareWallet(web, backup("a", { goldBalance: 1200, goldSources: { game: 2200 }, sealedAt: ts(NOW) }));
  assert.equal(c.unexplainedGold, 0);
});

test("app versions without a wallet id are compared, but never called more than medium", () => {
  const prev = nextWalletState(undefined, backup("a", { walletId: "", goldOut: undefined }));
  const c = compareWallet(prev, backup("a", { walletId: "", goldOut: undefined, goldBalance: 200_000, sealedAt: ts(NOW) }));
  assert.equal(c.legacy, true);
  const [f] = walletFindings("a", "A", c, NOW);
  assert.equal(f.severity, "medium");
  assert.match(f.lines.join(" "), /Eski uygulama sürümü/);
});

test("across a month boundary the old month's last hours are allowed for", () => {
  const lastDay = periodStartMs(P) - 2 * HOUR;
  const prev = nextWalletState(undefined, backup("a", { earnedPeriod: P - 1, sealedAt: ts(lastDay) }));
  // two hours of the old month (16,000 allowed) plus 500 earned in the new one
  const ok = compareWallet(prev, backup("a", { goldBalance: 1000 + 15_000 + 500, goldSources: { game: 500 }, goldOut: {}, sealedAt: ts(NOW) }));
  assert.equal(ok.crossPeriod, true);
  assert.ok(ok.unexplainedGold <= 0);
  const bad = compareWallet(prev, backup("a", { goldBalance: 200_000, goldSources: { game: 500 }, goldOut: {}, sealedAt: ts(NOW) }));
  const [f] = walletFindings("a", "A", bad, NOW);
  assert.equal(f.severity, "medium", "an estimate is never high on its own");
});

test("an account that keeps going back and forth between two phones is noted, quietly", () => {
  let s = nextWalletState(undefined, backup("a", { walletId: "p1", sealedAt: ts(NOW - 6 * DAY) }));
  s = nextWalletState(s, backup("a", { walletId: "p2", sealedAt: ts(NOW - 5 * DAY) }));
  s = nextWalletState(s, backup("a", { walletId: "p1", sealedAt: ts(NOW - 4 * DAY) }));
  assert.equal(deviceFinding("a", s, NOW), null);
  s = nextWalletState(s, backup("a", { walletId: "p2", sealedAt: ts(NOW - 3 * DAY) }));
  const f = deviceFinding("a", s, NOW);
  assert.equal(f.severity, "low");
  assert.equal(f.metric.switches, 2);
  assert.equal(deviceFinding("a", s, NOW + 20 * DAY), null, "old switches fall out of the window");
});

// ---------------------------------------------------------------- wagers, gifts, hubs

function wager(over) {
  return {
    challengerUid: "c", opponentUid: "d", stake: 1000, stakeAt: ts(NOW - 3 * DAY), status: "COMPLETE", challengerScore: 30, opponentScore: 0,
    challengerCorrectCount: 5, opponentCorrectCount: 0, wordIds: [1, 2, 3, 4, 5], acceptedAt: ts(NOW - 3 * DAY + HOUR), ...over,
  };
}

test("a finished wager is read the way the phones settle it", () => {
  const w = wagerOutcome(wager({}), NOW);
  assert.equal(w.key, "c|d");
  assert.equal(w.winner, "a");
  assert.equal(w.zeroLoss, true);
  assert.equal(wagerOutcome(wager({ challengerScore: 10, opponentScore: 10 }), NOW).winner, null);
  assert.equal(wagerOutcome(wager({ status: "FORFEIT" }), NOW).forfeit, true);
  const late = wagerOutcome(wager({ status: "ACCEPTED", acceptedAt: ts(NOW - DAY) }), NOW);
  assert.equal(late.forfeit, true, "accepted and never played: the challenger's phone will claim the pot");
  assert.equal(wagerOutcome(wager({ status: "DECLINED" }), NOW).decided, false);
  assert.equal(wagerOutcome(wager({ stake: 0 }), NOW), null);
  assert.equal(wagerOutcome({ challengerUid: "c", opponentUid: "d", status: "COMPLETE" }, NOW), null, "a plain duel is not a wager");
});

test("one account always losing to another, with nothing right, is win-trading", () => {
  const pairs = new Map();
  for (let i = 0; i < 5; i++) addWager(pairs, wagerOutcome(wager({ stakeAt: ts(NOW - (i + 2) * DAY) }), NOW));
  const t = pairTotals(pairs.get("c|d"), Math.floor(NOW / DAY));
  assert.equal(t.decided, 5);
  assert.equal(t.flowAB, -5000);
  const [f] = pairFindings("c", "d", t, names);
  assert.equal(f.kind, "pair");
  assert.equal(f.severity, "high");
  assert.deepEqual(f.uids, ["c", "d"]);
  assert.equal(f.amount, 5000);
  assert.match(f.lines.join(" "), /hiç doğru cevap vermeden/);
});

test("friends who win and lose against each other are left alone", () => {
  const pairs = new Map();
  for (let i = 0; i < 6; i++) {
    const cWins = i % 2 === 0;
    addWager(pairs, wagerOutcome(wager({ challengerScore: cWins ? 30 : 10, opponentScore: cWins ? 10 : 30, opponentCorrectCount: 2, challengerCorrectCount: 2 }), NOW));
  }
  assert.deepEqual(pairFindings("c", "d", pairTotals(pairs.get("c|d"), Math.floor(NOW / DAY)), names), []);
});

test("the pair history forgets days older than the window", () => {
  const pairs = new Map();
  addWager(pairs, wagerOutcome(wager({ stakeAt: ts(NOW - 40 * DAY) }), NOW));
  assert.equal(prunePair(pairs.get("c|d"), Math.floor(NOW / DAY)), false);
});

test("gift counters are read from their ids", () => {
  assert.deepEqual(parseGiftStatsId("20261216_AbC123"), { day: "20261216", to: "AbC123" });
  assert.deepEqual(parseGiftStatsId("20261216"), { day: "20261216", to: null });
  assert.deepEqual(parseGiftStatsId("in_20261216"), { day: "20261216", to: null });
  assert.equal(parseGiftStatsId("junk"), null);
  assert.equal(dayKeyToIndex("20261216"), Math.floor(Date.UTC(2026, 11, 16) / DAY));
});

test("several accounts feeding one, by gifts and lost wagers, is a hub", () => {
  const pairs = new Map();
  const day = Math.floor(NOW / DAY) - 2;
  for (const s of ["s1", "s2", "s3", "s4"]) for (let k = 0; k < 3; k++) addGift(pairs, { from: s, to: "hub", day: day - k, gold: 1100 });
  const flows = [...pairs.entries()].map(([key, st]) => { const [a, b] = key.split("|"); return flowsOf(a, b, pairTotals(st, day + 2)); });
  const [f] = hubFindings(flows, names);
  assert.equal(f.kind, "hub");
  assert.equal(f.severity, "medium");
  assert.equal(f.uids[0], "hub");
  assert.equal(f.amount, 4 * 3300);
  // one sender gifting back most of it is not one-sided
  addGift(pairs, { from: "hub", to: "s1", day, gold: 3000 });
  const flows2 = [...pairs.entries()].map(([key, st]) => { const [a, b] = key.split("|"); return flowsOf(a, b, pairTotals(st, day + 2)); }).filter(Boolean);
  assert.deepEqual(hubFindings(flows2, names), [], "three one-sided senders of 3,300 stay under the total");
});

test("big one-way gifting between two friends is only a low note", () => {
  const pairs = new Map();
  for (let k = 0; k < 15; k++) addGift(pairs, { from: "x", to: "y", day: Math.floor(NOW / DAY) - k - 1, gold: 1100 });
  const t = pairTotals(pairs.get("x|y"), Math.floor(NOW / DAY));
  const f = pairFindings("x", "y", t, names).find((g) => g.kind === "gifts");
  assert.equal(f.severity, "low");
  assert.deepEqual(f.uids, ["y", "x"]);
});

// ---------------------------------------------------------------- referrals, league, ads

test("referral payouts for invitees who never came back are farming; active invitees are not", () => {
  const grants = Array.from({ length: 6 }, (_, i) => ({ invitee: `i${i}`, inviter: "boss", grantedAt: NOW - 10 * DAY }));
  const gone = referralFindings(grants, () => false, NOW, names);
  assert.equal(gone.length, 1);
  assert.equal(gone[0].severity, "medium");
  assert.equal(referralFindings(grants, () => true, NOW, names).length, 0);
  assert.equal(referralFindings(grants, () => null, NOW, names).length, 0, "too early to tell");
  const many = Array.from({ length: 12 }, (_, i) => ({ invitee: `i${i}`, inviter: "boss", grantedAt: NOW - 10 * DAY }));
  assert.equal(referralFindings(many, () => false, NOW, names)[0].severity, "high");
});

test("a league score no honest pace reaches, or that the earning log does not explain, is found", () => {
  const start = periodStartMs(P);
  const hours = (NOW - start) / HOUR;
  const rows = [
    { uid: "imp", nickname: "Imp", periodXp: 30000 + Math.ceil(hours * 3000) + 1, totalXp: 9_999_999 },
    { uid: "fast", nickname: "Fast", periodXp: Math.ceil(hours * 600), totalXp: 9_999_999 },
    { uid: "gap", nickname: "Gap", periodXp: 20_000, totalXp: 900_000 },
    { uid: "ok", nickname: "Ok", periodXp: 20_000, totalXp: 900_000 },
  ];
  const backups = new Map([
    ["gap", backup("gap", { periodXp: 20_000 })],
    ["ok", backup("ok", { periodXp: 20_000 })],
  ]);
  const sources = new Map([["gap", { game: 6000, achievement: 14_000 }], ["ok", { game: 19_000, online: 1000 }]]);
  const found = leagueFindings(rows, P, NOW, backups, sources);
  const by = Object.fromEntries(found.map((f) => [f.uids[0], f.severity]));
  assert.deepEqual(by, { imp: "high", fast: "medium", gap: "medium" });
});

test("ad clicks and ad farming are read from the device counters", () => {
  const n = adNumbers({
    "ad__home__interstitial_shown": 4, "ad__hint__reward_earned": 6, "ad__hint__reward_skipped": 1, "ad__hint__clicked": 3,
    "rev__hint__micros": 120_000, "app__open__count": 9,
  });
  assert.deepEqual(n, { shown: 11, rewarded: 6, clicks: 3, revMicros: 120_000 });
  assert.equal(isAdOutlier(n), true);
  assert.equal(isAdOutlier({ shown: 30, rewarded: 20, clicks: 1, revMicros: 10_000 }), false);
  const top = topAdOutliers([
    { uid: "a", shown: 10, rewarded: 45, clicks: 0, revMicros: 0 },
    { uid: "b", shown: 10, rewarded: 0, clicks: 4, revMicros: 0 },
    { uid: "c", shown: 10, rewarded: 1, clicks: 0, revMicros: 0 },
  ]);
  assert.deepEqual(top.map((r) => r.uid), ["b", "a"]);
  const found = adFindings([{ day: "2026-12-17", devices: 50, revMicros: 3_000_000, rows: [
    { uid: "clicker", shown: 10, rewarded: 2, clicks: 7, revMicros: 50_000 },
    { uid: "farmer", shown: 60, rewarded: 60, clicks: 0, revMicros: 100_000 },
    { uid: "whale", shown: 8, rewarded: 1, clicks: 0, revMicros: 1_000_000 },
    { uid: "fine", shown: 10, rewarded: 10, clicks: 1, revMicros: 10_000 },
  ] }], names);
  assert.deepEqual(Object.fromEntries(found.map((f) => [f.uids[0], f.severity])), { clicker: "high", farmer: "medium", whale: "medium" });
});

// ---------------------------------------------------------------- merging and history

const finding = (over = {}) => ({ id: "wallet_a", kind: "wallet", severity: "medium", title: "t", lines: ["l"], uids: ["a"], amount: 6000, metric: {}, intervalEnd: 100, ...over });

test("a new finding opens and alerts; the same interval is never counted twice", () => {
  const first = mergeFinding(undefined, finding(), NOW);
  assert.equal(first.alert, true);
  assert.equal(first.doc.status, "open");
  assert.equal(first.doc.total, 6000);
  assert.equal(mergeFinding(first.doc, finding(), NOW + 1), null);
});

test("wallet evidence adds up, and the total decides how serious it is", () => {
  const first = mergeFinding(undefined, finding(), NOW).doc;
  const second = mergeFinding(first, finding({ intervalEnd: 200, amount: 20_000 }), NOW + 1);
  assert.equal(second.doc.total, 26_000);
  assert.equal(second.doc.severity, "high");
  assert.equal(second.alert, true, "it turned high");
  assert.equal(second.doc.seenCount, 2);
});

test("a closed wallet finding opens again with new evidence, keeping the developer's note", () => {
  const closed = { ...mergeFinding(undefined, finding(), NOW).doc, status: "dismissed", note: "test hesabı", closedAmount: 6000 };
  const again = mergeFinding(closed, finding({ intervalEnd: 300 }), NOW + 1);
  assert.equal(again.doc.status, "open");
  assert.equal(again.alert, true);
  assert.equal(again.doc.note, "test hesabı");
  assert.match(again.doc.lines.join(" "), /yanlış alarm olarak kapatılmıştı \(6\.000\)/);
  assert.equal(again.doc.total, 6000, "the count starts again: what was closed is not added twice");
});

test("a closed window finding stays closed until it has grown", () => {
  const pair = finding({ id: "pair_c_d", kind: "pair", amount: 5000, intervalEnd: undefined });
  const dismissed = { ...mergeFinding(undefined, pair, NOW).doc, status: "dismissed", closedAmount: 5000 };
  const same = mergeFinding(dismissed, pair, NOW + 1);
  assert.equal(same.doc.status, "dismissed");
  assert.equal(same.alert, false);
  const grown = mergeFinding(dismissed, { ...pair, amount: 7600 }, NOW + 2);
  assert.equal(grown.doc.status, "open");
  assert.equal(grown.alert, true);
  const resolved = { ...dismissed, status: "resolved" };
  assert.equal(mergeFinding(resolved, { ...pair, amount: 6300 }, NOW + 3).doc.status, "open", "a quarter more reopens a resolved one");
});

test("someone punished before weighs more, within the evidence's ceiling", () => {
  assert.equal(withHistory(finding({ severity: "medium" }), 2).severity, "high");
  assert.equal(withHistory(finding({ severity: "medium" }), 1).severity, "medium");
  assert.equal(withHistory(finding({ severity: "medium", maxSeverity: "medium" }), 3).severity, "medium");
  assert.match(withHistory(finding(), 1).lines.join(" "), /1 ceza/);
});

test("shards are stable and stay under the document limit", () => {
  assert.equal(shardOf("abc"), shardOf("abc"));
  for (const k of ["a", "b", "uid123", "zz"]) assert.ok(shardOf(k) >= 0 && shardOf(k) < WATCH.SHARDS);
  const m = new Map(Array.from({ length: 2000 }, (_, i) => [`u${i}`, { t: i, pad: "x".repeat(100) }]));
  const trimmed = trimShard(m, (v) => v.t, 50_000);
  assert.ok(JSON.stringify(Object.fromEntries(trimmed)).length <= 50_000);
  assert.ok(trimmed.has("u1999") && !trimmed.has("u0"), "the most recently seen stay");
});

// ---------------------------------------------------------------- the whole run, against an in-memory Firestore

function fakeDb(seed) {
  const store = new Map(Object.entries(seed));
  const stats = { reads: 0, deleted: [] };
  const val = (v) => (v && typeof v.toMillis === "function" ? v.seconds * 1e6 + v.nanoseconds / 1e3 : v);
  const cmp = (x, y) => (val(x) < val(y) ? -1 : val(x) > val(y) ? 1 : 0);
  const ref = (path) => {
    const seg = path.split("/");
    const parentDoc = seg.length > 2 ? ref(seg.slice(0, -2).join("/")) : null;
    return { path, id: seg[seg.length - 1], parent: { id: seg[seg.length - 2], parent: parentDoc }, get: async () => snap(path), set: async (d, o) => write(path, d, o) };
  };
  const snap = (path, fields) => {
    const data = store.get(path);
    const shown = data && fields ? Object.fromEntries(fields.filter((f) => f in data).map((f) => [f, data[f]])) : data;
    return { id: path.split("/").pop(), exists: data !== undefined, ref: ref(path), path, get: (f) => shown?.[f], data: () => (shown ? { ...shown } : undefined) };
  };
  const query = (match, q = { where: [], order: null, dir: "asc", limit: Infinity, after: null, fields: null }) => ({
    where(f, op, v) { return query(match, { ...q, where: [...q.where, [f, op, v]] }); },
    orderBy(f, dir = "asc") { return query(match, { ...q, order: f, dir }); },
    limit(n) { return query(match, { ...q, limit: n }); },
    startAfter(doc) { return query(match, { ...q, after: doc }); },
    select(...fields) { assert.ok(!fields.includes("itemsJson"), "the drawings stay on the server"); return query(match, { ...q, fields }); },
    async get() {
      let hits = [...store.keys()].filter(match).filter((p) => q.where.every(([f, op, v]) => {
        const x = store.get(p)[f];
        if (x === undefined) return false;
        const c = cmp(x, v);
        return op === "==" ? c === 0 : op === ">" ? c > 0 : op === ">=" ? c >= 0 : op === "<" ? c < 0 : op === "<=" ? c <= 0 : false;
      }));
      const key = (p) => (q.order ? store.get(p)[q.order] : null);
      hits.sort((x, y) => (q.order ? cmp(key(x), key(y)) * (q.dir === "desc" ? -1 : 1) : 0) || (x < y ? -1 : x > y ? 1 : 0));
      if (q.after) {
        const at = hits.indexOf(q.after.path);
        hits = at >= 0 ? hits.slice(at + 1) : hits;
      }
      hits = hits.slice(0, q.limit);
      stats.reads += hits.length;
      const docs = hits.map((p) => snap(p, q.fields));
      return { empty: docs.length === 0, size: docs.length, docs };
    },
  });
  const write = (path, data, opts) => store.set(path, opts?.merge ? { ...(store.get(path) ?? {}), ...data } : { ...data });
  return {
    stats, store,
    doc: (path) => ref(path),
    collection: (name) => query((p) => p.split("/").length === 2 && p.startsWith(name + "/")),
    collectionGroup: (name) => query((p) => { const s = p.split("/"); return s.length >= 2 && s[s.length - 2] === name; }),
    async getAll(...refs) { const r = refs.filter((x) => x && x.path); stats.reads += r.length; return r.map((x) => snap(x.path)); },
    async runTransaction(fn) { return fn({ get: async (r) => snap(r.path), set: (r, d, o) => write(r.path, d, o) }); },
    batch() {
      const ops = [];
      return {
        set(r, d, o) { ops.push(() => write(r.path, d, o)); },
        delete(r) { ops.push(() => { store.delete(r.path); stats.deleted.push(r.path); }); },
        async commit() { assert.ok(ops.length <= 500, "a batch holds at most 500 writes"); ops.forEach((op) => op()); },
      };
    },
  };
}

function seedWorld(now) {
  const seed = {
    "users/u_a/backup/state": { client: "android", walletId: "w1", earnedPeriod: P, goldBalance: 1000, goldSources: { game: 2000 }, goldOut: { rune: 1000 },
      lifetimeXp: 5000, xpSources: { game: 4000 }, lifetimeGamesPlayed: 40, sealedAt: ts(now - DAY), nickname: "Ali" },
    "users/u_b/backup/state": { client: "android", walletId: "wb", earnedPeriod: P, goldBalance: 1000, goldSources: { game: 2000 }, goldOut: {},
      lifetimeXp: 5000, xpSources: { game: 4000 }, lifetimeGamesPlayed: 40, sealedAt: ts(now - DAY), nickname: "Banu" },
    "moderationStrikes/u_a": { count: 1 },
    "users/u_c": { nickname: "Cem" },
    "users/u_d": { nickname: "Deniz" },
  };
  for (let i = 0; i < 5; i++) {
    seed[`duels/w${i}`] = { challengerUid: "u_c", opponentUid: "u_d", challengerName: "Cem", opponentName: "Deniz", stake: 1000, stakeAt: ts(now - (i + 2) * DAY),
      status: "COMPLETE", challengerScore: 30, opponentScore: 0, challengerCorrectCount: 5, opponentCorrectCount: 0, wordIds: [1, 2, 3, 4, 5], itemsJson: "{}" };
  }
  seed["duels/fresh"] = { ...seed["duels/w0"], stakeAt: ts(now - HOUR), status: "AWAITING_OPPONENT" };
  seed["duels/plain"] = { challengerUid: "u_c", opponentUid: "u_d", status: "COMPLETE", createdAt: now - DAY };
  for (const s of ["s1", "s2", "s3", "s4"]) {
    for (const d of ["20261214", "20261215", "20261216"]) {
      seed[`users/${s}/giftStats/${d}_hub`] = { gold: 1100, lastGift: "g" };
      seed[`users/${s}/giftStats/${d}`] = { gold: 1100, count: 1, lastGift: "g", lastTo: "hub" };
    }
    seed[`users/hub/giftStats/in_20261216`] = { gold: 4400, lastGift: "g" };
  }
  seed[`users/s1/giftStats/${istanbulDayKey(now)}_hub`] = { gold: 1100, lastGift: "g" };
  return seed;
}

test("a night's run: wallets, wagers, gifts, findings, cursors and the summary", async () => {
  const db = fakeDb(seedWorld(NOW));
  const first = await runEconomyWatch(db, NOW - 12 * HOUR);
  assert.equal(first.backups, 2, "the first night only sets the baselines");
  assert.equal(db.store.get("econFindings/wallet_u_a"), undefined);

  // the next day: Ali's balance jumps by 30,000 with 500 earned; Banu plays honestly
  db.store.set("users/u_a/backup/state", { ...db.store.get("users/u_a/backup/state"), goldBalance: 31_000, goldSources: { game: 2500 }, sealedAt: ts(NOW - HOUR) });
  db.store.set("users/u_b/backup/state", { ...db.store.get("users/u_b/backup/state"), goldBalance: 1500, goldSources: { game: 2700 }, goldOut: { store: 200 }, sealedAt: ts(NOW - HOUR) });
  const report = await runEconomyWatch(db, NOW);
  assert.equal(report.backups, 2);

  const wallet = db.store.get("econFindings/wallet_u_a");
  assert.equal(wallet.severity, "high");
  assert.equal(wallet.amount, 29_500);
  assert.deepEqual(wallet.names, ["Ali"]);
  assert.match(wallet.lines.join(" "), /Daha önce 1 ceza/);
  assert.equal(db.store.get("econFindings/wallet_u_b"), undefined, "honest play is not a finding");

  const pair = db.store.get("econFindings/pair_u_c_u_d");
  assert.equal(pair.severity, "high");
  assert.equal(pair.title, "Deniz → Cem: tek yönlü bahis akışı");

  const hub = db.store.get("econFindings/hub_hub");
  assert.equal(hub.severity, "medium");
  assert.equal(hub.amount, 13_200);

  // gift counters of closed days were folded in and deleted; today's stays for the phones
  assert.equal([...db.store.keys()].filter((k) => k.includes("/giftStats/20261216")).length, 0);
  assert.ok(db.store.has(`users/s1/giftStats/${istanbulDayKey(NOW)}_hub`));
  assert.ok(!db.store.has("users/hub/giftStats/in_20261216"));

  const state = db.store.get("econWatch/state");
  assert.equal(state.runningUntil, 0, "the lease is let go");
  assert.ok(state.backupCursor.s > 0 && state.wagerCursor.s > 0);
  const summary = db.store.get("econWatch/summary");
  assert.equal(summary.supply.gold, 32_500);
  assert.deepEqual(summary.open, { high: 2, medium: 1, low: 0 });
  assert.ok(report.alerts.some((a) => a.id === "wallet_u_a"));

  // a third run with nothing new: the wallet interval is not counted again, wagers are not read again
  const third = await runEconomyWatch(db, NOW + HOUR);
  assert.equal(third.backups, 0);
  assert.equal(third.wagers, 0);
  assert.equal(db.store.get("econFindings/wallet_u_a").total, 29_500);
  assert.equal(db.store.get("econFindings/pair_u_c_u_d").seenCount, 3, "window findings are refreshed once a run");
  assert.equal(third.alerts.length, 0);
});

test("a run that finds another still going steps aside", async () => {
  const db = fakeDb({ "econWatch/state": { runningUntil: NOW + 60_000 } });
  assert.equal(await runEconomyWatch(db, NOW), null);
});
