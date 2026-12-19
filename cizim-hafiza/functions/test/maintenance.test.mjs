import test from "node:test";
import assert from "node:assert/strict";
import { migratedWebEmail } from "../lib/maintenance.js";

test("an old browser account moves to the owned domain, keeping its user name", () => {
  assert.equal(migratedWebEmail("ahmet_34@users.karalak.app"), "ahmet_34@users.karalak.com");
});

test("anything else is left alone", () => {
  assert.equal(migratedWebEmail("ahmet@users.karalak.com"), null);
  assert.equal(migratedWebEmail("someone@gmail.com"), null);
  assert.equal(migratedWebEmail("@users.karalak.app"), null);
  assert.equal(migratedWebEmail(undefined), null);
});

import { withoutUid } from "../lib/maintenance.js";

test("a deleted account's rows leave the published table", () => {
  const rows = [{ uid: "a", nickname: "A" }, { uid: "b", nickname: "B" }, { uid: null, nickname: "bot" }];
  assert.deepEqual(withoutUid(rows, "a"), [{ uid: "b", nickname: "B" }, { uid: null, nickname: "bot" }]);
});

test("an untouched table is handed back as it is (nothing to write)", () => {
  const rows = [{ uid: "b" }];
  assert.equal(withoutUid(rows, "a"), rows);
  assert.equal(withoutUid(undefined, "a"), undefined);
});

import { duelIsStale, runCleanupOldDuels, DUEL_KEEP_MS, DUEL_DELETES_PER_RUN } from "../lib/maintenance.js";

const NOW = 1_800_000_000_000;
const DAY = 86_400_000;

test("a duel nothing happened to for 30 days goes; a younger one stays", () => {
  assert.equal(duelIsStale({ createdAt: NOW - DUEL_KEEP_MS }, NOW), true);
  assert.equal(duelIsStale({ createdAt: NOW - DUEL_KEEP_MS + 1 }, NOW), false);
  assert.equal(duelIsStale({ createdAt: NOW - 45 * DAY, completedAt: null }, NOW), true);
});

test("a played duel counts from when it was played, so a late answer still reaches the challenger", () => {
  assert.equal(duelIsStale({ createdAt: NOW - 45 * DAY, completedAt: NOW - 2 * DAY }, NOW), false);
  assert.equal(duelIsStale({ createdAt: NOW - 90 * DAY, completedAt: NOW - 31 * DAY }, NOW), true);
});

test("a wager that still owes either side gold stays, however old; a settled one goes", () => {
  const old = { createdAt: NOW - 400 * DAY, completedAt: NOW - 400 * DAY };
  assert.equal(duelIsStale({ ...old, cOpen: true, oOpen: false }, NOW), false);
  assert.equal(duelIsStale({ ...old, cOpen: false, oOpen: true }, NOW), false);
  assert.equal(duelIsStale({ ...old, cOpen: false, oOpen: false }, NOW), true);
});

test("a completedAt far in the future (wrong phone date or forged) cannot keep a duel forever", () => {
  assert.equal(duelIsStale({ createdAt: NOW - 45 * DAY, completedAt: NOW + 365 * DAY }, NOW), true);
  // a phone a few hours fast is believed
  assert.equal(duelIsStale({ createdAt: NOW - 45 * DAY, completedAt: NOW + 3 * 3_600_000 }, NOW), false);
});

/** Just enough of Firestore for runCleanupOldDuels: one range query on createdAt, ordered, paged, selected; batched deletes. */
function fakeDb(rows) {
  const store = new Map(rows.map((r) => [r.id, r]));
  const stats = { reads: 0, deleted: [], pages: 0 };
  const query = (q) => ({
    where(field, op, value) { assert.deepEqual([field, op], ["createdAt", "<"]); return query({ ...q, below: value }); },
    orderBy(field) { assert.equal(field, "createdAt"); return query(q); },
    select(...fields) { assert.ok(!fields.includes("itemsJson"), "the drawings stay on the server"); return query({ ...q, fields }); },
    startAfter(doc) { return query({ ...q, after: doc }); },
    limit(n) { return query({ ...q, limit: n }); },
    async get() {
      let hits = [...store.values()].filter((r) => typeof r.createdAt === "number" && r.createdAt < q.below)
        .sort((a, b) => a.createdAt - b.createdAt || (a.id < b.id ? -1 : 1));
      if (q.after) hits = hits.filter((r) => r.createdAt > q.after.at || (r.createdAt === q.after.at && r.id > q.after.id));
      hits = hits.slice(0, q.limit);
      stats.reads += hits.length;
      stats.pages++;
      const docs = hits.map((r) => ({
        id: r.id, at: r.createdAt, ref: { id: r.id },
        data: () => Object.fromEntries(q.fields.filter((f) => f in r).map((f) => [f, r[f]])),
      }));
      return { empty: docs.length === 0, size: docs.length, docs };
    },
  });
  return {
    stats, store,
    collection(name) { assert.equal(name, "duels"); return query({}); },
    batch() {
      const refs = [];
      return { delete(ref) { refs.push(ref); }, async commit() { for (const ref of refs) { store.delete(ref.id); stats.deleted.push(ref.id); } } };
    },
  };
}

test("the nightly run deletes idle duels and leaves the rest, without reading the recent ones", async () => {
  const db = fakeDb([
    { id: "idle", createdAt: NOW - 40 * DAY, completedAt: NOW - 39 * DAY, itemsJson: "x" },
    { id: "neverPlayed", createdAt: NOW - 31 * DAY, completedAt: null },
    { id: "playedLate", createdAt: NOW - 40 * DAY, completedAt: NOW - DAY },
    { id: "owesGold", createdAt: NOW - 60 * DAY, stake: 500, cOpen: true, oOpen: false },
    { id: "settledWager", createdAt: NOW - 60 * DAY, stake: 500, cOpen: false, oOpen: false },
    { id: "recent", createdAt: NOW - 3 * DAY },
  ]);
  assert.equal(await runCleanupOldDuels(db, NOW), 3);
  assert.deepEqual([...db.stats.deleted].sort(), ["idle", "neverPlayed", "settledWager"]);
  assert.deepEqual([...db.store.keys()].sort(), ["owesGold", "playedLate", "recent"]);
  assert.equal(db.stats.reads, 5);
});

test("a pile of duels that must stay does not hold back the idle ones behind it", async () => {
  const kept = Array.from({ length: 700 }, (_, i) => ({ id: `w${String(i).padStart(4, "0")}`, createdAt: NOW - 300 * DAY, cOpen: true }));
  const idle = Array.from({ length: 5 }, (_, i) => ({ id: `d${i}`, createdAt: NOW - 100 * DAY + i }));
  const db = fakeDb([...kept, ...idle]);
  assert.equal(await runCleanupOldDuels(db, NOW), 5);
  assert.equal(db.store.size, 700);
});

test("one night deletes at most its share, the rest goes on the next nights", async () => {
  const rows = Array.from({ length: DUEL_DELETES_PER_RUN + 250 }, (_, i) => ({ id: `d${String(i).padStart(5, "0")}`, createdAt: NOW - 200 * DAY + i }));
  const db = fakeDb(rows);
  assert.equal(await runCleanupOldDuels(db, NOW), DUEL_DELETES_PER_RUN);
  assert.equal(db.store.size, 250);
  // the oldest go first
  assert.ok(db.store.has(`d${String(DUEL_DELETES_PER_RUN + 249).padStart(5, "0")}`));
  assert.equal(await runCleanupOldDuels(db, NOW), 250);
  assert.equal(db.store.size, 0);
  // nothing left: a single empty page, no endless loop
  db.stats.pages = 0;
  assert.equal(await runCleanupOldDuels(db, NOW), 0);
  assert.equal(db.stats.pages, 1);
});
