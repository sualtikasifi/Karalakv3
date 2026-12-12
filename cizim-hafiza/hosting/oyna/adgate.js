// The rules of the web game's ads, pure (no DOM, no clock, no storage) so they can be tested: adgate.test.mjs.
// The interstitial door is AdGate.kt's, ported one-to-one; the settings come from the same config/ads document as the app's
// (AdRemoteConfig.kt), with "web" names the app never uses, so the browser and the phone are switched separately.
//
// config/ads, every field optional:
//   off: ["web"]                    every web ad off (the page then loads no ad code at all)
//        ["web_interstitial"]       only the end-of-game ads off
//        ["web_rewarded"]           only the ads a player asks for off ("watch an ad" falls back to "get the app")
//        ["web_home_gold", ...]     one placement off (the names below, as the app's with "web_" in front)
//   webInterstitialEvery: 3         an end-of-game ad after every Nth finished game (2..20)
//   interstitialMinGapSec, interstitialPerHour: shared with the app, as in AdGate.kt

export const PLACEMENTS = ["home_gold", "home_free_chest", "chest_speedup", "store_daily_joker", "streak_rescue", "login_streak_rescue", "interstitial_result"];

export const DEFAULTS = {
  every: 3,
  minGapMs: 90_000,
  afterRewardedMs: 3 * 60_000,
  perHour: 6,
  newPlayerResults: 3,
  establishedLevel: 5,
};

/** Reads a config/ads document into the web's settings; anything missing, wrong-typed or out of range keeps its default. */
export function readConfig(d) {
  const num = (v, lo, hi) => (typeof v === "number" && Number.isFinite(v) && v >= lo && v <= hi ? Math.trunc(v) : null);
  const off = Array.isArray(d && d.off) ? d.off.filter((x) => typeof x === "string") : [];
  const every = num(d && d.webInterstitialEvery, 2, 20), gap = num(d && d.interstitialMinGapSec, 1, 86400), hour = num(d && d.interstitialPerHour, 1, 60);
  return {
    off,
    every: every ?? DEFAULTS.every,
    minGapMs: gap != null ? gap * 1000 : DEFAULTS.minGapMs,
    perHour: hour ?? DEFAULTS.perHour,
  };
}

/** Whether a placement may show: not switched off by itself, by its kind, or with all web ads. */
export function placementOn(cfg, placement) {
  const off = (cfg && cfg.off) || [];
  if (off.includes("web") || off.includes("web_" + placement)) return false;
  return !off.includes(placement.startsWith("interstitial") ? "web_interstitial" : "web_rewarded");
}

/** Milliseconds since [then]; a time in the future (a clock set back) counts as long ago, so it cannot block ads for good. */
const since = (then, now) => (!then || then <= 0 || then > now ? Infinity : now - then);

/**
 * AdGate.allows plus the every-Nth-game count (AdManager.maybeShowInterstitial): [s] is what this browser remembers
 * { games (finished, this one included), level, lastFullscreenAt, lastRewardedAt, recent: [times of the last hour's interstitials] }.
 */
export function interstitialDue(s, cfg, now) {
  const every = cfg.every || DEFAULTS.every;
  if (s.games < every || s.games % every !== 0) return false;
  if (s.games <= DEFAULTS.newPlayerResults && (s.level || 1) < DEFAULTS.establishedLevel) return false;
  if (since(s.lastFullscreenAt, now) < (cfg.minGapMs || DEFAULTS.minGapMs)) return false;
  if (since(s.lastRewardedAt, now) < DEFAULTS.afterRewardedMs) return false;
  if ((s.recent || []).filter((t) => since(t, now) < 3600e3).length >= (cfg.perHour || DEFAULTS.perHour)) return false;
  return true;
}

/** The interstitial times worth keeping: the last hour's, newest last, at most 20. */
export const keepRecent = (times, now) => (times || []).filter((t) => since(t, now) < 3600e3).sort((a, b) => a - b).slice(-20);

/**
 * What an adBreak's placementInfo.breakStatus means for a reward: "earned" (watched to the end), "skipped" (closed early, so
 * nothing is paid and nothing more is said, as in the app) or "unavailable" (no ad: the player is told, or sent to the app).
 */
export function rewardOutcome(status) {
  if (status === "viewed") return "earned";
  if (status === "dismissed") return "skipped";
  return "unavailable";
}
