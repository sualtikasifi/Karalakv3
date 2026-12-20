// firestore.rules on the Firestore emulator: who may write what, the cases a modified client would try first.
// Run with `npm test` in this folder (the emulator needs Java). The deploy workflow runs it before publishing rules.
// Every honest flow the apps perform is checked to still pass, and every attack found in the October 2026 audit is
// checked to stay closed.
import { initializeTestEnvironment, assertFails, assertSucceeds } from "@firebase/rules-unit-testing";
import {
  doc, setDoc, updateDoc, deleteDoc, deleteField, getDoc, getDocs, collection, query, where, addDoc,
  serverTimestamp, writeBatch, arrayUnion, runTransaction,
} from "firebase/firestore";
import { readFileSync } from "node:fs";

const env = await initializeTestEnvironment({
  projectId: "karalak-rules-test",
  firestore: { rules: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8"), host: "127.0.0.1", port: 8080 },
});
// A clean database every run: the emulator keeps what earlier runs wrote, and a "create" against a leftover document
// is an update to the rules.
await env.clearFirestore();
const db = (uid, token) => env.authenticatedContext(uid, token).firestore();
const linked = (uid) => db(uid, { firebase: { sign_in_provider: "google.com" } });
const guest = (uid) => db(uid, { firebase: { sign_in_provider: "anonymous" } });
const reviewer = () => db("rev", { email: "raunen3075@gmail.com", email_verified: true });
const player = (name) => ({ displayName: name, ready: false, totalScore: 0, left: false, finished: false });
let failures = 0;
async function check(name, p) {
  try { await p; console.log("ok   ", name); } catch (e) { failures++; console.log("FAIL ", name, "—", e.message); }
}
const seed = (path, data) => env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), ...path), data));

// The league month as the apps stamp it (Istanbul calendar).
const ist = new Date(Date.now() + 3 * 3600e3);
const PERIOD = ist.getUTCFullYear() * 12 + ist.getUTCMonth();

// ---- rooms
async function seedRoom(code, extra = {}) {
  await seed(["rooms", code], { hostUid: "host", createdAt: 1, status: "WAITING", wordIds: [], rematchVotes: [], players: { host: player("Host"), p1: player("P1") }, ...extra });
}
await seedRoom("111111");
await check("a newcomer joins with their own row", assertSucceeds(updateDoc(doc(db("new"), "rooms", "111111"), { "players.new": player("New") })));
await check("a room is looked up by its code", assertSucceeds(getDoc(doc(db("stranger"), "rooms", "111111"))));
await check("nobody lists every room", assertFails(getDocs(collection(db("stranger"), "rooms"))));
await seedRoom("111112");
await check("a newcomer cannot change the room while joining", assertFails(updateDoc(doc(db("new"), "rooms", "111112"), { "players.new": player("New"), status: "PLAYING" })));
await check("a newcomer cannot ban anyone while joining", assertFails(updateDoc(doc(db("new2"), "rooms", "111112"), { "players.new2": player("N2"), "kickedUsers.p1": { displayName: "P1", until: 9e12 } })));
await check("a listed player updates their own row", assertSucceeds(updateDoc(doc(db("p1"), "rooms", "111112"), { "players.p1.ready": true })));
await check("a listed player cannot start the round (host only)", assertFails(updateDoc(doc(db("p1"), "rooms", "111112"), { status: "PLAYING", wordIds: [1, 2, 3] })));
await check("a listed player cannot change the words", assertFails(updateDoc(doc(db("p1"), "rooms", "111112"), { wordIds: [9] })));
await check("the host starts the countdown", assertSucceeds(updateDoc(doc(db("host"), "rooms", "111112"), { countdownStartedAt: 5 })));
await check("the host starts the round", assertSucceeds(updateDoc(doc(db("host"), "rooms", "111112"), { status: "PLAYING", wordIds: [1, 2, 3], startedAt: 6, countdownStartedAt: deleteField() })));
await check("a listed player finishes their own round", assertSucceeds(updateDoc(doc(db("p1"), "rooms", "111112"), { "players.p1.finished": true, "players.p1.totalScore": 10 })));
await check("a listed player ends the round once everyone is done", assertSucceeds(updateDoc(doc(db("p1"), "rooms", "111112"), { status: "FINISHED" })));
await check("a listed player votes for a rematch", assertSucceeds(updateDoc(doc(db("p1"), "rooms", "111112"), { rematchVotes: arrayUnion("p1") })));
await check("a listed player cannot vote for someone else", assertFails(updateDoc(doc(db("p1"), "rooms", "111112"), { rematchVotes: arrayUnion("host") })));
await check("a listed player cannot ban anyone", assertFails(updateDoc(doc(db("p1"), "rooms", "111112"), { "kickedUsers.host": { displayName: "Host", until: 9e12 } })));
await check("a listed player cannot edit someone else's row", assertFails(updateDoc(doc(db("p1"), "rooms", "111112"), { "players.host.totalScore": 99 })));
await check("the host kicks", assertSucceeds(updateDoc(doc(db("host"), "rooms", "111112"), { "players.p1": deleteField(), "kickedUsers.p1": { displayName: "P1", until: 9e12 } })));
await check("a kicked player cannot come back", assertFails(updateDoc(doc(db("p1"), "rooms", "111112"), { "players.p1": player("P1") })));
await check("the host unbans", assertSucceeds(updateDoc(doc(db("host"), "rooms", "111112"), { "kickedUsers.p1": deleteField() })));
await seedRoom("111113", { status: "FINISHED", rematchVotes: ["p1"] });
await check("any player resets a finished room for a rematch", assertSucceeds(updateDoc(doc(db("p1"), "rooms", "111113"), { status: "PLAYING", wordIds: [4], startedAt: 5, players: { host: player("Host"), p1: player("P1") }, rematchVotes: [] })));
await seedRoom("111114", { status: "FINISHED", kickedUsers: { x: { displayName: "X", until: 9e12 } } });
await check("a reset that leaves the ban list alone passes", assertSucceeds(updateDoc(doc(db("p1"), "rooms", "111114"), { status: "WAITING", wordIds: [], players: { host: player("Host"), p1: player("P1") }, rematchVotes: [] })));
await seedRoom("111115", { status: "FINISHED" });
await check("a reset cannot change the room's settings", assertFails(updateDoc(doc(db("p1"), "rooms", "111115"), { status: "WAITING", players: { host: player("Host"), p1: player("P1") }, rematchVotes: [], wordCount: 50 })));
await check("nobody seizes the host", assertFails(updateDoc(doc(db("p1"), "rooms", "111114"), { hostUid: "p1" })));
await seedRoom("130246", { hostUid: "", createdAt: 0 });
await check("the bot room stays broadly writable", assertSucceeds(updateDoc(doc(db("any"), "rooms", "130246"), { status: "PLAYING" })));
await check("nobody bans players from the bot room", assertFails(updateDoc(doc(db("any"), "rooms", "130246"), { "kickedUsers.p1": { displayName: "P1", until: 9e12 } })));
// drawings and chat are for the room's own players
await seedRoom("222222", { status: "PLAYING" });
await seed(["rooms", "222222", "results", "host"], { itemsJson: "[]" });
await check("a player reads the room's drawings", assertSucceeds(getDoc(doc(db("p1"), "rooms", "222222", "results", "host"))));
await check("a stranger cannot read a room's drawings", assertFails(getDoc(doc(db("stranger"), "rooms", "222222", "results", "host"))));
await check("a player writes their own drawings", assertSucceeds(setDoc(doc(db("p1"), "rooms", "222222", "results", "p1"), { itemsJson: "[]" })));
await check("a stranger cannot leave drawings in a room", assertFails(setDoc(doc(db("stranger"), "rooms", "222222", "results", "stranger"), { itemsJson: "[]" })));
await check("a player cannot write another player's drawings", assertFails(setDoc(doc(db("p1"), "rooms", "222222", "results", "host"), { itemsJson: "[]" })));
await check("a result holds only the drawings", assertFails(setDoc(doc(db("p1"), "rooms", "222222", "results", "p1"), { itemsJson: "[]", junk: "x" })));
await check("a player posts a reaction", assertSucceeds(addDoc(collection(db("p1"), "rooms", "222222", "reactions"), { uid: "p1", emoji: "😂", messageKey: "funny", sentAt: 1 })));
await check("a stranger cannot post a reaction", assertFails(addDoc(collection(db("stranger"), "rooms", "222222", "reactions"), { uid: "stranger", emoji: "😂", messageKey: "funny", sentAt: 1 })));
await check("a reaction cannot carry extra data", assertFails(addDoc(collection(db("p1"), "rooms", "222222", "reactions"), { uid: "p1", emoji: "x", messageKey: "k", sentAt: 1, junk: "x".repeat(1000) })));
await check("a stranger cannot read the chat", assertFails(getDocs(collection(db("stranger"), "rooms", "222222", "reactions"))));

// ---- recorded rounds waiting for review
await check("a round with a normal nickname is filed", assertSucceeds(setDoc(doc(db("u1"), "pendingRuns", "r1"), { uid: "u1", nickname: "Zeynep", totalScore: 10 })));
await check("a round without a nickname is filed", assertSucceeds(setDoc(doc(db("u1"), "pendingRuns", "r2"), { uid: "u1", totalScore: 10 })));
await check("a round with a 41-character nickname is refused", assertFails(setDoc(doc(db("u1"), "pendingRuns", "r3"), { uid: "u1", nickname: "x".repeat(41) })));
await check("a round with a nickname that is not text is refused", assertFails(setDoc(doc(db("u1"), "pendingRuns", "r4"), { uid: "u1", nickname: { a: 1 } })));
await check("a round filed for someone else is refused", assertFails(setDoc(doc(db("u1"), "pendingRuns", "r5"), { uid: "u2", nickname: "a" })));
await check("a stranger cannot read the review queue", assertFails(getDocs(collection(db("u2"), "pendingRuns"))));
await check("the author reads their own queued round", assertSucceeds(getDoc(doc(db("u1"), "pendingRuns", "r1"))));
await check("the reviewer reads the queue", assertSucceeds(getDocs(collection(reviewer(), "pendingRuns"))));
await check("the author withdraws their own round", assertSucceeds(deleteDoc(doc(db("u1"), "pendingRuns", "r2"))));
await check("a player cannot put a round in the live pool", assertFails(setDoc(doc(db("u1"), "ghostRuns", "g1"), { uid: "u1", nickname: "a" })));
await check("the reviewer can", assertSucceeds(setDoc(doc(reviewer(), "ghostRuns", "g1"), { uid: "u1", nickname: "a" })));
await seed(["ghostRuns", "g2"], { uid: "u1", nickname: "a", level: 79, levelBand: 7, frameId: "DEFAULT", totalScore: 90 });
await check("the reviewer renames and re-levels a pool round together with its band", assertSucceeds(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { nickname: "Ece", level: 23, levelBand: 2, frameId: "DEFAULT", photoKey: "bot_photo_a01" })));
await check("a level change that leaves the band behind is refused", assertFails(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { level: 55 })));
await check("a level above the top is refused", assertFails(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { level: 101, levelBand: 10 })));
await check("the score of a pool round cannot be changed", assertFails(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { totalScore: 999 })));
await check("the reviewer switches a pool round on", assertSucceeds(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { active: true })));
await check("and off again", assertSucceeds(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { active: false })));
await check("a flag that is not a boolean is refused", assertFails(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { active: "yes" })));
await check("the flag cannot ride along with a score change", assertFails(updateDoc(doc(reviewer(), "ghostRuns", "g2"), { active: true, totalScore: 999 })));
await check("a player cannot switch a pool round on", assertFails(updateDoc(doc(db("u1"), "ghostRuns", "g2"), { active: true })));
await check("a player cannot re-level a pool round", assertFails(updateDoc(doc(db("u1"), "ghostRuns", "g2"), { level: 10, levelBand: 0 })));
await seed(["pendingRuns", "q1"], { uid: "u1", nickname: "a", level: 79, levelBand: 7, frameId: "DEFAULT", totalScore: 90 });
await check("the reviewer edits a queued round before approving it", assertSucceeds(updateDoc(doc(reviewer(), "pendingRuns", "q1"), { nickname: "Kaan", level: 41, levelBand: 4 })));
await seed(["pendingDailyChallenges", "d1"], { uid: "u1", itemsJson: "[]" });
await check("a stranger cannot read a daily attempt", assertFails(getDoc(doc(db("u2"), "pendingDailyChallenges", "d1"))));
await seed(["detectorEvents", "e1"], { uid: "u1", sampleStrokesJson: "[]" });
await check("a stranger cannot read handwriting samples", assertFails(getDocs(collection(db("u2"), "detectorEvents"))));

// ---- profiles and the league
await check("a new account publishes a modest score", assertSucceeds(setDoc(doc(db("u3"), "users", "u3"), { nickname: "A", periodXp: 1200, periodId: PERIOD, periodXpAt: serverTimestamp(), periodStartAt: serverTimestamp(), level: 5 })));
await check("a further score keeps the month's start", assertSucceeds(updateDoc(doc(db("u3"), "users", "u3"), { periodXp: 2400, periodXpAt: serverTimestamp(), periodId: PERIOD })));
await check("the month's start cannot be moved back", assertFails(updateDoc(doc(db("u3"), "users", "u3"), { periodXp: 2500, periodXpAt: serverTimestamp(), periodId: PERIOD, periodStartAt: new Date(Date.now() - 20 * 864e5) })));
await check("a new account cannot open the month at the ceiling", assertFails(setDoc(doc(db("n1"), "users", "n1"), { nickname: "cheat", periodXp: 300000, totalXp: 5000000, level: 100, periodId: PERIOD, periodXpAt: serverTimestamp(), periodStartAt: serverTimestamp() })));
await check("a score without the month's start stamp is refused", assertFails(setDoc(doc(db("n2"), "users", "n2"), { nickname: "x", periodXp: 100, periodId: PERIOD, periodXpAt: serverTimestamp() })));
let chain = 1;
let chainOk = true;
for (let i = 0; i < 4 && chainOk; i++) {
  chain += 29000;
  try { await updateDoc(doc(db("u3"), "users", "u3"), { periodXp: chain, periodXpAt: serverTimestamp(), periodId: PERIOD }); } catch { chainOk = false; }
}
await check("back-to-back writes cannot climb past the burst", chainOk ? Promise.reject(new Error(`reached ${chain}`)) : Promise.resolve());
await check("a score for a month that is over is refused", assertFails(setDoc(doc(db("n3"), "users", "n3"), { periodXp: 100, periodId: PERIOD - 2, periodXpAt: serverTimestamp(), periodStartAt: serverTimestamp() })));
await check("nobody writes someone else's profile", assertFails(setDoc(doc(db("u4"), "users", "u3"), { nickname: "B" })));
await check("nobody writes their own league prize", assertFails(setDoc(doc(db("u3"), "users", "u3", "private", "leagueAwards"), { won: ["crown"] })));
await check("a profile name of 5000 characters is refused", assertFails(setDoc(doc(db("u5"), "users", "u5"), { nickname: "x".repeat(5000) }, { merge: true })));
await check("a Google photo is accepted as the picture", assertSucceeds(setDoc(doc(db("u5"), "users", "u5"), { nickname: "Ece", avatarUrl: "https://lh3.googleusercontent.com/a/abc=s96-c" }, { merge: true })));
await check("a gallery picture is accepted as the picture", assertSucceeds(setDoc(doc(db("u5"), "users", "u5"), { avatarUrl: "avatar:bunny_astronaut" }, { merge: true })));
await check("a gallery id with other characters is refused", assertFails(setDoc(doc(db("u5"), "users", "u5"), { avatarUrl: "avatar:../fox" }, { merge: true })));
await check("a gallery id in capitals is refused", assertFails(setDoc(doc(db("u5"), "users", "u5"), { avatarUrl: "avatar:FOX" }, { merge: true })));
await check("an empty gallery id is refused", assertFails(setDoc(doc(db("u5"), "users", "u5"), { avatarUrl: "avatar:" }, { merge: true })));
await check("a too long gallery id is refused", assertFails(setDoc(doc(db("u5"), "users", "u5"), { avatarUrl: "avatar:" + "a".repeat(33) }, { merge: true })));
await check("any other picture address is refused", assertFails(setDoc(doc(db("u5"), "users", "u5"), { avatarUrl: "https://evil.example/pixel.png" }, { merge: true })));
await check("the owner deletes their own profile", assertSucceeds(deleteDoc(doc(db("u5"), "users", "u5"))));
// the global table counts the players ahead of you
await check("the players ahead of you can be counted", assertSucceeds(getDocs(query(collection(db("u3"), "users"), where("periodId", "==", PERIOD), where("periodXp", ">", 10)))));

// ---- referrals
await check("an invitee records who invited them", assertSucceeds(setDoc(doc(db("i1"), "users", "i1"), { invitedByUid: "b", invitedByAtMillis: 1, referralRewardGranted: false }, { merge: true })));
await check("the inviter cannot be swapped afterwards", assertFails(updateDoc(doc(db("i1"), "users", "i1"), { invitedByUid: "z" })));
await seed(["users", "i2"], { nickname: "inv", invitedByUid: "b", referralRewardGranted: true, level: 5 });
await check("a paid referral cannot be reset to unpaid", assertFails(updateDoc(doc(db("i2"), "users", "i2"), { referralRewardGranted: false })));
await check("nobody invites themselves", assertFails(setDoc(doc(db("i3"), "users", "i3"), { invitedByUid: "i3", referralRewardGranted: false }, { merge: true })));

// ---- the cloud save
await env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), "users", "g", "backup", "state"), { goldBalance: 100, lifetimeXp: 100, sealedAt: new Date(Date.now() - 1000) }));
await check("a save grows within the hourly allowance", assertSucceeds(setDoc(doc(db("g"), "users", "g", "backup", "state"), { goldBalance: 5000, lifetimeXp: 3000, sealedAt: serverTimestamp() })));
await check("a first save is held to the first-save ceiling", assertFails(setDoc(doc(db("g2"), "users", "g2", "backup", "state"), { goldBalance: 1500000, lifetimeXp: 5000000, sealedAt: serverTimestamp() })));
await check("an ordinary first save goes through", assertSucceeds(setDoc(doc(db("g3"), "users", "g3", "backup", "state"), { goldBalance: 20000, lifetimeXp: 40000, sealedAt: serverTimestamp() })));
await check("a daily activity marker in the app's shape is accepted", assertSucceeds(setDoc(doc(db("g"), "adminStats", "2026-12-02", "users", "g"), { at: serverTimestamp(), uid: "g" })));
await check("a marker carrying other data is refused", assertFails(setDoc(doc(db("g2"), "adminStats", "2026-12-02", "users", "g2"), { at: serverTimestamp(), uid: "g2", junk: "x" })));
await check("a marker under a made-up day is refused", assertFails(setDoc(doc(db("g3"), "adminStats", "spam-day", "users", "g3"), { at: serverTimestamp(), uid: "g3" })));
await check("a save with rune levels inside the map goes through", assertSucceeds(setDoc(doc(db("g"), "users", "g", "backup", "state"), { goldBalance: 5000, lifetimeXp: 3000, sealedAt: serverTimestamp(), runeLevels: { word_gold: 5, xp_1: 2, streak_key: 1 } })));
await check("a save cannot name a rune the map does not have", assertFails(setDoc(doc(db("g"), "users", "g", "backup", "state"), { goldBalance: 5000, lifetimeXp: 3000, sealedAt: serverTimestamp(), runeLevels: { made_up_rune: 1 } })));
await check("a save cannot hold a rune above its top level", assertFails(setDoc(doc(db("g"), "users", "g", "backup", "state"), { goldBalance: 5000, lifetimeXp: 3000, sealedAt: serverTimestamp(), runeLevels: { word_gold: 6 } })));
await check("a save cannot hold a negative or fractional rune level", assertFails(setDoc(doc(db("g"), "users", "g", "backup", "state"), { goldBalance: 5000, lifetimeXp: 3000, sealedAt: serverTimestamp(), runeLevels: { word_gold: 2.5 } })));
await check("a save cannot be deleted from a client", assertFails(deleteDoc(doc(db("g"), "users", "g", "backup", "state"))));

// ---- moderation
await check("a player cannot write a penalty against another", assertFails(setDoc(doc(db("u1"), "penalties", "p1"), { uid: "u2", xp: 500, appliedAt: 0 })));
await seed(["penalties", "p2"], { uid: "u1", xp: 500, appliedAt: 0 });
await check("a player marks their own penalty applied", assertSucceeds(updateDoc(doc(db("u1"), "penalties", "p2"), { appliedAt: 5 })));
await check("but cannot soften it", assertFails(updateDoc(doc(db("u1"), "penalties", "p2"), { xp: 0 })));
await seed(["pendingRuns", "r9"], { uid: "u1", xpEarned: 10, goldEarned: 5 });
await check("the author raises what a room round paid", assertSucceeds(updateDoc(doc(db("u1"), "pendingRuns", "r9"), { xpEarned: 60, goldEarned: 40 })));
await check("but not lower", assertFails(updateDoc(doc(db("u1"), "pendingRuns", "r9"), { xpEarned: 1 })));
await check("nor anything else on the round", assertFails(updateDoc(doc(db("u1"), "pendingRuns", "r9"), { totalScore: 99 })));
await check("nor somebody else's round", assertFails(updateDoc(doc(db("u2"), "pendingRuns", "r9"), { xpEarned: 70 })));
await check("a player notes a lost room round", assertSucceeds(setDoc(doc(db("u1"), "roomLosses", "ROOM_u1"), { uid: "u1", winnerUid: "u2", roomCode: "ROOM", xp: 25, gold: 100 })));
await check("a loss note cannot be filed for someone else", assertFails(setDoc(doc(db("u1"), "roomLosses", "ROOM_u3"), { uid: "u3", winnerUid: "u2", roomCode: "ROOM", xp: 25, gold: 100 })));
await check("a loss note cannot claim a huge reward", assertFails(setDoc(doc(db("u1"), "roomLosses", "ROOM_x"), { uid: "u1", winnerUid: "u2", roomCode: "ROOM", xp: 99999, gold: 1 })));
await check("the bot's training drawings are sealed", assertFails(setDoc(doc(db("u1"), "botTrainedWords", "1"), { wordId: 1, strokesJson: "[]" })));
const report = (reporter, extra = {}) => ({ reporterUid: reporter, reason: "OFFENSIVE", reportedUid: "victim", runId: "run9", strokesJson: "[]", ...extra });
await check("a signed-in player reports a drawing", assertSucceeds(setDoc(doc(linked("s1"), "drawingReports", "run9__s1"), report("s1", { reporterLinked: true }))));
await check("a guest cannot claim to be a signed-in reporter", assertFails(setDoc(doc(guest("s2"), "drawingReports", "run9__s2"), report("s2", { reporterLinked: true }))));
await check("a guest's report is filed as a guest's", assertSucceeds(setDoc(doc(guest("s3"), "drawingReports", "run9__s3"), report("s3", { reporterLinked: false }))));
await check("a player reports another player's name", assertSucceeds(setDoc(doc(db("r1"), "playerReports", "bad__r1"), { reporterUid: "r1", reportedUid: "bad", nickname: "BadName", reason: "NAME", context: "league", createdAt: serverTimestamp() })));
await check("a player report cannot be filed for someone else", assertFails(setDoc(doc(db("r1"), "playerReports", "bad__r2"), { reporterUid: "r2", reportedUid: "bad", nickname: "B", reason: "NAME", createdAt: serverTimestamp() })));
await check("players cannot read reports", assertFails(getDoc(doc(db("bad"), "playerReports", "bad__r1"))));

// ---- statistics
await check("a device writes its own day's counters", assertSucceeds(setDoc(doc(db("d1"), "adminStats", "2026-10-27", "devices", "d1"), { day: "2026-10-27", counts: { app__open__count: 1 } })));
await check("a device cannot write another device's counters", assertFails(setDoc(doc(db("d1"), "adminStats", "2026-10-27", "devices", "d2"), { day: "2026-10-27", counts: {} })));
await check("nobody overwrites the shared day document", assertFails(setDoc(doc(db("d1"), "adminStats", "2026-10-27"), { day: "2026-10-27", counts: { ads__revenue: 999999 } })));

// ---- friends
await seed(["users", "b"], { nickname: "Bob" });
await check("a friend request is sent", assertSucceeds(setDoc(doc(db("a"), "users", "b", "friendRequests", "a"), { fromNickname: "A", sentAt: 1, fromUid: "a" })));
await check("a friend request cannot be sent in someone else's name", assertFails(setDoc(doc(db("c"), "users", "b", "friendRequests", "a"), { fromNickname: "A", sentAt: 1 })));
await seed(["users", "b", "blockedUsers", "d"], { at: 1 });
await check("a blocked player cannot send a request", assertFails(setDoc(doc(db("d"), "users", "b", "friendRequests", "d"), { fromNickname: "D", sentAt: 1 })));
await check("nobody reads another player's requests", assertFails(getDoc(doc(db("c"), "users", "b", "friendRequests", "a"))));
await check("nobody writes themselves into a stranger's friends list", assertFails(setDoc(doc(db("x"), "users", "b", "friends", "x"), { nickname: "X", addedAt: 1 })));
await check("a blocked player cannot write themselves into the list", assertFails(setDoc(doc(db("d"), "users", "b", "friends", "d"), { nickname: "D", addedAt: 1 })));
{
  // b accepts a's request (users/b/friendRequests/a): both entries and the request in one batch
  const bb = db("b"), batch = writeBatch(bb);
  batch.set(doc(bb, "users", "b", "friends", "a"), { nickname: "A", addedAt: 1 });
  batch.set(doc(bb, "users", "a", "friends", "b"), { nickname: "Bob", addedAt: 1 });
  batch.delete(doc(bb, "users", "b", "friendRequests", "a"));
  await check("accepting a request writes both halves", assertSucceeds(batch.commit()));
}
await check("a friend entry cannot carry a 5000-character name", assertFails(setDoc(doc(db("a"), "users", "a", "friends", "q"), { nickname: "x".repeat(5000), addedAt: 1 })));
{
  // guest g1 (friends with f1) signs in to an existing account acct1: the old uid leaves a secret, the new one presents it
  await seed(["users", "f1", "friends", "g1"], { nickname: "Guest", addedAt: 1 });
  await seed(["users", "g1", "friends", "f1"], { nickname: "F1", addedAt: 1 });
  await check("the old account leaves its moving secret", assertSucceeds(setDoc(doc(db("g1"), "users", "g1", "private", "migration"), { token: "s3cret-token-0123456789", at: 1 })));
  await check("the new account records where it came from", assertSucceeds(setDoc(doc(db("acct1"), "users", "acct1", "private", "migratedFrom"), { uid: "g1", token: "s3cret-token-0123456789" })));
  const na = db("acct1"), batch = writeBatch(na);
  batch.set(doc(na, "users", "acct1", "friends", "f1"), { nickname: "F1", addedAt: 2 });
  batch.set(doc(na, "users", "f1", "friends", "acct1"), { nickname: "Me", addedAt: 2 });
  batch.delete(doc(na, "users", "f1", "friends", "g1"));
  await check("the new account takes over the old one's friendships", assertSucceeds(batch.commit()));
  await check("a wrong secret takes over nothing", (async () => {
    await seed(["users", "f2", "friends", "g2"], { nickname: "Guest", addedAt: 1 });
    await seed(["users", "g2", "private", "migration"], { token: "real-secret-0123456789", at: 1 });
    await setDoc(doc(db("evil"), "users", "evil", "private", "migratedFrom"), { uid: "g2", token: "guessed-secret-000000" });
    await assertFails(setDoc(doc(db("evil"), "users", "f2", "friends", "evil"), { nickname: "Evil", addedAt: 1 }));
  })());
}

// ---- duels, invites, usernames, friend codes
await seed(["users", "v", "blockedUsers", "w"], { at: 1 });
const duel = (from, to) => ({ challengerUid: from, challengerName: "W", opponentUid: to, opponentName: "V", itemsJson: "[]", wordIds: [1, 2], challengerScore: 1, challengerCorrectCount: 1, opponentScore: null, opponentCorrectCount: null, status: "AWAITING_OPPONENT", createdAt: 1, completedAt: null, seenByChallenger: true });
await seed(["users", "z", "friends", "w"], { nickname: "W", addedAt: 1 });
await check("a duel is created", assertSucceeds(setDoc(doc(db("w"), "duels", "dd1"), duel("w", "z"))));
await check("a stranger cannot challenge someone who is not their friend", assertFails(setDoc(doc(db("w"), "duels", "dd9"), duel("w", "nofriend"))));
await check("a blocked player cannot challenge the blocker", assertFails(setDoc(doc(db("w"), "duels", "dd2"), duel("w", "v"))));
await seed(["users", "v", "friends", "fr"], { nickname: "Fr", addedAt: 1 });
const invite = (from) => ({ fromUid: from, fromNickname: "Fr", roomCode: "123456", sentAt: 1 });
await check("a friend sends a match invite", assertSucceeds(addDoc(collection(db("fr"), "users", "v", "invites"), invite("fr"))));
await check("a stranger cannot send a match invite", assertFails(addDoc(collection(db("st"), "users", "v", "invites"), invite("st"))));
await check("an invite cannot carry a huge name", assertFails(addDoc(collection(db("fr"), "users", "v", "invites"), { ...invite("fr"), fromNickname: "x".repeat(100000) })));
{
  const q = db("q");
  await check("a name is claimed together with the account's marker", assertSucceeds(runTransaction(q, async (tx) => {
    tx.set(doc(q, "usernames", "ayse_34"), { uid: "q", name: "Ayşe 34", createdAt: 1 });
    tx.set(doc(q, "usernameOwners", "q"), { key: "ayse_34" });
  })));
  await check("a second name cannot be claimed on the side", assertFails(setDoc(doc(q, "usernames", "admin"), { uid: "q", name: "admin", createdAt: 1 })));
  await check("a rename moves the marker and releases the old name", assertSucceeds(runTransaction(q, async (tx) => {
    tx.set(doc(q, "usernames", "ayse_35"), { uid: "q", name: "Ayşe 35", createdAt: 2 });
    tx.delete(doc(q, "usernames", "ayse_34"));
    tx.set(doc(q, "usernameOwners", "q"), { key: "ayse_35" });
  })));
  await check("the marker cannot move while the old name is kept", assertFails(runTransaction(q, async (tx) => {
    tx.set(doc(q, "usernames", "ayse_36"), { uid: "q", name: "Ayşe 36", createdAt: 3 });
    tx.set(doc(q, "usernameOwners", "q"), { key: "ayse_36" });
  })));
  await check("deleting the account releases the name and the marker together", assertSucceeds(runTransaction(q, async (tx) => {
    tx.delete(doc(q, "usernames", "ayse_35"));
    tx.delete(doc(q, "usernameOwners", "q"));
  })));
}
{
  const fc = db("fc");
  await check("a friend code is created with the profile", assertSucceeds(runTransaction(fc, async (tx) => {
    tx.set(doc(fc, "friendCodes", "555555"), { uid: "fc" });
    tx.set(doc(fc, "users", "fc"), { nickname: "Fc", friendCode: "555555", createdAt: 1 }, { merge: true });
  })));
  await check("a second friend code cannot be claimed", assertFails(setDoc(doc(fc, "friendCodes", "666666"), { uid: "fc" })));
  await check("the friend code on the profile cannot be changed", assertFails(updateDoc(doc(fc, "users", "fc"), { friendCode: "777777" })));
  await check("the owner deletes their friend code", assertSucceeds(deleteDoc(doc(fc, "friendCodes", "555555"))));
}

// ---- account deletion
await check("an account files its deletion request", assertSucceeds(setDoc(doc(db("del"), "deletionRequests", "del"), { requestedAt: serverTimestamp(), platform: "android" })));
await check("nobody files a deletion request for someone else", assertFails(setDoc(doc(db("del"), "deletionRequests", "other"), { requestedAt: serverTimestamp() })));
await seed(["users", "del", "private", "pendingRewards"], { pending: [] });
await check("the owner deletes their reward queue", assertSucceeds(deleteDoc(doc(db("del"), "users", "del", "private", "pendingRewards"))));

// The date of birth bound to a Google account (AccountAgeSync): saved once, locked until the player is 18.
{
  const Y = new Date().getUTCFullYear();
  const ageDoc = (u) => doc(linked(u), "users", u, "private", "age");
  await check("the owner saves their date of birth", assertSucceeds(setDoc(ageDoc("age1"), { birthYear: Y - 10, birthMonth: 6, birthDay: 15, savedAt: serverTimestamp() })));
  await check("a year-only answer is saved too", assertSucceeds(setDoc(ageDoc("age6"), { birthYear: Y - 10, savedAt: serverTimestamp() })));
  await check("a month without a day is refused", assertFails(setDoc(ageDoc("age7"), { birthYear: Y - 10, birthMonth: 6, savedAt: serverTimestamp() })));
  await check("an impossible month is refused", assertFails(setDoc(ageDoc("age8"), { birthYear: Y - 10, birthMonth: 13, birthDay: 1, savedAt: serverTimestamp() })));
  await check("the owner reads their date of birth", assertSucceeds(getDoc(ageDoc("age1"))));
  await check("nobody else reads a date of birth", assertFails(getDoc(doc(linked("age2"), "users", "age1", "private", "age"))));
  await check("a child's year cannot be rewritten older", assertFails(setDoc(ageDoc("age1"), { birthYear: Y - 30, savedAt: serverTimestamp() })));
  await check("nothing but the year is kept", assertFails(setDoc(ageDoc("age3"), { birthYear: Y - 20, savedAt: serverTimestamp(), email: "x@y.z" })));
  await check("an impossible year is refused", assertFails(setDoc(ageDoc("age4"), { birthYear: Y + 1, savedAt: serverTimestamp() })));
  await seed(["users", "age5", "private", "age"], { birthYear: Y - 25, savedAt: 1 });
  await check("an adult's year can be corrected", assertSucceeds(setDoc(ageDoc("age5"), { birthYear: Y - 26, savedAt: serverTimestamp() })));
  await check("the owner deletes their date of birth with the account", assertSucceeds(deleteDoc(ageDoc("age1"))));
}

// Reporting a player (PlayerReporter): one report per pair, read only by the reviewer, never rewritten.
const preport = (by, about, extra = {}) => ({ reporterUid: by, reportedUid: about, nickname: "Kaba", reason: "NAME", context: "league", createdAt: serverTimestamp(), ...extra });
await check("a player reports another player", assertSucceeds(setDoc(doc(db("pr1"), "playerReports", "bad1__pr1"), preport("pr1", "bad1"))));
await check("a report cannot be filed under someone else's name", assertFails(setDoc(doc(db("pr2"), "playerReports", "bad1__pr3"), preport("pr3", "bad1"))));
await check("nobody reports themselves", assertFails(setDoc(doc(db("pr4"), "playerReports", "pr4__pr4"), preport("pr4", "pr4"))));
await check("a report's reason is one of the four", assertFails(setDoc(doc(db("pr5"), "playerReports", "bad1__pr5"), preport("pr5", "bad1", { reason: "SPAM" }))));
await check("a filed report is not rewritten", assertFails(setDoc(doc(db("pr1"), "playerReports", "bad1__pr1"), preport("pr1", "bad1", { reason: "OTHER" }))));
await check("the reviewer reads reports", assertSucceeds(getDoc(doc(reviewer(), "playerReports", "bad1__pr1"))));

// The developer panel's own collections: commands, audit log, roll-ups, announcement, planned XP events, and a reviewer's name reset.
await seed(["users", "nm1"], { nickname: "Kaba", level: 3 });
await check("the reviewer puts a neutral name on an account", assertSucceeds(updateDoc(doc(reviewer(), "users", "nm1"), { nickname: "Oyuncu1234", username: "Oyuncu1234", nameResetAt: 5 })));
await check("the reviewer cannot touch anything else on an account", assertFails(updateDoc(doc(reviewer(), "users", "nm1"), { level: 99 })));
await check("a stranger cannot rename an account", assertFails(updateDoc(doc(db("nm2"), "users", "nm1"), { nickname: "x" })));
await check("the reviewer asks for a gift", assertSucceeds(setDoc(doc(reviewer(), "adminCommands", "c1"), { type: "grant", uid: "nm1", gold: 100, xp: 0, note: "n", by: "r", createdAt: serverTimestamp() })));
await check("an unknown command type is refused", assertFails(setDoc(doc(reviewer(), "adminCommands", "c2"), { type: "wipe", createdAt: serverTimestamp() })));
await check("a player cannot queue a command", assertFails(setDoc(doc(db("nm2"), "adminCommands", "c3"), { type: "grant", uid: "nm2", gold: 9999, xp: 0, note: "n", by: "x", createdAt: serverTimestamp() })));
await check("a player cannot read the commands", assertFails(getDoc(doc(db("nm2"), "adminCommands", "c1"))));
await check("the reviewer writes an audit line", assertSucceeds(setDoc(doc(reviewer(), "adminAudit", "a1"), { action: "lock", target: "nm1", detail: "", by: "r", at: serverTimestamp() })));
await check("the audit log is not rewritten", assertFails(setDoc(doc(reviewer(), "adminAudit", "a1"), { action: "lock", target: "nm1", detail: "x", by: "r", at: serverTimestamp() })));
await check("the audit log is not erased", assertFails(deleteDoc(doc(reviewer(), "adminAudit", "a1"))));
await seed(["adminSummary", "2026-10-27"], { day: "2026-10-27", players: 5, final: true });
await check("the reviewer reads a roll-up", assertSucceeds(getDoc(doc(reviewer(), "adminSummary", "2026-10-27"))));
await check("a player cannot read a roll-up", assertFails(getDoc(doc(db("nm2"), "adminSummary", "2026-10-27"))));
await check("nobody writes a roll-up from the app", assertFails(setDoc(doc(reviewer(), "adminSummary", "2026-10-28"), { day: "2026-10-28", players: 1, final: true })));
await check("the reviewer sets the announcement", assertSucceeds(setDoc(doc(reviewer(), "config", "announcement"), { active: true, id: "1", texts: { tr: { title: "a", body: "b" } } })));
await check("the reviewer switches an ad placement off", assertSucceeds(setDoc(doc(reviewer(), "config", "ads"), { off: ["result_xp_x2"], interstitialPerHour: 4 })));
await check("a player reads the ad switches", assertSucceeds(getDoc(doc(db("nm2"), "config", "ads"))));
await check("a player cannot change the ad switches", assertFails(setDoc(doc(db("nm2"), "config", "ads"), { off: [] })));
await check("a player reads the announcement", assertSucceeds(getDoc(doc(db("nm2"), "config", "announcement"))));
await check("a player cannot set the announcement", assertFails(setDoc(doc(db("nm2"), "config", "announcement"), { active: true })));
await check("the reviewer switches maintenance on", assertSucceeds(setDoc(doc(reviewer(), "config", "maintenance"), { on: true, untilMillis: 0 })));
await check("a signed-out phone reads maintenance mode", assertSucceeds(getDoc(doc(env.unauthenticatedContext().firestore(), "config", "maintenance"))));
await check("a player cannot switch maintenance off", assertFails(setDoc(doc(db("nm2"), "config", "maintenance"), { on: false })));
await check("a fresh install files its own new-player marker", assertSucceeds(setDoc(doc(db("np1"), "newPlayers", "np1"), { at: serverTimestamp(), uid: "np1", lang: "tr", v: 12 })));
await check("a marker cannot be filed for somebody else", assertFails(setDoc(doc(db("np2"), "newPlayers", "other"), { at: serverTimestamp(), uid: "other", lang: "tr", v: 12 })));
await check("a marker cannot be rewritten", assertFails(setDoc(doc(db("np1"), "newPlayers", "np1"), { at: serverTimestamp(), uid: "np1", lang: "en", v: 13 })));
await check("a marker cannot carry extra fields", assertFails(setDoc(doc(db("np3"), "newPlayers", "np3"), { at: serverTimestamp(), uid: "np3", lang: "tr", v: 12, name: "x" })));
await check("only the developer reads the markers", assertSucceeds(getDocs(collection(reviewer(), "newPlayers"))));
await check("a player cannot read the markers", assertFails(getDoc(doc(db("np1"), "newPlayers", "np1"))));
await check("the reviewer publishes the open codes' count", assertSucceeds(setDoc(doc(reviewer(), "config", "coupons"), { live: [{ id: 1, e: 0 }], updatedAt: 1 })));
await check("a player reads how many codes are open", assertSucceeds(getDoc(doc(db("nm2"), "config", "coupons"))));
await check("a player cannot change how many codes are open", assertFails(setDoc(doc(db("nm2"), "config", "coupons"), { live: [] })));
await check("the reviewer plans an XP event", assertSucceeds(setDoc(doc(reviewer(), "xpEventPlans", "p1"), { startAtMillis: 1, durationHours: 24, multiplier: 2 })));
await check("a player cannot plan an XP event", assertFails(setDoc(doc(db("nm2"), "xpEventPlans", "p2"), { startAtMillis: 1, durationHours: 24, multiplier: 10 })));

// The panel's coupons, the push command's new fields, an audit line that travels with its change, and what the panel reads.
const redeem = (uid, code, used) => {
  const d = db(uid);
  const b = writeBatch(d);
  b.set(doc(d, "coupons", code, "redemptions", uid), { redeemedAt: 5 });
  b.update(doc(d, "coupons", code), { usedCount: used });
  return b.commit();
};
const couponData = (extra = {}) => ({ gold: 100, xp: 0, chestSilver: 0, chestGold: 0, chestRare: 0, maxUses: 2, usedCount: 0, expiresAt: 0, createdAt: 1, ...extra });
await seed(["coupons", "OPEN1234"], couponData());
await seed(["coupons", "OLD12345"], couponData({ expiresAt: 1 }));
await check("a player redeems an open code", assertSucceeds(redeem("cp1", "OPEN1234", 1)));
await check("the same player cannot redeem it twice", assertFails(redeem("cp1", "OPEN1234", 2)));
await check("another player takes the last use", assertSucceeds(redeem("cp2", "OPEN1234", 2)));
await check("a code that is used up refuses the next player", assertFails(redeem("cp3", "OPEN1234", 3)));
await check("an expired code refuses a redemption", assertFails(redeem("cp4", "OLD12345", 1)));
await check("a player cannot make a code", assertFails(setDoc(doc(db("cp5"), "coupons", "FREE9999"), couponData({ gold: 99999 }))));
await check("a player cannot close a code", assertFails(updateDoc(doc(db("cp5"), "coupons", "OPEN1234"), { expiresAt: 1 })));
await check("the reviewer makes a code", assertSucceeds(setDoc(doc(reviewer(), "coupons", "NEW12345"), couponData({ source: "Düello · 7 Kas" }))));
await check("the reviewer lists the codes", assertSucceeds(getDocs(collection(reviewer(), "coupons"))));
await check("a player cannot list the codes", assertFails(getDocs(collection(db("cp5"), "coupons"))));
// wiping a code: the reviewer clears its redemptions and the code; nobody else may, and a redemption is never edited
await seed(["coupons", "WIPE1234"], couponData({ usedCount: 1 }));
await seed(["coupons", "WIPE1234", "redemptions", "wp1"], { redeemedAt: 5 });
await check("a player cannot delete a redemption", assertFails(deleteDoc(doc(db("wp1"), "coupons", "WIPE1234", "redemptions", "wp1"))));
await check("a player cannot delete a code", assertFails(deleteDoc(doc(db("wp1"), "coupons", "WIPE1234"))));
await check("the reviewer cannot edit a redemption", assertFails(updateDoc(doc(reviewer(), "coupons", "WIPE1234", "redemptions", "wp1"), { redeemedAt: 9 })));
await check("the reviewer deletes a redemption", assertSucceeds(deleteDoc(doc(reviewer(), "coupons", "WIPE1234", "redemptions", "wp1"))));
await check("the reviewer deletes the code", assertSucceeds(deleteDoc(doc(reviewer(), "coupons", "WIPE1234"))));

// a change and its audit line are one batch: both land, or neither
const auditLine = (extra = {}) => ({ action: "coupon-close", target: "NEW12345", detail: "x", by: "r", at: serverTimestamp(), ...extra });
const closeWithAudit = (line) => {
  const d = reviewer();
  const b = writeBatch(d);
  b.update(doc(d, "coupons", "NEW12345"), { expiresAt: 1 });
  b.set(doc(collection(d, "adminAudit")), line);
  return b.commit();
};
await check("a change goes through with its audit line in the same batch", assertSucceeds(closeWithAudit(auditLine())));
await seed(["coupons", "KEEP1234"], couponData());
await check("a change is refused whole when its audit line is wrong", (async () => {
  const d = reviewer();
  const b = writeBatch(d);
  b.update(doc(d, "coupons", "KEEP1234"), { expiresAt: 1 });
  b.set(doc(collection(d, "adminAudit")), auditLine({ secret: "x" }));
  await assertFails(b.commit());
  let left;
  await env.withSecurityRulesDisabled(async (c) => { left = await getDoc(doc(c.firestore(), "coupons", "KEEP1234")); });
  if (left.data().expiresAt !== 0) throw new Error("the change was applied without its audit line");
})());
await check("a player cannot write an audit line", assertFails(setDoc(doc(collection(db("cp5"), "adminAudit")), auditLine())));
await check("an audit line needs the server's time", assertFails(setDoc(doc(collection(reviewer(), "adminAudit")), auditLine({ at: 5 }))));

// the push command: texts per language, an audience, a time to wait for, a test to one device
const push = (extra = {}) => ({ type: "broadcast", title: "Merhaba", body: "Yeni etkinlik", by: "r", createdAt: serverTimestamp(), ...extra });
await check("the reviewer queues a push with texts, audience, fallback and a time", assertSucceeds(setDoc(doc(reviewer(), "adminCommands", "p1"), push({
  texts: { en: { title: "Hello", body: "New event" } }, audience: "lapsed", fallback: false, sendAtMillis: 123,
}))));
await check("the reviewer queues a test to one device", assertSucceeds(setDoc(doc(reviewer(), "adminCommands", "p2"), push({ type: "test", uid: "rev" }))));
await check("an audience outside the two is refused", assertFails(setDoc(doc(reviewer(), "adminCommands", "p3"), push({ audience: "everyone" }))));
await check("a push cannot carry a key the job does not know", assertFails(setDoc(doc(reviewer(), "adminCommands", "p4"), push({ target: "all" }))));
await check("a push cannot carry more than four languages", assertFails(setDoc(doc(reviewer(), "adminCommands", "p5"), push({ texts: { a: {}, b: {}, c: {}, d: {}, e: {} } }))));
await check("the time to wait for is a number", assertFails(setDoc(doc(reviewer(), "adminCommands", "p6"), push({ sendAtMillis: "tomorrow" }))));
await check("the fallback is a yes or no", assertFails(setDoc(doc(reviewer(), "adminCommands", "p7"), push({ fallback: "yes" }))));
await check("a player cannot queue a push", assertFails(setDoc(doc(db("cp5"), "adminCommands", "p8"), push())));

// drawings friends send from the studio's friend link
const friendDrawing = (uid, extra = {}) => ({ uid, word: "tavus kuşu", author: "Ayşe", strokesJson: "[[0.1,0.1,0.2,0.2]]", seconds: 30, createdAt: 1700000000000, ...extra });
await check("a friend sends a drawing", assertSucceeds(setDoc(doc(db("fr1"), "friendDrawings", "f1"), friendDrawing("fr1"))));
await check("a drawing is sent under the sender's own uid", assertFails(setDoc(doc(db("fr1"), "friendDrawings", "f2"), friendDrawing("someone"))));
await check("a drawing cannot carry other keys", assertFails(setDoc(doc(db("fr1"), "friendDrawings", "f3"), friendDrawing("fr1", { admin: true }))));
await check("a drawing needs a word", assertFails(setDoc(doc(db("fr1"), "friendDrawings", "f4"), friendDrawing("fr1", { word: "" }))));
await check("a drawing has a size limit", assertFails(setDoc(doc(db("fr1"), "friendDrawings", "f5"), friendDrawing("fr1", { strokesJson: "x".repeat(150000) }))));
await check("a friend cannot read the sent drawings", assertFails(getDoc(doc(db("fr1"), "friendDrawings", "f1"))));
await check("the reviewer reads the sent drawings", assertSucceeds(getDocs(collection(reviewer(), "friendDrawings"))));
await check("the reviewer marks a drawing seen", assertSucceeds(updateDoc(doc(reviewer(), "friendDrawings", "f1"), { seenAtMillis: 5 })));
await check("the reviewer cannot change a drawing", assertFails(updateDoc(doc(reviewer(), "friendDrawings", "f1"), { word: "x" })));
await check("a friend cannot delete a sent drawing", assertFails(deleteDoc(doc(db("fr1"), "friendDrawings", "f1"))));
await check("the reviewer deletes a drawing", assertSucceeds(deleteDoc(doc(reviewer(), "friendDrawings", "f1"))));

// the assistant's saved answers, the roll-up's lists of players, a player's cloud save, feedback
const answer = (extra = {}) => ({ title: "Etkinlik planı", text: "metin", at: 1700000000000, model: "google/x", ...extra });
await check("the reviewer saves an answer", assertSucceeds(setDoc(doc(reviewer(), "adminAssistantHistory", "1700000000000"), answer())));
await check("a saved answer cannot carry other keys", assertFails(setDoc(doc(reviewer(), "adminAssistantHistory", "2"), answer({ secret: "x" }))));
await check("a saved answer has a size limit", assertFails(setDoc(doc(reviewer(), "adminAssistantHistory", "3"), answer({ text: "x".repeat(30001) }))));
await check("a player cannot read the saved answers", assertFails(getDoc(doc(db("cp5"), "adminAssistantHistory", "1700000000000"))));
await check("the reviewer reads the saved answers back", assertSucceeds(getDocs(collection(reviewer(), "adminAssistantHistory"))));
await check("the reviewer removes a saved answer", assertSucceeds(deleteDoc(doc(reviewer(), "adminAssistantHistory", "1700000000000"))));
await check("the reviewer teaches the assistant a note", assertSucceeds(setDoc(doc(reviewer(), "adminAiMemory", "1700000000001"), { text: "Seslendirme kısa olsun", at: 1700000000001 })));
await check("a memory note cannot carry other keys", assertFails(setDoc(doc(reviewer(), "adminAiMemory", "m2"), { text: "x", at: 1, other: 1 })));
await check("a memory note has a size limit", assertFails(setDoc(doc(reviewer(), "adminAiMemory", "m3"), { text: "x".repeat(601), at: 1 })));
await check("a player cannot read the memory notes", assertFails(getDoc(doc(db("cp5"), "adminAiMemory", "1700000000001"))));
await check("the reviewer removes a memory note", assertSucceeds(deleteDoc(doc(reviewer(), "adminAiMemory", "1700000000001"))));
await seed(["adminSummaryUids", "2026-10-27"], { uids: ["a"], newUids: ["a"] });
await check("the reviewer reads who was new on a day", assertSucceeds(getDoc(doc(reviewer(), "adminSummaryUids", "2026-10-27"))));
await check("a player cannot read who was active", assertFails(getDoc(doc(db("cp5"), "adminSummaryUids", "2026-10-27"))));
await check("nobody writes the lists of players from the app", assertFails(setDoc(doc(reviewer(), "adminSummaryUids", "2026-10-28"), { uids: [], newUids: [] })));
await check("the reviewer reads another player's cloud save (the player card)", assertSucceeds(getDoc(doc(reviewer(), "users", "g", "backup", "state"))));
await check("another player cannot read someone's cloud save", assertFails(getDoc(doc(db("g2"), "users", "g", "backup", "state"))));
await check("the owner still reads their own cloud save", assertSucceeds(getDoc(doc(db("g"), "users", "g", "backup", "state"))));
await check("the reviewer cannot write someone's cloud save", assertFails(setDoc(doc(reviewer(), "users", "g", "backup", "state"), { goldBalance: 9, lifetimeXp: 9, sealedAt: serverTimestamp() })));
await seed(["bugReports", "bg1"], { uid: "bu1", category: "COMPLAINT", description: "d", submittedAt: 1 });
await seed(["bugReports", "bg2"], { uid: "bu1", category: "COMPLAINT", description: "d", submittedAt: 2 });
await check("the reviewer marks a report seen", assertSucceeds(updateDoc(doc(reviewer(), "bugReports", "bg1"), { seenAtMillis: 5 })));
await check("the reviewer deletes reports together with the audit line", (async () => {
  const d = reviewer();
  const b = writeBatch(d);
  b.delete(doc(d, "bugReports", "bg1"));
  b.delete(doc(d, "bugReports", "bg2"));
  b.set(doc(collection(d, "adminAudit")), auditLine({ action: "feedback-delete", target: "bugReports" }));
  await assertSucceeds(b.commit());
})());
await check("a player cannot mark a report seen", assertFails(updateDoc(doc(db("bu2"), "bugReports", "bg3"), { seenAtMillis: 5 })));

// ---- "Bil Bakalım" links and what came of them
{
  const HASH = "a".repeat(64), now = Date.now();
  const link = (owner, extra = {}) => ({ ownerUid: owner, ownerName: "Ayşe", lang: "tr", salt: "s3cr3tsalt", hash: HASH, pattern: "4 3", first: "K", strokesJson: '[[{"x":1,"y":2}]]', seconds: 7, createdAt: now, expiresAt: now + 30 * 864e5, ...extra });
  const L = "AbCdEf1234";
  const qDay = Math.floor((Date.now() + 3 * 3600e3) / 864e5);
  // a link and its line in the day's quota, one batch (what the apps write)
  const make = (uid, id, data, count, quota = {}) => { const d = db(uid), b = writeBatch(d); b.set(doc(d, "guessLinks", id), data); b.set(doc(d, "guessQuota", uid), { day: qDay, count, last: id, ...quota }); return b.commit(); };
  await check("a link is created by its owner, with its line in the day's quota", assertSucceeds(make("go", L, link("go"), 1)));
  await check("a link cannot be made without the quota line", assertFails(setDoc(doc(db("go"), "guessLinks", "AbCdEf1230"), link("go"))));
  await check("the quota cannot be skipped ahead or held back", assertFails(make("go", "AbCdEf1231", link("go"), 1)));
  await check("the second link of the day is number two", assertSucceeds(make("go", "AbCdEf1231", link("go"), 2)));
  await check("the quota cannot be written without a new link", assertFails(setDoc(doc(db("go"), "guessQuota", "go"), { day: qDay, count: 3, last: L })));
  await check("the quota cannot be dated another day", assertFails(make("go", "AbCdEf1232", link("go"), 1, { day: qDay + 1 })));
  await seed(["guessQuota", "full"], { day: qDay, count: 20, last: "AbCdEf0000" });
  await check("the twenty-first link of the day is refused", assertFails(make("full", "AbCdEf1233", link("full"), 21)));
  await seed(["guessQuota", "old"], { day: qDay - 1, count: 20, last: "AbCdEf0000" });
  await check("a new day starts the count again at one", assertSucceeds(make("old", "AbCdEf1234x".slice(0, 9) + "Z", link("old"), 1)));
  await check("a link cannot be created in somebody else's name", assertFails(make("evil", "AbCdEf1235", link("go"), 1)));
  await check("a link id has to be ten letters and digits", assertFails(make("n1", "short", link("n1"), 1)));
  await check("a link cannot carry the word in clear", assertFails(make("n2", "AbCdEf1236", { ...link("n2"), word: "kara kedi" }, 1)));
  await check("a link cannot be kept for a year", assertFails(make("n3", "AbCdEf1237", link("n3", { expiresAt: now + 365 * 864e5 }), 1)));
  await check("a link cannot hold a huge drawing", assertFails(make("n4", "AbCdEf1238", link("n4", { strokesJson: "x".repeat(200000) }), 1)));
  await check("a link cannot have a hash of the wrong size", assertFails(make("n5", "AbCdEf1239", link("n5", { hash: "abc" }), 1)));
  await check("anyone signed in opens a link by its id", assertSucceeds(getDoc(doc(guest("visitor"), "guessLinks", L))));
  await check("a signed-out visitor cannot open it", assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), "guessLinks", L))));
  await check("nobody lists everybody's links", assertFails(getDocs(collection(guest("visitor"), "guessLinks"))));
  await check("the owner lists their own links", assertSucceeds(getDocs(query(collection(db("go"), "guessLinks"), where("ownerUid", "==", "go")))));
  await check("a link is never edited", assertFails(updateDoc(doc(db("go"), "guessLinks", L), { seconds: 1 })));
  await seed(["guessLinks", "OldLink0001"], link("go", { createdAt: now - 40 * 864e5, expiresAt: now - 10 * 864e5 }));
  await check("an expired link is gone for visitors", assertFails(getDoc(doc(guest("visitor"), "guessLinks", "OldLink0001"))));
  await check("only the owner deletes a link", assertFails(deleteDoc(doc(db("evil"), "guessLinks", L))));

  const entry = (from, extra = {}) => ({ linkId: L, fromUid: from, fromName: "Mehmet", solved: true, attempts: 2, at: now, ...extra });
  await check("a visitor leaves the result in the owner's inbox", assertSucceeds(setDoc(doc(guest("visitor"), "users", "go", "guessInbox", L + "_visitor"), entry("visitor"))));
  await check("a visitor leaves only one result per link", assertFails(setDoc(doc(guest("visitor"), "users", "go", "guessInbox", L + "_visitor"), entry("visitor", { attempts: 1 }))));
  await check("a result must be named after the link and the visitor", assertFails(setDoc(doc(guest("v2"), "users", "go", "guessInbox", "whatever"), entry("v2"))));
  await check("a result cannot be left in the name of another visitor", assertFails(setDoc(doc(guest("v2"), "users", "go", "guessInbox", L + "_v3"), entry("v3"))));
  await check("a result for a link the owner does not own is refused", assertFails(setDoc(doc(guest("v2"), "users", "other", "guessInbox", L + "_v2"), entry("v2"))));
  await check("a result cannot claim more than three tries", assertFails(setDoc(doc(guest("v2"), "users", "go", "guessInbox", L + "_v2"), entry("v2", { attempts: 9 }))));
  await check("the owner cannot send results to themselves", assertFails(setDoc(doc(db("go"), "users", "go", "guessInbox", L + "_go"), entry("go"))));
  await seed(["users", "go", "blockedUsers", "pest"], { at: 1 });
  await check("a blocked visitor leaves nothing", assertFails(setDoc(doc(guest("pest"), "users", "go", "guessInbox", L + "_pest"), entry("pest"))));
  await check("the owner reads their inbox", assertSucceeds(getDocs(collection(db("go"), "users", "go", "guessInbox"))));
  await check("nobody else reads it", assertFails(getDocs(collection(db("evil"), "users", "go", "guessInbox"))));
  await check("the owner clears an entry", assertSucceeds(deleteDoc(doc(db("go"), "users", "go", "guessInbox", L + "_visitor"))));
  await check("the owner deletes their link", assertSucceeds(deleteDoc(doc(db("go"), "guessLinks", L))));
}

// ---- friend streaks
{
  const today = Math.floor((Date.now() + 3 * 3600e3) / 864e5);
  const A = "sa", B = "sb", P = "sa_sb";
  await seed(["users", A, "friends", B], { nickname: "B", addedAt: 1 });
  await seed(["users", B, "friends", A], { nickname: "A", addedAt: 1 });
  const base = { uids: [A, B], count: 1, best: 1, run: 1, lastDay: today, pendingDay: -1, repairs: 0, updatedAt: 1 };
  await check("friends start a streak", assertSucceeds(setDoc(doc(db(A), "friendStreaks", P), base)));
  await check("a stranger cannot start one between others", assertFails(setDoc(doc(db("zz"), "friendStreaks", "sc_sd"), { ...base, uids: ["sc", "sd"] })));
  await seed(["users", "sc", "friends", "sd"], { nickname: "D", addedAt: 1 });
  await check("both must have each other as friends", assertFails(setDoc(doc(db("sc"), "friendStreaks", "sc_sd"), { ...base, uids: ["sc", "sd"] })));
  await check("a pair id must be the sorted uids", assertFails(setDoc(doc(db(B), "friendStreaks", "sb_sa"), { ...base, uids: [B, A] })));
  await check("a streak cannot start already long", assertFails(setDoc(doc(db(A), "friendStreaks", "sa_sb2"), { ...base, count: 50, best: 50 })));
  await check("the pair reads it", assertSucceeds(getDoc(doc(db(B), "friendStreaks", P))));
  await check("a stranger cannot read it", assertFails(getDoc(doc(db("zz"), "friendStreaks", P))));
  await check("a player lists their streaks", assertSucceeds(getDocs(query(collection(db(A), "friendStreaks"), where("uids", "array-contains", A)))));
  await check("a player cannot list somebody else's", assertFails(getDocs(query(collection(db("zz"), "friendStreaks"), where("uids", "array-contains", A)))));
  await check("the same day is not counted twice", assertFails(updateDoc(doc(db(B), "friendStreaks", P), { count: 2, best: 2, updatedAt: 2 })));

  // yesterday's streak carries on today
  await seed(["friendStreaks", P], { ...base, count: 5, best: 5, lastDay: today - 1 });
  await check("an alive streak grows by one", assertSucceeds(updateDoc(doc(db(B), "friendStreaks", P), { count: 6, best: 6, lastDay: today, updatedAt: 2 })));
  await seed(["friendStreaks", P], { ...base, count: 5, best: 5, lastDay: today - 1 });
  await check("a streak cannot jump by two", assertFails(updateDoc(doc(db(B), "friendStreaks", P), { count: 7, best: 7, lastDay: today, updatedAt: 2 })));
  await check("a streak cannot be written into the future", assertFails(updateDoc(doc(db(B), "friendStreaks", P), { count: 6, best: 6, lastDay: today + 1, updatedAt: 2 })));
  await check("a stranger cannot touch it", assertFails(updateDoc(doc(db("zz"), "friendStreaks", P), { count: 6, best: 6, lastDay: today, updatedAt: 2 })));
  await check("the pair cannot be changed", assertFails(updateDoc(doc(db(B), "friendStreaks", P), { uids: [B, "zz"], count: 6, best: 6, lastDay: today, updatedAt: 2 })));

  // missed one day: mended once, by either of them
  await seed(["friendStreaks", P], { ...base, count: 9, best: 9, lastDay: today - 2 });
  await check("a broken streak cannot grow without mending", assertFails(updateDoc(doc(db(B), "friendStreaks", P), { count: 10, best: 10, lastDay: today, updatedAt: 2 })));
  await check("a mend must name who watched the ad", assertFails(updateDoc(doc(db(B), "friendStreaks", P), { lastDay: today - 1, repairs: 1, updatedAt: 2 })));
  await check("a friend mends the streak (the missed day is covered)", assertSucceeds(updateDoc(doc(db(B), "friendStreaks", P), { lastDay: today - 1, repairs: 1, repairedBy: B, updatedAt: 2 })));
  await check("and the next duel carries it on", assertSucceeds(updateDoc(doc(db(A), "friendStreaks", P), { count: 10, best: 10, lastDay: today, updatedAt: 3 })));
  await seed(["friendStreaks", P], { ...base, count: 9, best: 9, lastDay: today - 2 });
  await check("a mend and a duel played meanwhile count together", assertSucceeds(updateDoc(doc(db(A), "friendStreaks", P), { count: 10, best: 10, lastDay: today, pendingDay: -1, repairs: 1, repairedBy: A, updatedAt: 3 })));
  await seed(["friendStreaks", P], { ...base, count: 9, best: 9, lastDay: today - 1 });
  await check("an alive streak cannot be 'mended' for free", assertFails(updateDoc(doc(db(A), "friendStreaks", P), { repairs: 1, repairedBy: A, updatedAt: 3 })));
  await seed(["friendStreaks", P], { ...base, count: 9, best: 9, lastDay: today - 2 });
  await check("a duel played while mendable is kept for the mend", assertSucceeds(updateDoc(doc(db(A), "friendStreaks", P), { pendingDay: today, updatedAt: 3 })));

  // missed longer: starts again as a new run
  await seed(["friendStreaks", P], { ...base, count: 9, best: 9, lastDay: today - 5 });
  await check("a lost streak starts again at one, as a new run", assertSucceeds(updateDoc(doc(db(A), "friendStreaks", P), { count: 1, lastDay: today, run: 2, pendingDay: -1, updatedAt: 3 })));
  await seed(["friendStreaks", P], { ...base, count: 1, best: 1, lastDay: today - 4 });
  await check("a lost streak of one starts again at two when a duel was kept", assertSucceeds(updateDoc(doc(db(A), "friendStreaks", P), { count: 2, best: 2, lastDay: today, run: 2, pendingDay: -1, updatedAt: 3 })));
  await seed(["friendStreaks", P], { ...base, count: 1, best: 1, lastDay: today - 4 });
  await check("a new run cannot open higher than two", assertFails(updateDoc(doc(db(A), "friendStreaks", P), { count: 3, best: 3, lastDay: today, run: 2, updatedAt: 3 })));
  await check("a lost streak cannot grow as the same run", assertFails(updateDoc(doc(db(A), "friendStreaks", P), { count: 2, best: 2, lastDay: today, updatedAt: 3 })));
  await seed(["friendStreaks", P], { ...base, count: 9, best: 9, lastDay: today - 1 });
  await check("an alive streak cannot be reset", assertFails(updateDoc(doc(db(A), "friendStreaks", P), { count: 1, lastDay: today, run: 2, updatedAt: 3 })));
  await check("either of them ends it with the friendship", assertSucceeds(deleteDoc(doc(db(B), "friendStreaks", P))));
}

// ---- gifts between friends
{
  const S = "gs", R = "gr";
  const day = (() => { const t = new Date(Date.now() + 3 * 3600e3); return String(t.getUTCFullYear() * 10000 + (t.getUTCMonth() + 1) * 100 + t.getUTCDate()); })();
  const old = Date.now() - 10 * 86400e3;
  await seed(["users", S], { nickname: "Sender", level: 12, joinedAt: old, giftsOk: true });
  await seed(["users", R], { nickname: "Recip", level: 3, giftsOk: true });
  await seed(["users", R, "friends", S], { nickname: "Sender", addedAt: Date.now() - 3 * 86400e3 });
  await seed(["users", S, "friends", R], { nickname: "Recip", addedAt: Date.now() - 3 * 86400e3 });
  const gift = (o = {}) => ({ fromUid: S, fromName: "Sender", kind: "gold", itemId: "", qty: 1, cost: 500, gold: 450, at: serverTimestamp(), ...o });
  const id = (n) => String(n).padStart(20, "a");
  // One send = the gift plus its three counters, in one batch (what GiftRepositoryImpl does).
  const send = async (who, gid, recipient, o = {}, counters = {}) => {
    const d = who.firestore ? who : who;
    const g = gift(o);
    const b = writeBatch(d);
    b.set(doc(d, "users", recipient, "giftInbox", gid), g);
    const sd = counters.sd === undefined ? { gold: counters.sdGold ?? g.cost, count: counters.sdCount ?? 1, lastGift: gid, lastTo: recipient } : counters.sd;
    const pd = { gold: counters.pdGold ?? g.cost, lastGift: gid };
    const rd = { gold: counters.rdGold ?? g.cost, lastGift: gid };
    b.set(doc(d, "users", S, "giftStats", day), sd);
    b.set(doc(d, "users", S, "giftStats", day + "_" + recipient), pd);
    b.set(doc(d, "users", recipient, "giftStats", "in_" + day), rd);
    return b.commit();
  };
  await check("a gold gift to a friend of two days goes through", assertSucceeds(send(linked(S), id(1), R)));
  await check("the recipient reads and removes it", assertSucceeds(getDoc(doc(linked(R), "users", R, "giftInbox", id(1)))));
  await check("the received-today counter is readable by the sender", assertSucceeds(getDoc(doc(linked(S), "users", R, "giftStats", "in_" + day))));
  await check("another player's sent counter is private", assertFails(getDoc(doc(linked(R), "users", S, "giftStats", day))));
  await check("a stranger cannot read someone's inbox", assertFails(getDoc(doc(linked("zz"), "users", R, "giftInbox", id(1)))));
  await check("a gift cannot be edited", assertFails(updateDoc(doc(linked(S), "users", R, "giftInbox", id(1)), { cost: 1000 })));
  await check("a counter cannot be deleted to reset the ceiling", assertFails(deleteDoc(doc(linked(S), "users", S, "giftStats", day))));
  await check("a counter cannot be lowered", assertFails(setDoc(doc(linked(S), "users", S, "giftStats", day), { gold: 0, count: 0, lastGift: id(1), lastTo: R })));
  await check("a second gift to the same friend over the 1100 cap is refused", assertFails(send(linked(S), id(2), R, { cost: 700, gold: 630 }, { sdGold: 1200, sdCount: 2, pdGold: 1200, rdGold: 1200 })));
  await check("a counter that skips the increment is refused", assertFails(send(linked(S), id(3), R, { cost: 400, gold: 360 }, { sdGold: 500, sdCount: 2, pdGold: 900, rdGold: 900 })));
  await check("a second gift within the friend's cap goes through", assertSucceeds(send(linked(S), id(4), R, { cost: 400, gold: 360 }, { sdGold: 900, sdCount: 2, pdGold: 900, rdGold: 900 })));
  await seed(["users", "g3"], { nickname: "Third", giftsOk: true });
  await seed(["users", "g3", "friends", S], { nickname: "Sender", addedAt: Date.now() - 3 * 86400e3 });
  await seed(["users", "g4"], { nickname: "Fourth", giftsOk: true });
  await seed(["users", "g4", "friends", S], { nickname: "Sender", addedAt: Date.now() - 3 * 86400e3 });
  await check("a third gift today goes through", assertSucceeds(send(linked(S), id(5), "g3", { cost: 100, gold: 90 }, { sdGold: 1000, sdCount: 3 })));
  await check("a fourth gift today is refused", assertFails(send(linked(S), id(6), "g4", { cost: 100, gold: 90 }, { sdGold: 1100, sdCount: 4 })));
  // the attacks
  await seed(["users", "fresh"], { nickname: "Fresh", level: 12, joinedAt: Date.now() - 86400e3, giftsOk: true });
  await seed(["users", "low"], { nickname: "Low", level: 5, joinedAt: old, giftsOk: true });
  await seed(["users", "newfriend"], { nickname: "NF", giftsOk: true });
  await seed(["users", "newfriend", "friends", S], { nickname: "Sender", addedAt: Date.now() - 3600e3 });
  await seed(["users", "off"], { nickname: "Off" });
  await seed(["users", "off", "friends", S], { nickname: "Sender", addedAt: Date.now() - 3 * 86400e3 });
  const as = async (who, to, fromFriendAge = 3 * 86400e3) => {
    await seed(["users", to, "friends", who], { nickname: "X", addedAt: Date.now() - fromFriendAge });
  };
  const sendAs = async (who, gid, recipient, o = {}) => {
    const d = linked(who);
    const g = { ...gift({ fromUid: who }), ...o };
    const b = writeBatch(d);
    b.set(doc(d, "users", recipient, "giftInbox", gid), g);
    b.set(doc(d, "users", who, "giftStats", day), { gold: g.cost, count: 1, lastGift: gid, lastTo: recipient });
    b.set(doc(d, "users", who, "giftStats", day + "_" + recipient), { gold: g.cost, lastGift: gid });
    b.set(doc(d, "users", recipient, "giftStats", "in_" + day), { gold: g.cost, lastGift: gid });
    return b.commit();
  };
  await seed(["users", "dst"], { nickname: "Dst", giftsOk: true });
  await as("fresh", "dst"); await as("low", "dst");
  // the sender pays the fee on top: 100 gold arrives for 110, the largest (1000) for 1100
  await seed(["users", "pay1"], { nickname: "P1", level: 12, joinedAt: old, giftsOk: true });
  await seed(["users", "pay2"], { nickname: "P2", level: 12, joinedAt: old, giftsOk: true });
  await seed(["users", "pay3"], { nickname: "P3", level: 12, joinedAt: old, giftsOk: true });
  for (const n of ["1", "2", "3"]) { await seed(["users", "dstp" + n], { nickname: "D" + n, giftsOk: true }); await as("pay" + n, "dstp" + n); }
  await check("100 gold sent for 110 (the sender pays the fee) goes through", assertSucceeds(sendAs("pay1", id(31), "dstp1", { cost: 110, gold: 100 })));
  await check("1000 gold sent for 1100 goes through", assertSucceeds(sendAs("pay2", id(32), "dstp2", { cost: 1100, gold: 1000 })));
  await check("a gold gift whose cost is not the amount plus 10 percent is refused", assertFails(sendAs("pay3", id(33), "dstp3", { cost: 110, gold: 101 })));
  await check("an account under a week old cannot send", assertFails(sendAs("fresh", id(10), "dst")));
  await check("a sender under level 10 cannot send", assertFails(sendAs("low", id(11), "dst")));
  await check("a friendship under two days old cannot carry a gift", assertFails(send(linked(S), id(12), "newfriend")));
  await check("a recipient who has not switched gifts on gets none", assertFails(send(linked(S), id(13), "off")));
  await check("a guest account cannot send", assertFails((async () => { const d = guest(S); const b = writeBatch(d); b.set(doc(d, "users", "dst", "giftInbox", id(14)), gift()); b.set(doc(d, "users", S, "giftStats", day), { gold: 500, count: 1, lastGift: id(14), lastTo: "dst" }); return b.commit(); })()));
  await check("a gift to a non-friend is refused", assertFails(send(linked(S), id(15), "dst")));
  await check("a gift cannot claim a different sender", assertFails(send(linked(S), id(16), R, { fromUid: "other" })));
  await check("a gold gift's payout must match its cost (amount + 10 percent fee, or the older cost - 10 percent)", assertFails(send(linked(S), id(17), "g4", { cost: 100, gold: 100 })));
  await check("a gift over 1100 is refused", assertFails(send(linked(S), id(18), "g4", { cost: 1200, gold: 1090 })));
  await seed(["config", "gifts"], { enabled: false });
  await seed(["users", "k"], { nickname: "K", giftsOk: true });
  await seed(["users", "k", "friends", S], { nickname: "Sender", addedAt: Date.now() - 3 * 86400e3 });
  await check("the kill switch stops every gift", assertFails(send(linked(S), id(19), "k")));
}

// ---- staked duels
{
  const C = "sc", O = "so";
  const day = (() => { const x = new Date(Date.now() + 3 * 3600e3); return String(x.getUTCFullYear() * 10000 + (x.getUTCMonth() + 1) * 100 + x.getUTCDate()); })();
  const old = Date.now() - 10 * 86400e3;
  const ago = (ms) => new Date(Date.now() - ms);
  await seed(["users", C], { nickname: "C", level: 12, joinedAt: old, giftsOk: true });
  await seed(["users", O], { nickname: "O", level: 11, giftsOk: true });
  await seed(["users", "low2"], { nickname: "L", level: 4, giftsOk: true });
  await seed(["users", "banned"], { nickname: "B", level: 20, giftsOk: true, stakeBan: true });
  for (const f of [O, "low2", "banned"]) await seed(["users", f, "friends", C], { nickname: "C", addedAt: Date.now() - 3 * 86400e3 });
  const base = (o = {}) => ({ challengerUid: C, challengerName: "C", opponentUid: O, opponentName: "O", itemsJson: "[]", wordIds: [1, 2, 3, 4, 5, 6, 7, 8, 9, 10],
    challengerScore: 40, challengerCorrectCount: 8, opponentScore: null, opponentCorrectCount: null, status: "AWAITING_OPPONENT", createdAt: 1, completedAt: null,
    seenByChallenger: true, stake: 500, stakeAt: serverTimestamp(), cOpen: true, oOpen: false, ...o });
  const create = async (id, o = {}, opp = O, c = {}) => {
    const d = linked(C); const b = writeBatch(d); const g = base({ opponentUid: opp, ...o });
    b.set(doc(d, "duels", id), g);
    b.set(doc(d, "users", C, "stakeStats", day), { gold: c.gold ?? g.stake, count: c.count ?? 1, lastDuel: id });
    b.set(doc(d, "users", C, "stakeStats", day + "_" + opp), { gold: c.pair ?? g.stake, lastDuel: id });
    return b.commit();
  };
  await check("wagers are open while the developer has not switched them off", assertSucceeds(create("d0")));
  await check("a staked duel to a friend of level 10 goes through", assertSucceeds(create("d1", {}, O, { gold: 1000, count: 2, pair: 1000 })));
  await check("a stake outside the four amounts is refused", assertFails(create("d2", { stake: 300 })));
  await check("a stake against a player under level 10 is refused", assertFails(create("d3", {}, "low2")));
  await check("a stake against a banned player is refused", assertFails(create("d4", {}, "banned")));
  await check("a staked duel of more than 50 words is refused", assertFails(create("d5", { wordIds: Array.from({ length: 60 }, (_, i) => i) })));
  await check("a staked duel of 50 words is allowed", assertSucceeds(create("d5b", { wordIds: Array.from({ length: 50 }, (_, i) => i) }, O, { gold: 1500, count: 3, pair: 1500 })));
  await check("a score above the round's maximum is refused", assertFails(create("d6", { challengerScore: 99 })));
  await check("a stake with a counter that skips the increment is refused", assertFails(create("d7", {}, O, { gold: 100 })));
  await check("a guest cannot stake", assertFails((async () => { const d = guest(C); const b = writeBatch(d); b.set(doc(d, "duels", "d8"), base()); b.set(doc(d, "users", C, "stakeStats", day), { gold: 500, count: 1, lastDuel: "d8" }); b.set(doc(d, "users", C, "stakeStats", day + "_" + O), { gold: 500, lastDuel: "d8" }); return b.commit(); })()));
  await check("the opponent cannot skip the acceptance", assertFails(updateDoc(doc(linked(O), "duels", "d1"), { status: "COMPLETE", opponentScore: 50, opponentCorrectCount: 9, completedAt: 5, seenByChallenger: false })));
  await check("a wager cannot be deleted while it is open", assertFails(deleteDoc(doc(linked(C), "duels", "d1"))));
  const accept = (id, opp = O, challenger = C) => { const d = linked(opp); const b = writeBatch(d);
    b.update(doc(d, "duels", id), { status: "ACCEPTED", acceptedAt: serverTimestamp(), oOpen: true });
    b.set(doc(d, "users", opp, "stakeStats", day), { gold: 500, count: 1, lastDuel: id });
    b.set(doc(d, "users", opp, "stakeStats", day + "_" + challenger), { gold: 500, lastDuel: id });
    return b.commit(); };
  await check("the opponent accepts, counting the stake against their own day", assertSucceeds(accept("d1")));
  await check("the challenger cannot accept their own duel", assertFails(updateDoc(doc(linked(C), "duels", "d1"), { status: "COMPLETE", opponentScore: 1 })));
  await check("a score above the round's maximum is refused on completion", assertFails(updateDoc(doc(linked(O), "duels", "d1"), { status: "COMPLETE", opponentScore: 71, opponentCorrectCount: 10, completedAt: 5, seenByChallenger: false })));
  await check("a score the right words cannot give is refused", assertFails(updateDoc(doc(linked(O), "duels", "d1"), { status: "COMPLETE", opponentScore: 60, opponentCorrectCount: 2, completedAt: 5, seenByChallenger: false })));
  await check("more right words than the round has is refused", assertFails(updateDoc(doc(linked(O), "duels", "d1"), { status: "COMPLETE", opponentScore: 66, opponentCorrectCount: 11, completedAt: 5, seenByChallenger: false })));
  await check("the opponent finishes within the time", assertSucceeds(updateDoc(doc(linked(O), "duels", "d1"), { status: "COMPLETE", opponentScore: 55, opponentCorrectCount: 9, completedAt: 5, seenByChallenger: false })));
  await check("the opponent cannot change a finished result", assertFails(updateDoc(doc(linked(O), "duels", "d1"), { opponentScore: 70 })));
  await check("each side takes its share once and not before the end", assertSucceeds(updateDoc(doc(linked(C), "duels", "d1"), { cOpen: false, seenByChallenger: true })));
  await check("the opponent takes theirs", assertSucceeds(updateDoc(doc(linked(O), "duels", "d1"), { oOpen: false })));
  await check("a settled wager can be deleted", assertSucceeds(deleteDoc(doc(linked(C), "duels", "d1"))));
  // time-based transitions, with documents seeded in the past
  const seedStaked = (id, extra) => seed(["duels", id], { ...base(), stakeAt: ago(0), ...extra });
  await seedStaked("t1", { stakeAt: ago(25 * 3600e3) });
  await check("an old offer cannot be accepted", assertFails(accept("t1")));
  await check("an unanswered offer cannot expire before 24 hours", assertFails(updateDoc(doc(linked(C), "duels", "d1"), { status: "EXPIRED" })));
  await check("an offer expires after 24 hours", assertSucceeds(updateDoc(doc(linked(C), "duels", "t1"), { status: "EXPIRED" })));
  await check("the challenger takes the refund", assertSucceeds(updateDoc(doc(linked(C), "duels", "t1"), { cOpen: false })));
  await seedStaked("t2", { status: "ACCEPTED", acceptedAt: ago(20 * 60e3), oOpen: true });
  await check("a result after the ten minutes is refused", assertFails(updateDoc(doc(linked(O), "duels", "t2"), { status: "COMPLETE", opponentScore: 30, opponentCorrectCount: 6, completedAt: 5, seenByChallenger: false })));
  await check("the challenger wins by forfeit after the ten minutes", assertSucceeds(updateDoc(doc(linked(C), "duels", "t2"), { status: "FORFEIT" })));
  await seedStaked("t3", { status: "ACCEPTED", acceptedAt: ago(2 * 60e3), oOpen: true });
  await check("no forfeit while the ten minutes run", assertFails(updateDoc(doc(linked(C), "duels", "t3"), { status: "FORFEIT" })));
  await seedStaked("t4");
  await check("the opponent declines", assertSucceeds(updateDoc(doc(linked(O), "duels", "t4"), { status: "DECLINED" })));
  // daily ceilings
  await seed(["users", C, "stakeStats", day], { gold: 9800, count: 4, lastDuel: "x" });
  await check("the daily total over 10000 is refused", assertFails(create("c1", {}, O, { gold: 10300, count: 5 })));
  await seed(["users", C, "stakeStats", day], { gold: 1000, count: 10, lastDuel: "x" });
  await check("an eleventh wager in a day is refused", assertFails(create("c2", {}, O, { gold: 1500, count: 11 })));
  // the ban belongs to the developer
  await check("a player cannot lift their own wager ban", assertFails(updateDoc(doc(linked("banned"), "users", "banned"), { stakeBan: false })));
  await check("the developer bans a player from wagers", assertSucceeds(updateDoc(doc(reviewer(), "users", C), { stakeBan: true })));
  await check("the developer reads the wagers", assertSucceeds(getDoc(doc(reviewer(), "duels", "t4"))));
  await check("a stranger cannot read a wager", assertFails(getDoc(doc(linked("zz"), "duels", "t4"))));
  await seed(["config", "stakes"], { enabled: false });
  await seed(["users", C], { nickname: "C", level: 12, joinedAt: old, giftsOk: true });
  await check("the kill switch stops new wagers", assertFails(create("k1")));
}

// ---- the economy watchdog: the panel reads and closes findings, the allow list is its one other write, its memory is server-only
{
  const finding = { kind: "wallet", severity: "high", title: "t", lines: ["l"], uids: ["u1"], amount: 6000, total: 6000, metric: {}, status: "open", firstSeenAt: 1, lastSeenAt: 2, seenCount: 1, lastIntervalEnd: 1 };
  await seed(["econFindings", "wallet_u1"], finding);
  await seed(["econFindings", "wallet_u2"], { ...finding, uids: ["u2"] });
  await seed(["econWatch", "summary"], { lastRunAt: 1, open: { high: 1, medium: 0, low: 0 } });
  await seed(["econWatchState", "w00"], { data: "{}" });
  const closing = { status: "dismissed", note: "test hesabı", action: "dismissed", closedAmount: 6000, resolvedAt: 5, resolvedBy: "dev" };
  await check("the developer reads the findings", assertSucceeds(getDocs(query(collection(reviewer(), "econFindings"), where("status", "==", "open")))));
  await check("a player cannot read a finding about them", assertFails(getDoc(doc(db("u1"), "econFindings", "wallet_u1"))));
  await check("the developer closes a finding as a false alarm", assertSucceeds(updateDoc(doc(reviewer(), "econFindings", "wallet_u1"), closing)));
  await check("a closing cannot rewrite the evidence", assertFails(updateDoc(doc(reviewer(), "econFindings", "wallet_u2"), { ...closing, amount: 0 })));
  await check("a finding is closed, not reopened, from the app", assertFails(updateDoc(doc(reviewer(), "econFindings", "wallet_u2"), { ...closing, status: "open" })));
  await check("the closing's note is kept short", assertFails(updateDoc(doc(reviewer(), "econFindings", "wallet_u2"), { ...closing, note: "x".repeat(301) })));
  await check("a closed amount is a whole number", assertFails(updateDoc(doc(reviewer(), "econFindings", "wallet_u2"), { ...closing, closedAmount: -1 })));
  await check("the subject cannot close their own finding", assertFails(updateDoc(doc(db("u2"), "econFindings", "wallet_u2"), closing)));
  await check("nobody creates a finding from the app", assertFails(setDoc(doc(reviewer(), "econFindings", "new"), finding)));
  await check("nobody deletes a finding from the app", assertFails(deleteDoc(doc(reviewer(), "econFindings", "wallet_u2"))));
  await check("the developer reads the watchdog's summary", assertSucceeds(getDoc(doc(reviewer(), "econWatch", "summary"))));
  await check("a player cannot read the economy summary", assertFails(getDoc(doc(db("u1"), "econWatch", "summary"))));
  await check("the developer allows a test account", assertSucceeds(setDoc(doc(reviewer(), "econWatch", "config"), { allow: arrayUnion("tester"), updatedAt: 5 }, { merge: true })));
  await check("the allow list holds at most 200 accounts", assertFails(setDoc(doc(reviewer(), "econWatch", "config"), { allow: Array.from({ length: 201 }, (_, i) => `u${i}`), updatedAt: 6 })));
  await check("the allow list carries nothing else", assertFails(setDoc(doc(reviewer(), "econWatch", "config"), { allow: [], updatedAt: 6, extra: true })));
  await check("a player cannot put themselves on the allow list", assertFails(setDoc(doc(db("u1"), "econWatch", "config"), { allow: ["u1"], updatedAt: 6 })));
  await check("the summary is written by the watchdog only", assertFails(setDoc(doc(reviewer(), "econWatch", "summary"), { lastRunAt: 9 })));
  await check("the watchdog's memory of wallets is server-only", assertFails(getDoc(doc(reviewer(), "econWatchState", "w00"))));
  await check("nor can its memory be written from the app", assertFails(setDoc(doc(db("u1"), "econWatchPairs", "p00"), { data: "{}" })));
}

// The developer's alert phones (functions/src/adminAlerts.ts) and the test alert asked for from the panel.
{
  const phone = { token: "fcm-token", name: "Pixel 8", alerts: true, digest: true, updatedAt: 1 };
  await check("the developer signs a phone up for alerts", assertSucceeds(setDoc(doc(reviewer(), "adminDevices", "p1"), phone)));
  await check("the developer switches the digest off", assertSucceeds(setDoc(doc(reviewer(), "adminDevices", "p1"), { ...phone, digest: false, updatedAt: 2 })));
  await check("the developer lists the phones", assertSucceeds(getDocs(collection(reviewer(), "adminDevices"))));
  await check("a player cannot sign their phone up", assertFails(setDoc(doc(db("u1"), "adminDevices", "x"), phone)));
  await check("a player cannot read the developer's push tokens", assertFails(getDoc(doc(db("u1"), "adminDevices", "p1"))));
  await check("a phone carries nothing but its token, name and switches", assertFails(setDoc(doc(reviewer(), "adminDevices", "p2"), { ...phone, uid: "u1" })));
  await check("a phone needs a token", assertFails(setDoc(doc(reviewer(), "adminDevices", "p2"), { ...phone, token: "" })));
  await check("the switches are true or false", assertFails(setDoc(doc(reviewer(), "adminDevices", "p2"), { ...phone, alerts: "yes" })));
  await check("the developer removes a phone", assertSucceeds(deleteDoc(doc(reviewer(), "adminDevices", "p1"))));
  await seed(["adminAlerts", "state"], { sent: { queue: 1 }, log: [] });
  await check("the developer reads the alert log", assertSucceeds(getDoc(doc(reviewer(), "adminAlerts", "state"))));
  await check("a player cannot read the alert log", assertFails(getDoc(doc(db("u1"), "adminAlerts", "state"))));
  await check("the alert log is written by the jobs only", assertFails(setDoc(doc(reviewer(), "adminAlerts", "state"), { sent: {}, log: [] })));
  const test = { type: "admin_test", deviceId: "p1", by: "panel", createdAt: serverTimestamp() };
  await check("the developer asks for a test alert", assertSucceeds(setDoc(doc(reviewer(), "adminCommands", "t1"), test)));
  await check("a player cannot ask for one", assertFails(setDoc(doc(db("u1"), "adminCommands", "t2"), test)));
  await check("the phone's id is short text", assertFails(setDoc(doc(reviewer(), "adminCommands", "t3"), { ...test, deviceId: "x".repeat(65) })));
  await check("an unknown command type is refused", assertFails(setDoc(doc(reviewer(), "adminCommands", "t4"), { ...test, type: "admin_wipe" })));
}

// Google Play's reviews, vitals and growth figures (functions/src/playReviews.ts, playVitals.ts, playGrowth.ts).
{
  await seed(["playReviews", "gp:1"], { author: "A", stars: 2, text: "Çöküyor", status: "pending", draft: "Üzgünüz", updatedAt: 1 });
  const approve = { status: "approved", replyText: "Çok üzgünüz, düzelttik.", decidedBy: "dev@example.com", decidedAt: 5 };
  await check("the developer reads the reviews", assertSucceeds(getDoc(doc(reviewer(), "playReviews", "gp:1"))));
  await check("a player cannot read the reviews' desk", assertFails(getDoc(doc(db("u1"), "playReviews", "gp:1"))));
  await check("the developer approves a reply", assertSucceeds(updateDoc(doc(reviewer(), "playReviews", "gp:1"), approve)));
  await check("an approved reply has text", assertFails(updateDoc(doc(reviewer(), "playReviews", "gp:1"), { ...approve, replyText: "", decidedAt: 6 })));
  await check("a reply fits Play's 350 characters", assertFails(updateDoc(doc(reviewer(), "playReviews", "gp:1"), { ...approve, replyText: "x".repeat(351), decidedAt: 6 })));
  await check("the developer skips a review", assertSucceeds(updateDoc(doc(reviewer(), "playReviews", "gp:1"), { status: "skipped", decidedBy: "dev@example.com", decidedAt: 7 })));
  await check("and puts it back", assertSucceeds(updateDoc(doc(reviewer(), "playReviews", "gp:1"), { status: "pending", decidedBy: "dev@example.com", decidedAt: 8 })));
  await check("the app cannot mark a review answered", assertFails(updateDoc(doc(reviewer(), "playReviews", "gp:1"), { status: "replied", decidedBy: "d", decidedAt: 9 })));
  await check("the review itself stays as Play gave it", assertFails(updateDoc(doc(reviewer(), "playReviews", "gp:1"), { ...approve, stars: 5, decidedAt: 9 })));
  await check("a player cannot approve a reply", assertFails(updateDoc(doc(db("u1"), "playReviews", "gp:1"), approve)));
  await check("reviews come from Play only", assertFails(setDoc(doc(reviewer(), "playReviews", "gp:2"), { stars: 5, status: "pending" })));
  await check("nor are they deleted from the app", assertFails(deleteDoc(doc(reviewer(), "playReviews", "gp:1"))));
  await check("the developer switches automatic thank-yous off", assertSucceeds(setDoc(doc(reviewer(), "playMeta", "settings"), { autoReply: false, updatedAt: 1 }, { merge: true })));
  await check("and the crash issues", assertSucceeds(setDoc(doc(reviewer(), "playMeta", "settings"), { fileIssues: false, updatedAt: 2 }, { merge: true })));
  await check("the switches are true or false", assertFails(setDoc(doc(reviewer(), "playMeta", "settings"), { autoReply: "no", updatedAt: 3 })));
  await check("the settings carry nothing else", assertFails(setDoc(doc(reviewer(), "playMeta", "settings"), { autoReply: true, updatedAt: 3, extra: 1 })));
  await check("the reviews' summary is the job's", assertFails(setDoc(doc(reviewer(), "playMeta", "reviews"), { pending: 0 })));
  await check("a player cannot switch the replies", assertFails(setDoc(doc(db("u1"), "playMeta", "settings"), { autoReply: true, updatedAt: 1 })));
  await seed(["vitals", "summary"], { lastRunAt: 1 });
  await check("the developer reads the vitals", assertSucceeds(getDoc(doc(reviewer(), "vitals", "summary"))));
  await check("a player cannot read them", assertFails(getDoc(doc(db("u1"), "vitals", "summary"))));
  await check("the vitals are written by the job only", assertFails(setDoc(doc(reviewer(), "vitals", "summary"), { lastRunAt: 2 })));
  const config = { playBucket: "pubsite_prod_rev_01234567890987654321", ga4Property: "123456789", updatedAt: 1 };
  await check("the developer sets where the growth figures come from", assertSucceeds(setDoc(doc(reviewer(), "growth", "config"), config)));
  await check("either may be left empty", assertSucceeds(setDoc(doc(reviewer(), "growth", "config"), { ...config, playBucket: "", updatedAt: 2 })));
  await check("only one of Play's report buckets", assertFails(setDoc(doc(reviewer(), "growth", "config"), { ...config, playBucket: "someone-elses-bucket" })));
  await check("the property is its number", assertFails(setDoc(doc(reviewer(), "growth", "config"), { ...config, ga4Property: "G-ABC123" })));
  await check("the growth summary is the job's", assertFails(setDoc(doc(reviewer(), "growth", "summary"), { lastRunAt: 1 })));
  await check("a player cannot read the growth figures", assertFails(getDoc(doc(db("u1"), "growth", "config"))));
}

await env.cleanup();
console.log(failures ? `\n${failures} FAILED` : "\nall passed");
process.exit(failures ? 1 : 0);
