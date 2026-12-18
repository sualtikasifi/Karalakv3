// Firebase layer. Loaded lazily so the game still works offline / before config is filled in.
import { firebaseConfig, firebaseReady, appCheckSiteKey } from "./config.js";
import { parseGhostId, ghostOutcome } from "./ghost.js";
import { nameAllowed } from "./namefilter.js";
import { normalize as foldWord } from "./matcher.js";

const V = "10.14.1";
const CDN = `https://www.gstatic.com/firebasejs/${V}`;
const RUN_WORD_COUNT = 10, SHARD_COUNT = 1000, BAND_SIZE = 10, MIN_CORRECT = 2, MAX_BAND = 9, CANDIDATES = 5;
let api = null;

let initP = null, perf = null, bootMs = 0;
/** How long the game took from navigation start to the first usable home screen, as a Performance trace (sent once the SDK is up). */
export function reportBoot(ms) {
  bootMs = ms; if (!perf || !ms) return;
  try { const t = perf.p.trace(perf.inst, "home_ready"); t.record(Date.now() - ms, ms); bootMs = 0; } catch {}
}
// One shared start-up: concurrent callers (the room listener, the cloud save, the friends screen…) must not each sign in anonymously.
function init() {
  if (api) return Promise.resolve(api);
  if (!initP) initP = (async () => {
    if (!firebaseReady()) throw new Error('no-config');
    const [app, auth, fs] = await Promise.all([
      import(`${CDN}/firebase-app.js`), import(`${CDN}/firebase-auth.js`), import(`${CDN}/firebase-firestore.js`),
    ]);
    const a = app.initializeApp(firebaseConfig);
    // App Check (reCAPTCHA Enterprise): proves requests come from this site, so Firestore can refuse scripted clients once
    // enforcement is switched on in the console. Only with a site key in config.js; without one the game runs as before.
    if (appCheckSiteKey) {
      try {
        const ac = await import(`${CDN}/firebase-app-check.js`);
        ac.initializeAppCheck(a, { provider: new ac.ReCaptchaEnterpriseProvider(appCheckSiteKey), isTokenAutoRefreshEnabled: true });
      } catch {}
    }
    const au = auth.getAuth(a);
    await au.authStateReady?.();
    if (!au.currentUser) await auth.signInAnonymously(au);
    api = { fs, db: fs.getFirestore(a), auth: au };
    // Firebase Performance: page-load and network timings of real visitors (no personal data); a failure here never matters.
    import(`${CDN}/firebase-performance.js`).then((p) => { perf = { p, inst: p.getPerformance(a) }; if (bootMs) reportBoot(bootMs); }).catch(() => {});
    return api;
  })().catch((e) => { initP = null; throw e; });
  return initP;
}

export const levelBandFor = (level) => Math.floor((Math.max(1, level) - 1) / BAND_SIZE);

// Mirrors GhostRunRepositoryImpl.findOpponent (without the bot fallback): own band first, then outwards.
export async function findOpponent(language, level = 1) {
  const { fs, db, auth } = await init();
  const own = levelBandFor(level), uid = auth.currentUser.uid;
  const bands = Array.from({ length: MAX_BAND + 1 }, (_, i) => i).sort((a, b) => Math.abs(a - own) - Math.abs(b - own) || a - b);
  const run = async (band, pivot, above) => {
    const q = fs.query(fs.collection(db, "ghostRuns"),
      fs.where("shard", above ? ">=" : "<", pivot), fs.where("language", "==", language),
      fs.where("mode", "==", "NORMAL"), fs.where("wordCount", "==", RUN_WORD_COUNT),
      fs.where("levelBand", "==", band), fs.orderBy("shard", above ? "asc" : "desc"), fs.limit(CANDIDATES));
    const snap = await fs.getDocs(q);
    return snap.docs.map((d) => ({ id: d.id, ...d.data() })).find((r) => r.uid !== uid && !("itemsJson" in r));
  };
  for (const band of bands) {
    const pivot = Math.floor(Math.random() * SHARD_COUNT);
    const found = (await run(band, pivot, true)) || (await run(band, pivot, false));
    if (found) return found;
  }
  return null;
}

let trainedCache = null;
/** The ids of every hand-trained word (botTrainingIndex/trained), read once per visit — the pool Hızlı Eşleş opponents are built from. */
export async function trainedWordIds() {
  if (trainedCache) return trainedCache;
  const { fs, db } = await init();
  const snap = await fs.getDoc(fs.doc(db, "botTrainingIndex", "trained"));
  const ids = snap.exists() && Array.isArray(snap.data().wordIds) ? snap.data().wordIds.map(Number).filter(Number.isFinite) : [];
  return ids.length >= RUN_WORD_COUNT ? (trainedCache = ids) : [];
}
/** The opponent's side of a synthesized round: her trained drawing for each word, marked by the same seeded roll as her score. */
async function loadBotItems(runId, texts, points, speedBonus) {
  const p = parseGhostId(runId); if (!p) return [];
  const { fs, db } = await init(), correctness = ghostOutcome(p.seed, p.wordIds, points, speedBonus).correctness;
  const items = await Promise.all(p.wordIds.map(async (id, i) => {
    try {
      const d = await fs.getDoc(fs.doc(db, "botTrainedWords", String(id)));
      if (!d.exists()) return null;
      return { word: (texts && texts.get(id)) || d.data().word || "", isCorrect: !!correctness[i], strokes: JSON.parse(d.data().strokesJson || "[]") };
    } catch { return null; }
  }));
  return items.filter(Boolean);
}
export async function loadItems(runId, texts, points = 5, speedBonus = 2) {
  if (parseGhostId(runId)) return loadBotItems(runId, texts, points, speedBonus);
  const { fs, db } = await init();
  const snap = await fs.getDoc(fs.doc(db, "ghostRunItems", runId));
  return snap.exists() ? JSON.parse(snap.data().itemsJson) : [];
}

// Files a finished round in the review queue, same document shape as Android's write().
export async function recordRound({ language, nickname, wordIds, perWord, items, level = 1, frameId = "SCRIBBLER" }) {
  const correctCount = perWord.filter((p) => p.isCorrect).length;
  if (wordIds.length < RUN_WORD_COUNT || correctCount < MIN_CORRECT) return false;
  const { fs, db, auth } = await init();
  const uid = auth.currentUser.uid;
  const ref = fs.doc(fs.collection(db, "pendingRuns"));
  const correctTimes = perWord.filter((p) => p.isCorrect).map((p) => p.responseTimeMs);
  const batch = fs.writeBatch(db);
  batch.set(ref, {
    uid, nickname, level, frameId, levelBand: levelBandFor(level), shard: Math.floor(Math.random() * SHARD_COUNT),
    language, mode: "NORMAL", wordCount: wordIds.length, wordIds,
    totalScore: perWord.reduce((s, p) => s + p.pointsAwarded, 0), correctCount,
    fastestCorrectMs: correctTimes.length ? Math.min(...correctTimes) : null,
    perWord, xpEarned: 0, createdAt: Date.now(),
  });
  batch.set(fs.doc(db, "pendingRunItems", ref.id), { uid, itemsJson: JSON.stringify(items) });
  await batch.commit();
  return true;
}

// Same transaction as Android's CouponRepositoryImpl.redeem.
// The codes used in this browser, by their creation time (the id config/coupons lists them by, see CouponLive.kt).
const USED_COUPONS = "karalak_coupons_used";
function usedCoupons() { try { return new Set(JSON.parse(localStorage.getItem(USED_COUPONS) || "[]")); } catch { return new Set(); } }
function rememberUsedCoupon(id) {
  if (!(id > 0)) return;
  try { localStorage.setItem(USED_COUPONS, JSON.stringify([...usedCoupons(), id].sort((a, b) => b - a).slice(0, 300))); } catch {}
}
/** How many open codes this player has not used yet (config/coupons, written by the panel and the hourly job); null if unread. */
export async function liveCouponCount() {
  try {
    const { fs, db } = await init(), s = await fs.getDoc(fs.doc(db, "config", "coupons"));
    const live = (s.exists() && Array.isArray(s.data().live)) ? s.data().live : [], used = usedCoupons(), now = Date.now();
    return live.filter((x) => x && (!(x.e > 0) || x.e > now) && !used.has(x.id)).length;
  } catch { return null; }
}

export async function redeemCoupon(rawCode) {
  const code = rawCode.trim().toUpperCase().replace(/ /g, "");
  if (code.length < 4 || code.length > 24 || !/^[A-Z0-9-]+$/.test(code)) return { status: "notfound" };
  const { fs, db, auth } = await init();
  const uid = auth.currentUser.uid;
  const cref = fs.doc(db, "coupons", code), rref = fs.doc(db, "coupons", code, "redemptions", uid);
  try {
    return await fs.runTransaction(db, async (tx) => {
      const snap = await tx.get(cref);
      if (!snap.exists()) return { status: "notfound" };
      const c = snap.data(), now = Date.now();
      if ((c.expiresAt || 0) > 0 && now >= c.expiresAt) return { status: "expired" };
      if ((c.usedCount || 0) >= (c.maxUses || 1)) return { status: "exhausted" };
      if ((await tx.get(rref)).exists()) { rememberUsedCoupon(c.createdAt); return { status: "used" }; }
      tx.set(rref, { redeemedAt: now });
      tx.update(cref, { usedCount: (c.usedCount || 0) + 1 });
      rememberUsedCoupon(c.createdAt);
      return { status: "ok", gold: Math.min(c.gold || 0, 10000000), xp: Math.min(c.xp || 0, 100000), chests: [["SILVER", c.chestSilver], ["GOLD", c.chestGold], ["RARE", c.chestRare]].flatMap(([t, n]) => Array(Math.max(0, Math.min(20, n | 0))).fill(t)) };
    });
  } catch (e) { return { status: "network" }; }
}

// config/xpEvent: a 2x-XP event started from the developer panel (XpEventRepositoryImpl). Cached for five minutes.
let xpEv = { at: 0, mult: 1, endsAt: 0, label: "" };
/** The running event (multiplier, end time, name) or multiplier 1 when none is on. Cached for five minutes. */
export async function xpEventInfo() {
  if (Date.now() - xpEv.at < 300000 && (xpEv.mult === 1 || Date.now() < xpEv.endsAt)) return xpEv;
  let ev = { mult: 1, endsAt: 0, label: "" };
  try {
    const { fs, db } = await init(), s = await fs.getDoc(fs.doc(db, "config", "xpEvent")), d = s.exists() ? s.data() : null;
    if (d && d.active === true && Date.now() < (d.endsAtMillis || 0)) ev = { mult: Math.max(1, Math.min(10, Number(d.multiplier) || 1)), endsAt: d.endsAtMillis, label: typeof d.label === "string" ? d.label : "" };
  } catch {}
  xpEv = { at: Date.now(), ...ev }; return xpEv;
}
export const xpEventMultiplier = async () => (await xpEventInfo()).mult;
// config/economy: the amounts gold pays, tunable without an update (EconomyConfigRepository).
// config/runes: when each rune ring opens and what the later rings cost (RuneConfigRepository).
export async function runeConfig() {
  try { const { fs, db } = await init(), s = await fs.getDoc(fs.doc(db, "config", "runes")); return s.exists() ? s.data() : null; } catch { return null; }
}
// config/maintenance (the app's MaintenanceGate): followed live, so switching it on or off reaches open games within seconds.
export async function watchMaintenance(cb) {
  try { const { fs, db } = await init(); return fs.onSnapshot(fs.doc(db, "config", "maintenance"), (s) => cb(s.exists() ? s.data() : null), () => {}); } catch { return null; }
}
export async function economyConfig() {
  try { const { fs, db } = await init(), s = await fs.getDoc(fs.doc(db, "config", "economy")); return s.exists() ? s.data() : null; } catch { return null; }
}
export async function getGlobalLeague() {
  const { fs, db } = await init();
  const snap = await fs.getDoc(fs.doc(db, "leaderboards", "global"));
  return snap.exists() ? snap.data() : null;
}

// FriendRepositoryImpl.observeLeagueTable: me + friends, each profile's totals; periodXp counts only for the current period.
export async function friendsLeague(pid) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid;
  const ids = (await fs.getDocs(fs.collection(db, "users", uid, "friends"))).docs.map((d) => d.id);
  // every profile at once (the same reads): one after another, a long friend list kept the table empty for seconds
  const rows = await Promise.all([uid, ...ids].map(async (id) => {
    try {
      const s = await fs.getDoc(fs.doc(db, "users", id)); if (!s.exists()) return null; const d = s.data();
      return { uid: id, me: id === uid, nickname: d.nickname || "?", periodXp: d.periodId === pid ? d.periodXp || 0 : 0, totalXp: d.totalXp || 0, level: d.level || 1, frameId: d.frameId };
    } catch { return null; }
  }));
  return rows.filter(Boolean).sort((a, b) => b.totalXp - a.totalXp);
}

// Same fields as FriendRepositoryImpl.publishLeagueScore. A guest's web account is its own uid, so it never
// collides with an Android profile.
// True while the server takes only part of this account's score (its league limits, see leagueScorePlan). Being offline
// is not this. The league page tells the player instead of leaving them out of the table without a word.
let scoreRefused = false;
export const isScoreRefused = () => scoreRefused;

// The app's LeagueScoreCap, line for line: what firestore.rules' plausibleMonthScore accepts right now — a 30000 burst
// plus 3000 XP an hour, measured both from the start of the month (Istanbul) and from this profile's first score of the
// month (periodStartAt, stamped by the server). Never below what the server already holds for the month.
const BURST_XP = 30000, MILLIS_PER_XP = 1200, CEILING_XP = 300000, SAFETY_MARGIN_XP = 1000;
export const monthStartMillis = (periodId) => Date.UTC(Math.floor(periodId / 12), periodId % 12, 1) - 3 * 3600 * 1000;
export function leagueScorePlan(targetXp, periodId, storedPeriodId, storedStartMillis, storedXp, nowMillis) {
  const fresh = storedStartMillis == null || storedPeriodId !== periodId;
  const start = fresh ? nowMillis : storedStartMillis;
  const byMonth = BURST_XP + Math.floor((nowMillis - monthStartMillis(periodId)) / MILLIS_PER_XP);
  const byAccount = BURST_XP + Math.floor((nowMillis - start) / MILLIS_PER_XP);
  const cap = Math.max(0, Math.min(CEILING_XP, byMonth, byAccount) - SAFETY_MARGIN_XP);
  const allowed = Math.max(cap, fresh ? 0 : storedXp || 0);
  return { publishXp: Math.max(0, Math.min(targetXp, allowed)), freshStart: fresh };
}

// Same fields as FriendRepositoryImpl.publishLeagueScore. A guest's web account is its own uid, so it never
// collides with an Android profile.
export async function publishScore({ nickname, periodXp, periodId, level, frameId, totalXp }) {
  const { fs, db, auth } = await init(), ref = fs.doc(db, "users", auth.currentUser.uid);
  const profile = { nickname, totalXp, level, frameId, avatarUrl: "" };
  let stored = null;
  try { stored = await fs.getDocFromServer(ref); } catch { try { stored = await fs.getDoc(ref); } catch {} }
  const d = stored && stored.exists() ? stored.data() : {};
  const startMs = d.periodStartAt && d.periodStartAt.toMillis ? d.periodStartAt.toMillis() : null;
  const plan = leagueScorePlan(periodXp, periodId, d.periodId ?? null, startMs, d.periodId === periodId ? d.periodXp || 0 : null, Date.now());
  const score = { periodXp: plan.publishXp, periodXpAt: fs.serverTimestamp(), periodId };
  if (plan.freshStart) score.periodStartAt = fs.serverTimestamp();
  try {
    await fs.setDoc(ref, { ...profile, ...score }, { merge: true });
  } catch (e) {
    // Keep the profile (name, level, frame) current even though the score itself is refused.
    if (e && e.code === "permission-denied") { scoreRefused = true; try { await fs.setDoc(ref, profile, { merge: true }); } catch {} }
    throw e;
  }
  scoreRefused = plan.publishXp < periodXp;
}

// ---- Browser accounts: user name + password ----
// Play Store players sign in with Google; the browser has no Google button, so a web account is an email/password account whose
// "email" is made from the user name (name@users.karalak.com — never shown, never mailed). A guest's anonymous uid is LINKED to it,
// so the progress and league entry made before signing up stay with the account. Needs the Email/Password provider enabled in
// Firebase Authentication.
//
// The domain has to be one this project owns and that accepts no mail: Firebase will send a password-reset message to any
// account's address on request, so whoever receives mail for the domain can take over every browser account. Accounts made
// before the move carry the old @users.karalak.app address; signing in still finds them, and `node lib/cli.js
// migrate-web-emails` (functions/) moves them over.
const MAIL = "@users.karalak.com";
const OLD_MAIL = "@users.karalak.app";
export const validUserName = (s) => /^[a-z0-9_.]{3,16}$/.test(s);
const userNameOf = (email) => (email.endsWith(MAIL) ? email.slice(0, -MAIL.length) : email.endsWith(OLD_MAIL) ? email.slice(0, -OLD_MAIL.length) : "");
export async function authState() {
  const { auth } = await init(), u = auth.currentUser;
  return u ? { uid: u.uid, anon: u.isAnonymous, email: u.email || "", userName: userNameOf(u.email || "") } : null;
}
export async function signUpUserName(name, password) {
  const { auth } = await init(), m = await import(`${CDN}/firebase-auth.js`), cred = m.EmailAuthProvider.credential(name + MAIL, password), cur = auth.currentUser;
  if (cur && cur.isAnonymous) await m.linkWithCredential(cur, cred); else await m.createUserWithEmailAndPassword(auth, name + MAIL, password);
  return authState();
}
export async function signInUserName(name, password) {
  const { auth } = await init(), m = await import(`${CDN}/firebase-auth.js`);
  try {
    await m.signInWithEmailAndPassword(auth, name + MAIL, password);
  } catch (e) {
    // An account from before the domain move that has not been migrated yet.
    if (!["auth/invalid-credential", "auth/user-not-found", "auth/invalid-login-credentials", "auth/wrong-password"].includes(e && e.code)) throw e;
    await m.signInWithEmailAndPassword(auth, name + OLD_MAIL, password);
  }
  return authState();
}
export async function signOutAccount() {
  const { auth } = await init(), m = await import(`${CDN}/firebase-auth.js`);
  await m.signOut(auth); await m.signInAnonymously(auth);
  return authState();
}

// ================= Friends (same documents and rules as FriendRepositoryImpl) =================
// ---------- penalties (PenaltyRepositoryImpl): penalties/{id} {uid, appliedAt 0 until applied, xpRevoked, goldRevoked, strike, lockedUntil, createdAt, breaksDailyStreak, reasonCode?, evidence?, badName?} ----------
/** Penalties of this account that nobody has acknowledged yet (appliedAt == 0), newest first. Empty when the read fails. */
export async function outstandingPenalties() {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid;
  const snap = await fs.getDocs(fs.query(fs.collection(db, "penalties"), fs.where("uid", "==", uid), fs.where("appliedAt", "==", 0)));
  // A compensation (a win reward owed after a rival cheated) is paid by the Android app; it is not a penalty here.
  return snap.docs.filter((d) => d.data().kind !== "compensation").map((d) => { const x = d.data(); return { id: d.id, doubled: !!x.doubled, xpRevoked: x.xpRevoked | 0, goldRevoked: x.goldRevoked | 0, strike: x.strike == null ? 1 : x.strike | 0, lockedUntil: Number(x.lockedUntil) || 0, createdAt: Number(x.createdAt) || 0, breaksDailyStreak: !!x.breaksDailyStreak,
    // why, as the reviewer picked it in the panel (ViolationFields): a reason code, the drawings (GuessCodec form) and the offending name
    reasonCode: typeof x.reasonCode === "string" ? x.reasonCode : null, evidence: Array.isArray(x.evidence) ? x.evidence.filter((e) => e && typeof e.s === "string").slice(0, 10).map((e) => ({ w: String(e.w || ""), s: e.s })) : [],
    badName: typeof x.badName === "string" && x.badName.trim() ? x.badName : null }; })
    .sort((p, q) => q.createdAt - p.createdAt);
}
/** The one field a player may write on a penalty (firestore.rules); throws when the write is refused. */
export async function markPenaltyApplied(id) { const { fs, db } = await init(); await fs.updateDoc(fs.doc(db, "penalties", id), { appliedAt: Date.now() }); }
/** The live lockout deadline (the largest lockedUntil of this account's penalties, if still ahead), or null. One equality filter: no composite index. */
export async function lockedUntilMillis() {
  try {
    const { fs, db, auth } = await init();
    const snap = await fs.getDocs(fs.query(fs.collection(db, "penalties"), fs.where("uid", "==", auth.currentUser.uid)));
    const top = Math.max(0, ...snap.docs.map((d) => Number(d.data().lockedUntil) || 0));
    return top > Date.now() ? top : null;
  } catch { return null; }
}
export async function myUid() { return (await init()).auth.currentUser.uid; }
/** "Videolarda öne çık": the player's yes or no on their public profile, where the app's video studio looks (same field as the app). */
export async function publishFeatureConsent(consent) {
  const { fs, db, auth } = await init();
  await fs.setDoc(fs.doc(db, "users", auth.currentUser.uid), { featureConsent: !!consent }, { merge: true });
}
export async function ensureFriendCode(nickname) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid;
  const me = await fs.getDoc(fs.doc(db, "users", uid));
  if (me.exists() && me.data().friendCode) return me.data().friendCode;
  for (let i = 0; i < 5; i++) {
    const code = String(100000 + Math.floor(Math.random() * 900000)), ref = fs.doc(db, "friendCodes", code);
    const ok = await fs.runTransaction(db, async (tx) => {
      if ((await tx.get(ref)).exists()) return false;
      tx.set(ref, { uid }); tx.set(fs.doc(db, "users", uid), { nickname, friendCode: code, createdAt: Date.now() }, { merge: true }); return true;
    });
    if (ok) return code;
  }
  throw new Error("code");
}
// Live lists. Returns an unsubscribe function.
export async function listen(sub, cb) {
  const { fs, db, auth } = await init();
  return fs.onSnapshot(fs.collection(db, "users", auth.currentUser.uid, sub), (s) => cb(s.docs.map((d) => ({ id: d.id, ...d.data() }))), () => cb([]));
}
// A day's quota of new friend requests (same as the app's FriendRequestLimit): the rules cannot count, so the client does.
const REQ_MAX = 20, REQ_WINDOW = 24 * 3600e3;
const reqLog = () => { try { return JSON.parse(localStorage.getItem("friendReqLog") || "[]").filter((t) => Date.now() - t < REQ_WINDOW); } catch { return []; } };
export async function addFriendByCode(code, myNick) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid;
  const c = await fs.getDoc(fs.doc(db, "friendCodes", code));
  if (!c.exists()) return { status: "notfound" };
  const fu = c.data().uid; if (fu === uid) return { status: "self" };
  const fdoc = await fs.getDoc(fs.doc(db, "users", fu)), fn = (fdoc.exists() && fdoc.data().nickname) || "?";
  if ((await fs.getDoc(fs.doc(db, "users", uid, "friends", fu))).exists()) return { status: "already", name: fn };
  if ((await fs.getDoc(fs.doc(db, "users", uid, "friendRequests", fu))).exists()) { await writeFriendship(uid, myNick, fu, fn); return { status: "added", name: fn }; }
  const log = reqLog();
  if (log.length >= REQ_MAX) return { status: "limit" };
  try { await fs.setDoc(fs.doc(db, "users", fu, "friendRequests", uid), { fromNickname: myNick, sentAt: Date.now(), fromUid: uid }); }
  catch (e) { return { status: "blocked" }; }
  try { localStorage.setItem("friendReqLog", JSON.stringify([...log, Date.now()])); } catch {}
  return { status: "sent", name: fn };
}
async function writeFriendship(uid, myNick, fu, fn) {
  const { fs, db } = await init(), b = fs.writeBatch(db), now = Date.now();
  b.set(fs.doc(db, "users", uid, "friends", fu), { nickname: fn, addedAt: now });
  b.set(fs.doc(db, "users", fu, "friends", uid), { nickname: myNick, addedAt: now });
  b.delete(fs.doc(db, "users", uid, "friendRequests", fu));
  await b.commit();
}
export async function acceptRequest(r, myNick) { await writeFriendship(await myUid(), myNick, r.id, r.fromNickname || "?"); }
export async function declineRequest(fromUid) { const { fs, db, auth } = await init(); await fs.deleteDoc(fs.doc(db, "users", auth.currentUser.uid, "friendRequests", fromUid)); }
export async function removeFriend(fu) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid, b = fs.writeBatch(db);
  b.delete(fs.doc(db, "users", uid, "friends", fu)); b.delete(fs.doc(db, "users", fu, "friends", uid)); await b.commit();
}
export async function blockUser(uid2, nick) { const { fs, db, auth } = await init(); await fs.setDoc(fs.doc(db, "users", auth.currentUser.uid, "blockedUsers", uid2), { nickname: nick, blockedAt: Date.now() }); }
export async function unblockUser(uid2) { const { fs, db, auth } = await init(); await fs.deleteDoc(fs.doc(db, "users", auth.currentUser.uid, "blockedUsers", uid2)); }
/**
 * UX-only pre-check before an invite (FriendRepositoryImpl.canInvite): "blocked" when that player blocked this account, the remaining
 * minutes when they declined an invite less than five minutes ago, otherwise null. firestore.rules enforces both again on the write.
 */
export async function inviteBlock(toUid) {
  const { fs, db, auth } = await init(), me = auth.currentUser.uid;
  if ((await fs.getDoc(fs.doc(db, "users", toUid, "blockedUsers", me))).exists()) return { blocked: true };
  const cd = await fs.getDoc(fs.doc(db, "users", toUid, "inviteCooldowns", me));
  const left = cd.exists() && Number(cd.data().declinedAt) ? Number(cd.data().declinedAt) + 5 * 60 * 1000 - Date.now() : 0;
  return left > 0 ? { minutes: Math.floor(left / 60000) + 1 } : null;
}
/** The friends list once (not a listener): who a streak belongs to, by name. */
export async function friendsOnce() {
  const { fs, db, auth } = await init();
  return (await fs.getDocs(fs.collection(db, "users", auth.currentUser.uid, "friends"))).docs.map((d) => ({ id: d.id, ...d.data() }));
}
/** This account's friend streaks (FriendStreakRepositoryImpl.observeStreaks), each with the other player's uid as friendUid. */
export async function listenStreaks(cb) {
  const { fs, db, auth } = await init(), me = auth.currentUser.uid;
  return fs.onSnapshot(fs.query(fs.collection(db, "friendStreaks"), fs.where("uids", "array-contains", me)), (snap) => cb(snap.docs.map((d) => {
    const x = d.data(), friendUid = (x.uids || []).find((u) => u !== me); if (!friendUid) return null;
    return { pairId: d.id, friendUid, count: x.count || 0, best: x.best || 0, run: x.run || 1, lastDay: x.lastDay ?? -1e9, pendingDay: x.pendingDay ?? -1, repairs: x.repairs || 0, repairedBy: x.repairedBy || null };
  }).filter(Boolean)), () => cb([]));
}
export async function sendInvite(toUid, roomCode, myNick) {
  const { fs, db, auth } = await init();
  await fs.addDoc(fs.collection(db, "users", toUid, "invites"), { fromUid: auth.currentUser.uid, fromNickname: myNick, roomCode, sentAt: Date.now() });
}

// ================= Race a Friend: rooms/{code} (same documents as OnlineGameRepositoryImpl) =================
const playerMap = (displayName, level, frameId, pendingNextRound = false, teamId = null) => ({
  displayName, level, frameId, avatarUrl: "", joinedAt: Date.now(), lastSeenAt: Date.now(),
  ready: false, finished: false, left: false, totalScore: 0, correctCount: 0, wrongCount: 0, fastestCorrectMs: null, pendingNextRound, teamId,
});
export async function createRoom(nick, level, frameId, { wordCount, difficulty, mode, category, teamMode = false }) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid;
  for (let i = 0; i < 5; i++) {
    const code = String(100000 + Math.floor(Math.random() * 900000)), ref = fs.doc(db, "rooms", code);
    const ok = await fs.runTransaction(db, async (tx) => {
      if ((await tx.get(ref)).exists()) return false;
      tx.set(ref, { hostUid: uid, createdAt: Date.now(), status: "WAITING", wordCount, category: category || null, difficulty: difficulty || null, mode, wordIds: [],
        players: { [uid]: playerMap(nick, level, frameId, false, teamMode ? "A" : null) }, rematchVotes: [], teamMode: !!teamMode });
      return true;
    });
    if (ok) return code;
  }
  throw new Error("code");
}
/** How long the account stays removed from the room joinRoom last refused with "kicked" (error_kicked_from_room names the minutes). */
let kickLeftMs = 0;
export const kickMinutes = () => Math.max(1, Math.ceil(kickLeftMs / 60000));
export async function joinRoom(code, nick, level, frameId) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid, ref = fs.doc(db, "rooms", code);
  return fs.runTransaction(db, async (tx) => {
    const s = await tx.get(ref);
    if (!s.exists()) return "notfound";
    const d = s.data(), players = d.players || {}, now = Date.now();
    const kicked = d.kickedUsers && d.kickedUsers[uid];
    if (kicked && kicked.until > now) { kickLeftMs = kicked.until - now; return "kicked"; }
    const present = Object.values(players).filter((p) => !p.left && now - (p.lastSeenAt || p.joinedAt || 0) <= 150000);
    const team = !!d.teamMode;
    if (!(uid in players) && present.length >= (team ? 4 : 8)) return "full";
    // a returning player keeps their team; a new one goes to the team with fewer present players (ties: A)
    const teamId = !team ? null : (players[uid] && players[uid].teamId) || (present.filter((p) => p.teamId === "A").length <= present.filter((p) => p.teamId === "B").length ? "A" : "B");
    if (d.status === "WAITING") tx.update(ref, { ["players." + uid]: playerMap(nick, level, frameId, false, teamId) });
    else tx.update(ref, { ["players." + uid]: playerMap(nick, level, frameId, true, teamId) });
    return "ok";
  });
}
export async function watchRoom(code, cb) {
  const { fs, db } = await init();
  return fs.onSnapshot(fs.doc(db, "rooms", code), (s) => cb(s.exists() ? { id: s.id, ...s.data() } : null), () => cb(null));
}
export async function watchReactions(code, cb) {
  const { fs, db } = await init(), cutoff = Date.now() - 5 * 60000;
  const q = fs.query(fs.collection(db, "rooms", code, "reactions"), fs.where("sentAt", ">", cutoff), fs.orderBy("sentAt"), fs.limitToLast(50));
  return fs.onSnapshot(q, (s) => cb(s.docs.map((d) => d.data()).filter((r) => r.uid && r.emoji != null)), () => cb([]));
}
export async function sendReaction(code, emoji, messageKey) {
  const { fs, db } = await init(); const uid = await myUid();
  await fs.addDoc(fs.collection(db, "rooms", code, "reactions"), { uid, emoji, messageKey, sentAt: Date.now() });
}
const upd = async (code, data) => { const { fs, db } = await init(); await fs.updateDoc(fs.doc(db, "rooms", code), data); };
export const setTeam = async (code, teamId) => upd(code, { ["players." + (await myUid()) + ".teamId"]: teamId });
export async function kickPlayer(code, uid, name) { await upd(code, { ["players." + uid]: (await init()).fs.deleteField(), ["kickedUsers." + uid]: { displayName: name, until: Date.now() + 30 * 60000 } }); }
export async function unbanPlayer(code, uid) { await upd(code, { ["kickedUsers." + uid]: (await init()).fs.deleteField() }); }
export const setReady = async (code, ready) => upd(code, { ["players." + (await myUid()) + ".ready"]: ready });
export const touchPresence = async (code, level, frameId) => upd(code, { ["players." + (await myUid()) + ".lastSeenAt"]: Date.now(), ["players." + (await myUid()) + ".level"]: level, ["players." + (await myUid()) + ".frameId"]: frameId });
export const leaveRoom = async (code) => upd(code, { ["players." + (await myUid()) + ".left"]: true });
export async function startCountdown(code) { await upd(code, { countdownStartedAt: Date.now() }); }
export async function cancelCountdown(code) { const { fs } = await init(); await upd(code, { countdownStartedAt: fs.deleteField() }); }
export async function startGame(code, wordIds) { const { fs } = await init(); await upd(code, { status: "PLAYING", wordIds, startedAt: Date.now(), countdownStartedAt: fs.deleteField() }); }
export async function submitRoomResult(code, totalScore, correctCount, wrongCount, fastestCorrectMs, items) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid, ref = fs.doc(db, "rooms", code);
  await fs.setDoc(fs.doc(db, "rooms", code, "results", uid), { itemsJson: JSON.stringify(items) });
  await upd(code, { [`players.${uid}.finished`]: true, [`players.${uid}.totalScore`]: totalScore, [`players.${uid}.correctCount`]: correctCount, [`players.${uid}.wrongCount`]: wrongCount, [`players.${uid}.fastestCorrectMs`]: fastestCorrectMs });
  await fs.runTransaction(db, async (tx) => {
    const s = await tx.get(ref); if (!s.exists()) return;
    const d = s.data(); if (d.status === "FINISHED") return;
    const active = Object.values(d.players || {}).filter((p) => !p.pendingNextRound && !p.left);
    if (active.length && active.every((p) => p.finished)) tx.update(ref, { status: "FINISHED" });
  });
}
export async function roomResultItems(code, uid) {
  const { fs, db } = await init();
  const s = await fs.getDoc(fs.doc(db, "rooms", code, "results", uid));
  try { return s.exists() ? JSON.parse(s.data().itemsJson) : []; } catch { return []; }
}
export async function voteRematch(code) { const { fs } = await init(); await upd(code, { rematchVotes: fs.arrayUnion(await myUid()) }); }
export async function returnToWaiting(code) {
  const { fs, db } = await init(), ref = fs.doc(db, "rooms", code);
  await fs.runTransaction(db, async (tx) => {
    const s = await tx.get(ref); if (!s.exists() || s.data().status !== "FINISHED") return;
    const players = {};
    for (const [u, p] of Object.entries(s.data().players || {})) if (!p.left) players[u] = playerMap(p.displayName || "", p.level || 1, p.frameId || "SCRIBBLER");
    tx.update(ref, { status: "WAITING", wordIds: [], players, rematchVotes: [] });
  });
}
export async function consumeInvite(id) { const { fs, db, auth } = await init(); await fs.deleteDoc(fs.doc(db, "users", auth.currentUser.uid, "invites", id)); }

// ================= Usernames: usernames/{foldedName} -> { uid, name, createdAt } (same rules as UsernameRepository) =================
export const usernameValid = (n) => n.length >= 2 && n.length <= 16 && /^[\p{L}\p{N}_.\- ]+$/u.test(n) && /[\p{L}\p{N}]/u.test(n) && nameAllowed(n); // shown to other players (league, rooms, friends)
export const usernameKey = (n) => n.trim().normalize("NFD").replace(/\p{M}+/gu, "").replace(/ı/g, "i").replace(/İ/g, "i").toLowerCase().replace(/ /g, "_");
// Claims `name` for this account, releasing `oldName` if it was ours. Returns "ok" | "taken" | "invalid" | "net".
export async function claimUsername(name, oldName) {
  name = name.trim().replace(/\s+/g, " "); if (!usernameValid(name)) return "invalid";
  try {
    const { fs, db, auth } = await init(), uid = auth.currentUser.uid;
    const nref = fs.doc(db, "usernames", usernameKey(name)), oref = oldName ? fs.doc(db, "usernames", usernameKey(oldName)) : null;
    const taken = await fs.runTransaction(db, async (tx) => {
      const ns = await tx.get(nref), os = oref && oref.path.join("/") !== nref.path.join("/") ? await tx.get(oref) : null;
      if (ns.exists() && ns.data().uid !== uid) return true;
      if (!ns.exists()) tx.set(nref, { uid, name, createdAt: Date.now() });
      if (os && os.exists() && os.data().uid === uid) tx.delete(oref);
      // The account's one name (usernameOwners, see firestore.rules) moves in the same transaction.
      tx.set(fs.doc(db, "usernameOwners", uid), { key: usernameKey(name) });
      return false;
    });
    if (taken) return "taken";
    await fs.setDoc(fs.doc(db, "users", uid), { nickname: name, username: name }, { merge: true });
    return "ok";
  } catch (e) { return "net"; }
}
export async function ensureUsername(current) {
  for (let i = 0; i < 12; i++) {
    const name = i === 0 ? current : "Karalak" + (100 + Math.floor(Math.random() * 1000 * (i + 1) * 10));
    const r = await claimUsername(name, i === 0 ? null : current);
    if (r === "ok") return name; if (r === "net") return null;
  }
  return null;
}

// ================= Bug reports (same document as BugReportRepositoryImpl) =================
export async function sendReport(category, description) {
  const { fs, db, auth } = await init();
  await fs.addDoc(fs.collection(db, "bugReports"), { uid: auth.currentUser.uid, category, description: description.trim().slice(0, 2000), appVersionName: "web", appVersionCode: 0, deviceModel: navigator.userAgent.slice(0, 80), androidSdk: 0, submittedAt: Date.now() });
}
export async function myReports() {
  const { fs, db, auth } = await init();
  const s = await fs.getDocs(fs.query(fs.collection(db, "bugReports"), fs.where("uid", "==", auth.currentUser.uid)));
  return s.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => b.submittedAt - a.submittedAt).slice(0, 30);
}
export async function deleteReport(id) { const { fs, db } = await init(); await fs.deleteDoc(fs.doc(db, "bugReports", id)); }

// ================= Duels: duels/{duelId} (same documents as DuelRepositoryImpl) =================
const toDuel = (d) => { const x = d.data(); if (!x.challengerUid || !x.opponentUid || typeof x.itemsJson !== "string") return null; let items = []; try { items = JSON.parse(x.itemsJson); } catch {} return { id: d.id, ...x, items, wordIds: x.wordIds || [], challengerScore: x.challengerScore || 0, challengerCorrectCount: x.challengerCorrectCount || 0, status: x.status || "AWAITING_OPPONENT", createdAt: x.createdAt || 0, seenByChallenger: x.seenByChallenger !== false }; };
// pushedAt / resultPushedAt: null = "not announced yet", the markers the push job looks for (worker/duel-push, like DuelRepositoryImpl).
export async function createDuel({ opponentUid, opponentName, items, challengerScore, challengerCorrectCount, wordIds, myName }) {
  const { fs, db, auth } = await init();
  await fs.addDoc(fs.collection(db, "duels"), { challengerUid: auth.currentUser.uid, challengerName: myName, opponentUid, opponentName, itemsJson: JSON.stringify(items), wordIds, challengerScore, challengerCorrectCount, opponentScore: null, opponentCorrectCount: null, status: "AWAITING_OPPONENT", createdAt: Date.now(), completedAt: null, seenByChallenger: true, pushedAt: null, resultPushedAt: null });
}
export async function getDuel(id) { const { fs, db } = await init(), s = await fs.getDoc(fs.doc(db, "duels", id)); return s.exists() ? toDuel(s) : null; }
/** Live lists: incoming (waiting for me), sent (all mine) and received-and-complete. cb gets {incoming, sent, received}. */
export async function listenDuels(cb) {
  const { fs, db, auth } = await init(), uid = auth.currentUser.uid, st = { incoming: [], sent: [], received: [] };
  const c = fs.collection(db, "duels"), newest = (l) => l.filter(Boolean).sort((a, b) => b.createdAt - a.createdAt).slice(0, 30), emit = () => cb({ ...st });
  const sub = (q, key) => fs.onSnapshot(q, (s) => { st[key] = newest(s.docs.map(toDuel)); emit(); }, () => { st[key] = []; emit(); });
  const un = [sub(fs.query(c, fs.where("opponentUid", "==", uid), fs.where("status", "==", "AWAITING_OPPONENT")), "incoming"), sub(fs.query(c, fs.where("challengerUid", "==", uid)), "sent"), sub(fs.query(c, fs.where("opponentUid", "==", uid), fs.where("status", "==", "COMPLETE")), "received")];
  return () => un.forEach((u) => u());
}
export async function submitDuelResult(id, opponentScore, opponentCorrectCount) { const { fs, db } = await init(); await fs.updateDoc(fs.doc(db, "duels", id), { status: "COMPLETE", opponentScore, opponentCorrectCount, completedAt: Date.now(), seenByChallenger: false }); }
export async function markDuelSeen(id) { const { fs, db } = await init(); await fs.updateDoc(fs.doc(db, "duels", id), { seenByChallenger: true }); }
export async function deleteDuel(id) { const { fs, db } = await init(); await fs.deleteDoc(fs.doc(db, "duels", id)); }

// ================= Cloud save: users/{uid}/backup/state (BackupRepositoryImpl) =================
export async function readBackup() {
  const { fs, db, auth } = await init(), s = await fs.getDoc(fs.doc(db, "users", auth.currentUser.uid, "backup", "state"));
  return s.exists() ? s.data() : null;
}
export async function writeBackup(snap) {
  const { fs, db, auth } = await init();
  await fs.setDoc(fs.doc(db, "users", auth.currentUser.uid, "backup", "state"), { ...snap, sealedAt: fs.serverTimestamp() }, { merge: true });
}

// AccountDeletionRepositoryImpl: the user's documents, then the sign-in itself. Throws {code:"auth/requires-recent-login"} when a fresh sign-in is needed.
// Same two steps as AccountDeletionRepositoryImpl: the deletion request (the server's daily run removes everything the
// account left anywhere, the sign-in included), then whatever the rules let this browser remove right away.
export async function deleteAccount() {
  const { fs, db, auth } = await init(), user = auth.currentUser, uid = user.uid, userDoc = fs.doc(db, "users", uid);
  await fs.setDoc(fs.doc(db, "deletionRequests", uid), { requestedAt: fs.serverTimestamp(), platform: "web" });
  const safe = async (f) => { try { await f(); } catch {} };
  const all = async (q) => (await fs.getDocs(q)).docs;
  await safe(async () => { for (const f of await all(fs.collection(db, "users", uid, "friends"))) await safe(() => fs.deleteDoc(fs.doc(db, "users", f.id, "friends", uid))); });
  for (const name of ["friends", "friendRequests", "invites", "blockedUsers", "inviteCooldowns", "private"]) {
    await safe(async () => { for (const d of await all(fs.collection(db, "users", uid, name))) await safe(() => fs.deleteDoc(d.ref)); });
  }
  await safe(async () => { const code = (await fs.getDoc(userDoc)).data()?.friendCode; if (code) await fs.deleteDoc(fs.doc(db, "friendCodes", code)); });
  await safe(async () => {
    const b = fs.writeBatch(db);
    for (const d of await all(fs.query(fs.collection(db, "usernames"), fs.where("uid", "==", uid)))) b.delete(d.ref);
    b.delete(fs.doc(db, "usernameOwners", uid)); await b.commit();
  });
  for (const [runs, items] of [["ghostRuns", "ghostRunItems"], ["pendingRuns", "pendingRunItems"]]) {
    await safe(async () => { for (const d of await all(fs.query(fs.collection(db, runs), fs.where("uid", "==", uid)))) { await safe(() => fs.deleteDoc(d.ref)); await safe(() => fs.deleteDoc(fs.doc(db, items, d.id))); } });
  }
  for (const c of ["pendingDailyChallenges", "bugReports"]) {
    await safe(async () => { for (const d of await all(fs.query(fs.collection(db, c), fs.where("uid", "==", uid)))) await safe(() => fs.deleteDoc(d.ref)); });
  }
  for (const f of ["challengerUid", "opponentUid"]) {
    await safe(async () => { for (const d of await all(fs.query(fs.collection(db, "duels"), fs.where(f, "==", uid)))) await safe(() => fs.deleteDoc(d.ref)); });
  }
  await safe(() => fs.deleteDoc(userDoc));
  const m = await import(`${CDN}/firebase-auth.js`);
  // A sign-in too old to delete here is deleted by the server run instead; this browser lets go of it either way.
  try { await m.deleteUser(user); } catch { await safe(() => m.signOut(auth)); }
  await m.signInAnonymously(auth);
}

// PlayerReporter.report: one report per player per reporter, read only by the reviewer. A second report of the same player
// hits the first one's document, which the rules never let anyone overwrite — it is already with the reviewer, so it counts as sent.
export async function reportPlayer(reportedUid, nickname, reason, context) {
  const { fs, db, auth } = await init(), me = auth.currentUser.uid;
  try {
    await fs.setDoc(fs.doc(db, "playerReports", `${reportedUid}__${me}`), { reporterUid: me, reportedUid, nickname: String(nickname).slice(0, 40), reason, context: String(context).slice(0, 32), createdAt: fs.serverTimestamp() });
  } catch (e) { if (e.code !== "permission-denied") throw e; }
}

// A friend request to someone met in a room (FriendRepositoryImpl.sendFriendRequest): one document in their friendRequests.
export async function sendFriendRequestTo(uid, name, myNick) {
  const { fs, db, auth } = await init();
  await fs.setDoc(fs.doc(db, "users", uid, "friendRequests", auth.currentUser.uid), { fromNickname: myNick, sentAt: Date.now(), fromUid: auth.currentUser.uid });
}

// ---- "Bil Bakalım" links (GuessRepositoryImpl.kt, hosting/bil): a drawing sent as a link, guessed by whoever opens it.
// The word is never stored, only a salted SHA-256 of its folded spelling (GuessCodec.kt computes the same string).
const GUESS_ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const guessRandom = (n) => { const a = crypto.getRandomValues(new Uint32Array(n)); return Array.from(a, (v) => GUESS_ALPHABET[v % GUESS_ALPHABET.length]).join(""); };
async function sha256Hex(text) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(d), (b) => b.toString(16).padStart(2, "0")).join("");
}
/** The salted hash of a word, exactly as GuessCodec.hash writes it. */
export const guessHash = (salt, word) => sha256Hex(`${salt}:${foldWord(word)}`);

/** The link, or null when it does not exist or has expired (the rules refuse an expired one as permission-denied). */
export async function getGuessLink(id) {
  const { fs, db } = await init();
  try {
    const d = await fs.getDoc(fs.doc(db, "guessLinks", id));
    if (!d.exists()) return null;
    const x = d.data();
    if (!x.expiresAt || x.expiresAt <= Date.now()) return null;
    return { id, ownerUid: x.ownerUid, ownerName: x.ownerName || "", lang: x.lang || "tr", salt: x.salt, hash: x.hash, pattern: x.pattern || "", first: x.first || "", strokesJson: x.strokesJson || "", seconds: x.seconds || 0 };
  } catch (e) { if (e.code === "permission-denied") return null; throw e; }
}

/** Leaves the outcome in the owner's inbox: one entry per person per link, a second attempt is refused by the rules and ignored. */
export async function sendGuessResult(link, solved, attempts, myName) {
  const { fs, db, auth } = await init(), me = auth.currentUser.uid;
  if (me === link.ownerUid) return;
  try {
    await fs.setDoc(fs.doc(db, "users", link.ownerUid, "guessInbox", `${link.id}_${me}`), { linkId: link.id, fromUid: me, fromName: String(myName || "?").slice(0, 40), solved: !!solved, attempts: Math.min(3, Math.max(1, attempts)), at: Date.now() });
  } catch (e) { if (e.code !== "permission-denied") throw e; }
}

/** Turns a drawing into a link of this visitor's own ("sıra sende"); returns its id. [strokesJson] is GuessCodec's compact form. */
export async function createGuessLink({ word, lang, strokesJson, seconds, ownerName }) {
  const { fs, db, auth } = await init();
  const id = guessRandom(10), salt = guessRandom(12), now = Date.now();
  const folded = foldWord(word).split(" ").filter(Boolean);
  // the link and its line in the day's quota in one batch: the rules refuse either without the other (twenty a day per account)
  const me = auth.currentUser.uid, quotaRef = fs.doc(db, "guessQuota", me), day = Math.floor((now + 3 * 3600e3) / 864e5);
  const q = await fs.getDoc(quotaRef).catch(() => null), used = q && q.exists() && q.data().day === day ? q.data().count || 0 : 0;
  if (used >= 20) { const e = new Error("limit"); e.code = "guess-limit"; throw e; }
  const batch = fs.writeBatch(db);
  batch.set(fs.doc(db, "guessLinks", id), {
    ownerUid: auth.currentUser.uid, ownerName: String(ownerName || "").slice(0, 40), lang, salt,
    hash: await guessHash(salt, word), pattern: folded.map((w) => w.length).join(" "), first: word.trim().slice(0, 1).toLocaleUpperCase(lang),
    strokesJson, seconds: Math.min(120, Math.max(0, seconds | 0)), createdAt: now, expiresAt: now + 30 * 864e5,
  });
  batch.set(quotaRef, { day, count: used + 1, last: id });
  await batch.commit();
  return id;
}

// ---- friend streaks (FriendStreaks.kt / FriendStreakRepositoryImpl.kt): a duel of ten words or more played to the end counts as
// today's day of the pair. The same transitions as the app writes and firestore.rules allows; days are Türkiye days (UTC+3).
export const turkeyDay = (ms = Date.now()) => Math.floor((ms + 3 * 3600e3) / 864e5);
/** What a finished duel does to the pair's streak document [s] (null: none yet); null when nothing is to be written. */
export function streakAfterDuel(s, me, friend, today, now) {
  const uids = me < friend ? [me, friend] : [friend, me];
  const doc = (count, best, run, lastDay, pendingDay, repairs, repairedBy) => ({ uids, count, best: Math.max(best, count), run, lastDay, pendingDay, repairs, ...(repairedBy ? { repairedBy } : {}), updatedAt: now });
  if (!s) return doc(1, 1, 1, today, -1, 0, null);
  if (s.lastDay >= today) return null;
  if (s.lastDay === today - 1) return doc(s.count + 1, s.best, s.run, today, -1, s.repairs, s.repairedBy);
  if (s.lastDay === today - 2) return s.pendingDay === today ? null : doc(s.count, s.best, s.run, s.lastDay, today, s.repairs, s.repairedBy);
  return doc(s.pendingDay === today - 1 ? 2 : 1, s.best, s.run + 1, today, -1, s.repairs, s.repairedBy);
}
export async function recordFriendDuel(friendUid) {
  const { fs, db, auth } = await init(), me = auth.currentUser.uid;
  const ref = fs.doc(db, "friendStreaks", me < friendUid ? `${me}_${friendUid}` : `${friendUid}_${me}`);
  await fs.runTransaction(db, async (tx) => {
    const snap = await tx.get(ref), x = snap.exists() ? snap.data() : null;
    const cur = x && { count: x.count || 0, best: x.best || 0, run: x.run || 1, lastDay: x.lastDay ?? -1e9, pendingDay: x.pendingDay ?? -1, repairs: x.repairs || 0, repairedBy: x.repairedBy || null };
    const next = streakAfterDuel(cur, me, friendUid, turkeyDay(), Date.now());
    if (next) tx.set(ref, next);
  });
}
