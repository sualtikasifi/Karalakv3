import { test } from "node:test";
import assert from "node:assert/strict";
import { capPerDevice, returnRate, planBroadcast, weekTopic, staleStatDays, fallbackMayRun, FALLBACK_GRACE_MS } from "../lib/adminTasks.js";

test("a device's counters are held to what one phone can produce in a day", () => {
  assert.equal(capPerDevice("app__open__count", 5), 5);
  assert.equal(capPerDevice("app__open__count", 9_999_999), 2000);
  assert.equal(capPerDevice("rev__reward__micros", 90_000_000), 20_000_000);
  assert.equal(capPerDevice("app__open__count", -4), 0);
  assert.equal(capPerDevice("rd__room", 120_000), 120_000);
  assert.equal(capPerDevice("rd__room", 9_999_999), 500_000);
  assert.equal(capPerDevice("app__open__count", "12"), 0);
  assert.equal(capPerDevice("app__open__count", NaN), 0);
});

test("the return rate is the share of the earlier day that came back", () => {
  assert.equal(returnRate(new Set(["a", "b", "c", "d"]), new Set(["a", "b", "z"])), 0.5);
  assert.equal(returnRate(new Set(["a"]), new Set()), 0);
  assert.equal(returnRate(new Set(), new Set(["a"])), null);
});

test("the week topic is the ISO week, named the way the app subscribes", () => {
  assert.equal(weekTopic(new Date("2026-11-07T10:00:00Z")), "seen_2026w45");
  // the first days of January can belong to the last week of the year before
  assert.equal(weekTopic(new Date("2027-01-01T10:00:00Z")), "seen_2026w53");
  assert.equal(weekTopic(new Date("2026-01-05T00:00:00Z")), "seen_2026w02");
});

test("a plain broadcast is still the one send to the news topic", () => {
  const sends = planBroadcast({ title: "Merhaba", body: "Yeni etkinlik başladı" }, new Date("2026-11-07T10:00:00Z"));
  assert.deepEqual(sends.map((s) => [s.topic, s.condition, s.title]), [["news", undefined, "Merhaba"]]);
});

test("each language with a text gets its own send, and the rest get the Turkish one", () => {
  const sends = planBroadcast(
    { title: "Merhaba", body: "Yeni etkinlik", texts: { en: { title: "Hello", body: "New event" } }, fallback: true },
    new Date("2026-11-07T10:00:00Z")
  );
  const conds = sends.map((s) => s.condition);
  assert.deepEqual(conds, [
    "'news' in topics && 'news_tr' in topics",
    "'news' in topics && 'news_en' in topics",
    "'news' in topics && !('news_tr' in topics) && !('news_en' in topics)",
  ]);
  assert.equal(sends[1].title, "Hello");
  assert.equal(sends[2].title, "Merhaba");
});

test("without the fallback only the languages that have a text are sent to", () => {
  const sends = planBroadcast(
    { title: "Merhaba", body: "Yeni etkinlik", texts: { pt: { title: "Olá", body: "Novo evento" } }, fallback: false },
    new Date("2026-11-07T10:00:00Z")
  );
  assert.deepEqual(sends.map((s) => s.label), ["tr", "pt"]);
});

test("the lapsed audience is limited to devices not opened this week or last, in five topics at most", () => {
  const sends = planBroadcast(
    { title: "Seni özledik", body: "Gel", audience: "lapsed", texts: { en: { title: "We miss you", body: "Come" } } },
    new Date("2026-11-07T10:00:00Z")
  );
  assert.equal(sends.length, 2);
  for (const s of sends) {
    assert.match(s.condition, /'seen_v1' in topics/);
    assert.match(s.condition, /!\('seen_2026w45' in topics\)/);
    assert.match(s.condition, /!\('seen_2026w44' in topics\)/);
    assert.ok((s.condition.match(/ in topics/g) ?? []).length <= 5);
  }
});

test("no condition holds more than five topics, however many languages have a text", () => {
  const texts = Object.fromEntries(["tr", "en", "pt", "es"].map((l) => [l, { title: l, body: l }]));
  for (const s of planBroadcast({ title: "a", body: "b", texts, fallback: true }, new Date("2026-11-07T00:00:00Z"))) {
    assert.ok((s.condition.match(/ in topics/g) ?? []).length <= 5, s.condition);
  }
});

test("a broadcast with no text plans nothing", () => {
  assert.deepEqual(planBroadcast({ title: "", body: "" }, new Date()), []);
});

test("rows older than sixty days are due for deletion, a few nights' worth at a time", () => {
  const days = staleStatDays("2026-12-09");
  assert.equal(days.length, 10);
  assert.equal(days[0], "2026-10-09"); // 61 days before
  assert.equal(days[9], "2026-09-30");
  assert.ok(days.every((d) => d < "2026-10-10"));
});

test("only open codes that give something are listed, by when they were made, and never by name", async () => {
  const { liveCoupons } = await import("../lib/adminTasks.js");
  const now = 1_000_000;
  const docs = [
    { gold: 100, maxUses: 10, usedCount: 3, expiresAt: 0, createdAt: 30 },
    { gold: 100, maxUses: 10, usedCount: 10, expiresAt: 0, createdAt: 40 }, // used up
    { xp: 50, maxUses: 5, usedCount: 0, expiresAt: now - 1, createdAt: 50 }, // ended
    { chestGold: 1, maxUses: 5, usedCount: 0, expiresAt: now + 60_000, createdAt: 20 },
    { maxUses: 5, usedCount: 0, expiresAt: 0, createdAt: 60 }, // gives nothing
    { gold: 5, maxUses: 5, usedCount: 0, expiresAt: 0 }, // no creation time to tell it by
  ];
  const live = liveCoupons(docs, now);
  assert.deepEqual(live, [{ id: 20, e: now + 60_000 }, { id: 30, e: 0 }]);
  assert.ok(live.every((c) => Object.keys(c).join() === "id,e"));
});

test("a code is announced once: only open codes that were not told before count", async () => {
  const { newCouponIds, couponNotice } = await import("../lib/adminTasks.js");
  const now = 1_000;
  const live = [{ id: 1, e: 0 }, { id: 2, e: now + 5 }, { id: 3, e: now - 1 }, { id: 4, e: 0 }];
  assert.deepEqual(newCouponIds(live, new Set([1]), now), [2, 4]);
  assert.deepEqual(newCouponIds(live, new Set([1, 2, 4]), now), []);
  for (const n of [1, 3]) {
    const t = couponNotice(n);
    assert.deepEqual(Object.keys(t), ["tr", "en", "pt", "es"]);
    assert.ok(Object.values(t).every((x) => x.title.length <= 60 && x.body.length <= 200));
  }
});

test("the notice goes to the players with notifications on, in their language, Turkish to the rest", async () => {
  const { planBroadcast, couponNotice } = await import("../lib/adminTasks.js");
  const sends = planBroadcast({ texts: couponNotice(1) }, new Date("2026-11-07T10:00:00Z"));
  assert.deepEqual(sends.map((s) => s.label), ["tr", "en", "pt", "es", "fallback"]);
  assert.ok(sends.every((s) => s.condition.includes("'news' in topics")));
});

test("a code is due for deletion a week after it ended, or after it was made and used up", async () => {
  const { couponDue, COUPON_KEEP_MILLIS: week } = await import("../lib/adminTasks.js");
  const now = 100 * week;
  assert.equal(couponDue({ expiresAt: now - week - 1, maxUses: 5, usedCount: 0, createdAt: 1 }, now), true);
  assert.equal(couponDue({ expiresAt: now - week + 1, maxUses: 5, usedCount: 0, createdAt: 1 }, now), false);
  assert.equal(couponDue({ expiresAt: 0, maxUses: 5, usedCount: 5, createdAt: now - week - 1 }, now), true);
  assert.equal(couponDue({ expiresAt: 0, maxUses: 5, usedCount: 5, createdAt: now - 1000 }, now), false);
  // a code with no end and uses left is never deleted
  assert.equal(couponDue({ expiresAt: 0, maxUses: 5, usedCount: 4, createdAt: 1 }, now), false);
});

test("the hourly fallback leaves a command to the worker until it has been due for the grace", () => {
  const now = Date.parse("2026-12-17T12:00:00Z");
  // made a minute ago: the worker's (it runs every five minutes)
  assert.equal(fallbackMayRun(now - 60_000, 0, now), false);
  // made long ago and still waiting: the worker is down, so this job runs it
  assert.equal(fallbackMayRun(now - FALLBACK_GRACE_MS, 0, now), true);
  // held for a send time: counted from that time, not from when it was made
  assert.equal(fallbackMayRun(now - 86_400_000, now - 60_000, now), false);
  assert.equal(fallbackMayRun(now - 86_400_000, now + 60_000, now), false);
  assert.equal(fallbackMayRun(now - 86_400_000, now - FALLBACK_GRACE_MS, now), true);
  // no creation time known: only the send time decides
  assert.equal(fallbackMayRun(0, 0, now), true);
});
