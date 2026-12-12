// Ads in the browser: Google AdSense H5 Games Ads (the Ad Placement API, adBreak/adConfig), the web's counterpart of AdManager.kt.
//   - Rewarded ads only when the player taps a "watch an ad" button (the same rewards as in the app).
//   - An end-of-game ad only on the way out of a result screen, every Nth finished game, through AdGate.kt's door (adgate.js).
//   - Never while drawing or guessing, never for a player who may be under 13 (agegate.js): for them no ad code is loaded at all.
//   - Switched from config/ads (adgate.js lists the names), like the app's placements.
//   - In the EU/EEA, the UK and Switzerland, the consent message set up in AdSense (Privacy & messaging) is shown by Google's tag.
// Until AD_CLIENT is filled in (once AdSense approves karalak.com) nothing here loads anything, and every "watch an ad" spot keeps
// sending the player to the app as before.
import { childMode, needsPrompt as legalNeeded } from "./agegate.js";
import { readConfig, placementOn, interstitialDue, keepRecent, rewardOutcome } from "./adgate.js";
import { setAdPlaying } from "./audio.js";
import { S } from "./i18n.js";

/** The AdSense publisher id ("ca-pub-…"). Empty = no web ads. */
export const AD_CLIENT = "";
/** Test ads (data-adbreak-test="on"): only for trying the placements out before going live, never with real traffic. */
const AD_TEST = false;

const CFG_KEY = "karalak_ads_cfg", STATE_KEY = "karalak_ads";
const readJson = (k, d) => { try { return JSON.parse(localStorage.getItem(k)) || d; } catch { return d; } };
const writeJson = (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch {} };

let cfg = readConfig(readJson(CFG_KEY, null)), loading = false, ready = false, failed = false, busy = false;
const state = () => Object.assign({ games: 0, lastFullscreenAt: 0, lastRewardedAt: 0, recent: [] }, readJson(STATE_KEY, {}));

/** Whether this browser may get ads at all right now. */
const allowed = () => !!AD_CLIENT && !failed && !legalNeeded() && !childMode() && !cfg.off.includes("web");

/** Loads Google's tag once, when ads are allowed. Safe to call any number of times. */
function ensureLoaded() {
  if (loading || !allowed()) return;
  loading = true;
  window.adsbygoogle = window.adsbygoogle || [];
  window.adBreak = window.adConfig = function (o) { window.adsbygoogle.push(o); };
  const s = document.createElement("script");
  s.async = true; s.crossOrigin = "anonymous";
  s.src = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=" + encodeURIComponent(AD_CLIENT);
  s.dataset.adClient = AD_CLIENT;
  if (AD_TEST) s.dataset.adbreakTest = "on";
  s.onerror = () => { failed = true; }; // blocked or offline: the game simply goes on without ads
  document.head.append(s);
  window.adConfig({ preloadAdBreaks: "on", sound: "on", onReady: () => { ready = true; } });
}

/**
 * Reads config/ads (through [fetchCfg], e.g. firebase.js adsConfig) and keeps it for the next visit, so a switch applies from
 * the next start even before the document arrives. Then loads the tag if ads are allowed.
 */
export async function initAds(fetchCfg) {
  if (!AD_CLIENT) return;
  try { const d = await fetchCfg(); if (d !== undefined) { cfg = readConfig(d); writeJson(CFG_KEY, d || {}); } } catch {}
  ensureLoaded();
}

/** Whether a rewarded button for [placement] should offer a real ad (otherwise the spot keeps its "get the app" behaviour). */
export function rewardedOn(placement) {
  ensureLoaded();
  return allowed() && placementOn(cfg, placement);
}

/** One adBreak, with the music paused while the ad plays and a way out if Google's tag never answers. */
function brk(opts, done) {
  if (busy) { done({ breakStatus: "other" }); return; }
  busy = true;
  let shown = false, over = false;
  const finish = (info) => { if (over) return; over = true; busy = false; setAdPlaying(false); done(info || {}); };
  // no answer at all (the tag stalled): carry on rather than leave the player waiting; a late ad then has nowhere to go
  const guard = setTimeout(() => { if (!shown) finish({ breakStatus: "timeout" }); }, 6000);
  window.adBreak({
    ...opts,
    beforeAd: () => { shown = true; clearTimeout(guard); setAdPlaying(true); const s = state(); s.lastFullscreenAt = Date.now(); writeJson(STATE_KEY, s); },
    afterAd: () => setAdPlaying(false),
    adBreakDone: (info) => { clearTimeout(guard); finish(info); },
  });
}

/**
 * The player asked for an ad: [onEarned] only if it was watched to the end; [onUnavailable] when there was none to show
 * (by default a short "no ad right now" note). Closing it early pays nothing and says nothing, as in the app.
 */
export function showRewarded(placement, { onEarned, onUnavailable } = {}) {
  const none = () => (onUnavailable ? onUnavailable() : notice(S("ad_unavailable"), true));
  if (!rewardedOn(placement) || !ready) { none(); return; }
  let viewed = false;
  brk({
    type: "reward", name: "web_" + placement,
    beforeReward: (showAdFn) => showAdFn(), // the player has already chosen to watch: the button was the question
    adViewed: () => { viewed = true; },
    adDismissed: () => {},
  }, (info) => {
    const out = viewed ? "earned" : rewardOutcome(info.breakStatus);
    if (out === "earned") { const s = state(); s.lastRewardedAt = Date.now(); writeJson(STATE_KEY, s); onEarned && onEarned(); }
    else if (out === "unavailable") none();
  });
}

/**
 * A game just ended (its result screen is up): counts it, and returns what to call on the way out of the result screen —
 * leave(then) shows the end-of-game ad first when one is due, and in any case runs [then] once it is over.
 */
export function gameFinished(level) {
  const s = state(); s.games = (s.games || 0) + 1; writeJson(STATE_KEY, s);
  const due = allowed() && placementOn(cfg, "interstitial_result") && interstitialDue({ ...s, level }, cfg, Date.now());
  let used = false;
  return (then) => {
    if (!due || used || !ready) { then(); return; }
    used = true;
    brk({ type: "next", name: "web_interstitial_result" }, (info) => {
      if (info.breakStatus === "viewed" || info.breakStatus === "dismissed") { const t = state(); t.recent = keepRecent([...(t.recent || []), Date.now()], Date.now()); writeJson(STATE_KEY, t); }
      then();
    });
  };
}

/** A short note at the bottom of the screen (the store's toast, for any screen). */
export function notice(text, err) {
  let t = document.getElementById("ad-toast");
  if (!t) { t = document.createElement("div"); t.id = "ad-toast"; document.body.append(t); }
  t.textContent = text; t.className = err ? "err" : ""; clearTimeout(notice.timer);
  notice.timer = setTimeout(() => t.classList.add("hidden"), 2600);
}
