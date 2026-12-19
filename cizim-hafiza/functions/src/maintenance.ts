/**
 * One-off and scheduled maintenance that needs admin credentials but no Cloud Functions runtime — run from
 * functions/src/cli.ts on a GitHub Actions runner, like the league tasks in index.ts.
 */
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";

/** The address domain browser accounts are made on now (see hosting/oyna/firebase.js). */
export const WEB_ACCOUNT_DOMAIN = "@users.karalak.com";
/** The domain they were made on before: a domain this project does not own, so reset mail for it could be read by anyone who registers it. */
export const OLD_WEB_ACCOUNT_DOMAIN = "@users.karalak.app";

/** The address an old browser account moves to, or null when [email] is not one. */
export function migratedWebEmail(email: string | undefined | null): string | null {
  if (!email || !email.endsWith(OLD_WEB_ACCOUNT_DOMAIN)) return null;
  const name = email.slice(0, -OLD_WEB_ACCOUNT_DOMAIN.length);
  return name ? name + WEB_ACCOUNT_DOMAIN : null;
}

/**
 * Moves every browser account still on the old address domain to the new one. The uid, password and progress stay
 * as they are; only the address changes, so the player signs in with the same user name and password as before.
 * Safe to run again: an account already moved no longer matches.
 */
export async function runMigrateWebEmails(): Promise<void> {
  const auth = admin.auth();
  let moved = 0;
  let conflicts = 0;
  let pageToken: string | undefined;
  do {
    const page = await auth.listUsers(1000, pageToken);
    for (const user of page.users) {
      const target = migratedWebEmail(user.email);
      if (!target) continue;
      try {
        await auth.updateUser(user.uid, { email: target });
        moved++;
      } catch (e) {
        // The new address is already taken: someone registered the same user name after the move. Left as it is and
        // reported, so it can be sorted out by hand; the old account still signs in through the web's fallback.
        conflicts++;
        logger.warn(`Web account ${user.uid} (${user.email}) not moved:`, e);
      }
    }
    pageToken = page.pageToken;
  } while (pageToken);
  logger.info(`Web accounts: moved ${moved}, ${conflicts} conflict(s)`);
}

/** Deletes every document [query] matches, in batches the size Firestore allows. */
async function deleteAll(query: FirebaseFirestore.Query): Promise<number> {
  let deleted = 0;
  for (;;) {
    const page = await query.limit(400).get();
    if (page.empty) return deleted;
    const batch = query.firestore.batch();
    page.docs.forEach((d) => batch.delete(d.ref));
    await batch.commit();
    deleted += page.size;
    if (page.size < 400) return deleted;
  }
}

/** [rows] without the ones belonging to [uid]; the same array when nothing was removed. */
export function withoutUid<T extends { uid?: string | null }>(rows: T[] | undefined, uid: string): T[] | undefined {
  if (!rows) return rows;
  const kept = rows.filter((r) => r.uid !== uid);
  return kept.length === rows.length ? rows : kept;
}

/**
 * Everything an account left behind, anywhere in the database: its profile and every subcollection under it (the
 * cloud save included), its names and friend code, its entry in each friend's list, its recorded and queued rounds,
 * daily attempts, reports by and about it, duels, moderation records, requests and invites it left in other inboxes,
 * its statistics rows and coupon redemptions, its referral ledger, and its rows in the published league table.
 * Rooms are not touched: every room is removed within a day of its last activity anyway (runCleanupAbandonedRooms).
 */
export async function deleteAccountData(db: FirebaseFirestore.Firestore, uid: string): Promise<void> {
  const userRef = db.doc(`users/${uid}`);
  for (const friend of (await userRef.collection("friends").get()).docs) {
    await db.doc(`users/${friend.id}/friends/${uid}`).delete();
  }
  await deleteAll(db.collection("friendCodes").where("uid", "==", uid));
  await deleteAll(db.collection("usernames").where("uid", "==", uid));
  await db.doc(`usernameOwners/${uid}`).delete();
  for (const [runs, items] of [["ghostRuns", "ghostRunItems"], ["pendingRuns", "pendingRunItems"]]) {
    for (const run of (await db.collection(runs).where("uid", "==", uid).get()).docs) {
      await db.doc(`${items}/${run.id}`).delete();
      await run.ref.delete();
    }
    await deleteAll(db.collection(items).where("uid", "==", uid));
  }
  for (const collection of ["pendingDailyChallenges", "bugReports", "detectorEvents", "penalties"]) {
    await deleteAll(db.collection(collection).where("uid", "==", uid));
  }
  // "Bil Bakalım" links the account sent, and the friend streaks it kept (the results people left in its inbox are
  // under users/{uid} and go with the profile).
  await deleteAll(db.collection("guessLinks").where("ownerUid", "==", uid));
  await db.doc(`guessQuota/${uid}`).delete();
  await deleteAll(db.collection("friendStreaks").where("uids", "array-contains", uid));
  for (const [collection, field] of [
    ["drawingReports", "reporterUid"], ["drawingReports", "reportedUid"],
    ["playerReports", "reporterUid"], ["playerReports", "reportedUid"],
    ["duels", "challengerUid"], ["duels", "opponentUid"],
  ]) {
    await deleteAll(db.collection(collection).where(field, "==", uid));
  }
  await db.doc(`moderationStrikes/${uid}`).delete();
  // Left in other players' inboxes. Only requests sent since fromUid was added can be found; older ones carry
  // nothing but a nickname and disappear when answered.
  await deleteAll(db.collectionGroup("friendRequests").where("fromUid", "==", uid));
  await deleteAll(db.collectionGroup("invites").where("fromUid", "==", uid));
  await deleteAll(db.collectionGroup("devices").where("uid", "==", uid));
  await deleteAll(db.collectionGroup("users").where("uid", "==", uid));
  for (const coupon of await db.collection("coupons").listDocuments()) {
    await coupon.collection("redemptions").doc(uid).delete();
  }
  await db.doc(`newPlayers/${uid}`).delete();
  await db.doc(`referrals/${uid}`).delete();
  await db.doc(`referralStats/${uid}`).delete();
  // The published league table (and the last month's winners) name accounts by uid and nickname.
  const table = await db.doc("leaderboards/global").get();
  if (table.exists) {
    const entries = table.get("entries") as { uid?: string | null }[] | undefined;
    const humans = table.get("humans") as { uid?: string | null }[] | undefined;
    const ended = table.get("endedPeriod") as { entries?: { uid?: string | null }[] } | undefined;
    const last = table.get("lastPeriod") as { winners?: { uid?: string | null }[] } | undefined;
    const update: Record<string, unknown> = {};
    if (withoutUid(entries, uid) !== entries) update.entries = withoutUid(entries, uid);
    if (withoutUid(humans, uid) !== humans) update.humans = withoutUid(humans, uid);
    if (ended && withoutUid(ended.entries, uid) !== ended.entries) update["endedPeriod.entries"] = withoutUid(ended.entries, uid);
    if (last && withoutUid(last.winners, uid) !== last.winners) update["lastPeriod.winners"] = withoutUid(last.winners, uid);
    if (Object.keys(update).length > 0) await table.ref.update(update);
  }
  await db.recursiveDelete(userRef);
}

/**
 * Works through the accounts that asked to be deleted (deletionRequests/{uid}, filed by the app or the web right
 * before they sign out): removes their data and their sign-in, then the request itself. A request that fails stays
 * and is tried again on the next run.
 */
export async function runProcessDeletions(): Promise<void> {
  const db = admin.firestore();
  const requests = await db.collection("deletionRequests").limit(100).get();
  let done = 0;
  for (const request of requests.docs) {
    const uid = request.id;
    try {
      await deleteAccountData(db, uid);
      await admin.auth().deleteUser(uid).catch((e: { code?: string }) => {
        if (e.code !== "auth/user-not-found") throw e;
      });
      await request.ref.delete();
      done++;
    } catch (e) {
      logger.error(`Deletion of ${uid} not finished, will retry:`, e);
    }
  }
  logger.info(`Deletions: ${done} of ${requests.size} account(s) removed`);
}

/** A duel nothing has happened to for this long (not sent, not played) is deleted by the nightly cleanup. */
export const DUEL_KEEP_MS = 30 * 86_400_000;
/** At most this many duels go a night: a small share of the 20,000 deletes a day the Spark plan allows. A backlog takes a few nights. */
export const DUEL_DELETES_PER_RUN = 3000;
const DUEL_PAGE = 300;

export interface DuelAge { createdAt?: unknown; completedAt?: unknown; cOpen?: unknown; oOpen?: unknown }

const millis = (v: unknown): number => (typeof v === "number" && Number.isFinite(v) ? v : 0);

/**
 * Whether the nightly cleanup deletes a duel: nothing has happened to it for [DUEL_KEEP_MS] and it owes nobody gold. A played duel
 * counts from when it was played, so a late answer still reaches the challenger. A wager with cOpen or oOpen still set holds gold
 * one side has not taken yet (the phones pay it out from this document, see StakeRules.kt): it stays until both flags are cleared,
 * however old it is. A completedAt more than a day ahead of the clock (a phone with a wrong date, or a forged value) counts for nothing.
 */
export function duelIsStale(d: DuelAge, nowMs: number): boolean {
  if (d.cOpen === true || d.oOpen === true) return false;
  const played = millis(d.completedAt);
  const last = Math.max(millis(d.createdAt), played <= nowMs + 86_400_000 ? played : 0);
  return nowMs - last >= DUEL_KEEP_MS;
}

/**
 * Deletes the duels [duelIsStale] lets go, oldest first, and returns how many. Both players keep every result on their own phone
 * (DuelHistoryStore on Android, duel.js on the web), so their past results stay; what goes is the drawings each document carries
 * (up to 400 KB, the bulk of the database) and the reads a "sent duels" listener spends on all of a player's duels when it starts.
 * Only createdAt is queried (its single-field index, no composite one needed) and select() leaves the drawings on the server.
 * Pages go on past the duels that stay, so a pile of unsettled wagers cannot hold the rest back.
 */
export async function runCleanupOldDuels(db: FirebaseFirestore.Firestore = admin.firestore(), nowMs = Date.now()): Promise<number> {
  const old = db.collection("duels").where("createdAt", "<", nowMs - DUEL_KEEP_MS).orderBy("createdAt")
    .select("createdAt", "completedAt", "cOpen", "oOpen");
  let deleted = 0;
  let kept = 0;
  let after: FirebaseFirestore.QueryDocumentSnapshot | undefined;
  while (deleted < DUEL_DELETES_PER_RUN) {
    const page = await (after ? old.startAfter(after) : old).limit(DUEL_PAGE).get();
    if (page.empty) break;
    const batch = db.batch();
    let n = 0;
    for (const doc of page.docs) {
      if (deleted + n >= DUEL_DELETES_PER_RUN) break;
      if (duelIsStale(doc.data(), nowMs)) {
        batch.delete(doc.ref);
        n++;
      } else {
        kept++;
      }
    }
    if (n > 0) await batch.commit();
    deleted += n;
    after = page.docs[page.docs.length - 1];
    if (page.size < DUEL_PAGE) break;
  }
  logger.info(`Cleanup: removed ${deleted} duel(s) idle for 30 days, kept ${kept} that still owe gold or were played since`);
  return deleted;
}
