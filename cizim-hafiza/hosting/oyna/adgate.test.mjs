// Run: node --test hosting/oyna/adgate.test.mjs — the web's ad rules (adgate.js), the same door as AdGateTest.kt.
import test from "node:test";
import assert from "node:assert/strict";
import * as G from "./adgate.js";

const cfg = G.readConfig(null), now = 10_000_000_000;
const veteran = { games: 6, level: 10, lastFullscreenAt: 0, lastRewardedAt: 0, recent: [] };

test("a missing or broken config/ads keeps the defaults", () => {
  assert.deepEqual(G.readConfig(null), { off: [], every: 3, minGapMs: 90_000, perHour: 6 });
  assert.deepEqual(G.readConfig({ off: "web", webInterstitialEvery: 1, interstitialMinGapSec: -5, interstitialPerHour: "9" }), { off: [], every: 3, minGapMs: 90_000, perHour: 6 });
  assert.deepEqual(G.readConfig({ off: ["web_home_gold", 7], webInterstitialEvery: 4, interstitialMinGapSec: 120, interstitialPerHour: 3 }), { off: ["web_home_gold"], every: 4, minGapMs: 120_000, perHour: 3 });
});

test("the switches: all web ads, one kind, one placement; the app's own names do not touch the web", () => {
  assert.equal(G.placementOn(cfg, "home_gold"), true);
  assert.equal(G.placementOn(G.readConfig({ off: ["web"] }), "home_gold"), false);
  assert.equal(G.placementOn(G.readConfig({ off: ["web"] }), "interstitial_result"), false);
  assert.equal(G.placementOn(G.readConfig({ off: ["web_rewarded"] }), "chest_speedup"), false);
  assert.equal(G.placementOn(G.readConfig({ off: ["web_rewarded"] }), "interstitial_result"), true);
  assert.equal(G.placementOn(G.readConfig({ off: ["web_interstitial"] }), "interstitial_result"), false);
  assert.equal(G.placementOn(G.readConfig({ off: ["web_interstitial"] }), "home_gold"), true);
  assert.equal(G.placementOn(G.readConfig({ off: ["web_home_gold"] }), "home_gold"), false);
  assert.equal(G.placementOn(G.readConfig({ off: ["web_home_gold"] }), "home_free_chest"), true);
  assert.equal(G.placementOn(G.readConfig({ off: ["home_gold", "interstitial_result_solo"] }), "home_gold"), true);
});

test("an end-of-game ad only every third finished game", () => {
  for (const games of [1, 2, 4, 5, 7]) assert.equal(G.interstitialDue({ ...veteran, games }, cfg, now), false, `game ${games}`);
  for (const games of [6, 9, 12]) assert.equal(G.interstitialDue({ ...veteran, games }, cfg, now), true, `game ${games}`);
  assert.equal(G.interstitialDue({ ...veteran, games: 4 }, G.readConfig({ webInterstitialEvery: 2 }), now), true);
});

test("a new player's first games are ad-free unless their level says they are not new", () => {
  assert.equal(G.interstitialDue({ ...veteran, games: 3, level: 1 }, cfg, now), false);
  assert.equal(G.interstitialDue({ ...veteran, games: 3, level: 5 }, cfg, now), true);
});

test("never two full-screen ads close together, a quiet spell after a rewarded one, and an hourly cap", () => {
  assert.equal(G.interstitialDue({ ...veteran, lastFullscreenAt: now - 60_000 }, cfg, now), false);
  assert.equal(G.interstitialDue({ ...veteran, lastFullscreenAt: now - 91_000 }, cfg, now), true);
  assert.equal(G.interstitialDue({ ...veteran, lastRewardedAt: now - 120_000 }, cfg, now), false);
  assert.equal(G.interstitialDue({ ...veteran, lastRewardedAt: now - 181_000 }, cfg, now), true);
  const six = Array.from({ length: 6 }, (_, i) => now - (i + 2) * 300_000);
  assert.equal(G.interstitialDue({ ...veteran, recent: six }, cfg, now), false);
  assert.equal(G.interstitialDue({ ...veteran, recent: six.slice(1) }, cfg, now), true);
});

test("a clock set back cannot block ads for good", () => {
  assert.equal(G.interstitialDue({ ...veteran, lastFullscreenAt: now + 86_400_000, lastRewardedAt: now + 1 }, cfg, now), true);
  assert.deepEqual(G.keepRecent([now - 4_000_000, now - 10, now + 5, now - 20], now), [now - 20, now - 10]);
});

test("a reward is paid only for an ad watched to the end", () => {
  assert.equal(G.rewardOutcome("viewed"), "earned");
  assert.equal(G.rewardOutcome("dismissed"), "skipped");
  for (const s of ["notReady", "timeout", "error", "noAdPreloaded", "frequencyCapped", "ignored", "other", undefined]) assert.equal(G.rewardOutcome(s), "unavailable");
});
