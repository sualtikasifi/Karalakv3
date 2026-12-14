package com.sualtikasifi.cizimhafiza.data.repository

import com.sualtikasifi.cizimhafiza.util.ReadMeter
import com.sualtikasifi.cizimhafiza.util.NonFatal
import android.content.Context
import android.util.Log
import com.sualtikasifi.cizimhafiza.R
import dagger.hilt.android.qualifiers.ApplicationContext
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.sualtikasifi.cizimhafiza.data.bot.BotRoomEngine
import com.sualtikasifi.cizimhafiza.domain.model.AddFriendOutcome
import com.sualtikasifi.cizimhafiza.domain.model.BlockedUser
import com.sualtikasifi.cizimhafiza.domain.model.Friend
import com.sualtikasifi.cizimhafiza.domain.model.FriendMigration
import com.sualtikasifi.cizimhafiza.domain.model.FriendRequest
import com.sualtikasifi.cizimhafiza.domain.model.InviteEligibility
import com.sualtikasifi.cizimhafiza.domain.model.MatchInvite
import com.sualtikasifi.cizimhafiza.domain.repository.BotFriendRequestPendingException
import com.sualtikasifi.cizimhafiza.domain.repository.CannotAddSelfException
import com.sualtikasifi.cizimhafiza.domain.repository.FriendCodeNotFoundException
import com.sualtikasifi.cizimhafiza.domain.repository.FriendRepository
import com.sualtikasifi.cizimhafiza.domain.repository.PendingRewardTotals
import com.sualtikasifi.cizimhafiza.domain.repository.FriendRequestLimitException
import com.sualtikasifi.cizimhafiza.util.GameConstants
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.LeagueEntry
import com.sualtikasifi.cizimhafiza.domain.model.LeagueTable
import com.sualtikasifi.cizimhafiza.domain.model.LeaguePeriod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Firestore layout (see also OnlineGameRepositoryImpl.kt's comment for the
 * matching rooms/ shape):
 *
 * users/{uid}                     — { nickname, friendCode, createdAt,
 *                                    invitedByUid?, invitedByAtMillis?,
 *                                    referralRewardGranted? } — the last
 *                                    three are written once, by the invitee
 *                                    themselves, on first opening a friend
 *                                    invite link (see recordReferralIfEligible)
 * friendCodes/{code}              — { uid }, a permanent (never rotates)
 *                                    twin of OnlineGameRepositoryImpl's
 *                                    rooms/{roomCode} code->doc lookup
 * users/{uid}/private/pendingRewards — { pending: [{amount, reason,
 *                                    sourceUid, createdAt}, ...] } — written
 *                                    only by the Blaze-free referral cron
 *                                    (admin credentials bypass rules; see
 *                                    functions/src/index.ts's
 *                                    runGrantReferralRewards), read and
 *                                    cleared by this same account's own
 *                                    device (see claimPendingRewards) since
 *                                    XP itself is client-authoritative (see
 *                                    SettingsRepository) and a server-side
 *                                    write straight onto the public profile
 *                                    would just be overwritten by the next
 *                                    publish cycle
 * users/{uid}/friends/{friendUid}      — { nickname, addedAt } — the friend's
 *                                         name is duplicated here so the list
 *                                         screen doesn't need N extra reads
 * users/{uid}/friendRequests/{fromUid} — { fromNickname, sentAt } — waiting on
 *                                         this user's yes or no; only they can
 *                                         turn one into a friends/ entry
 * users/{uid}/invites/{inviteId}       — { fromUid, fromNickname, roomCode, sentAt }
 * users/{uid}/blockedUsers/{blockedUid} — { nickname, blockedAt }
 * users/{uid}/inviteCooldowns/{fromUid} — { declinedAt } — see firestore.rules'
 *                                         invites create rule for the actual enforcement
 */
class FriendRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    @ApplicationContext private val context: Context
) : FriendRepository {

    private val users get() = firestore.collection("users")
    private val friendCodes get() = firestore.collection("friendCodes")

    // The league table needs a suspend fan-out (one profile read per friend)
    // from inside a non-suspending snapshot callback. Scoped to this
    // singleton repository rather than a caller's scope so a screen going
    // away mid-fetch cannot cancel a write it did not start.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * When each league member's profile was last read from the server, so
     * the fan-out below can be served from the (free) local cache in
     * between.
     *
     * The table used to cost one billed read per friend *every* time it was
     * opened, and again on every change to the friends list — so a player
     * with 10 friends who checks the standings five times a day paid ~55
     * reads a day for a number that changes when someone finishes a game.
     * A short server window keeps it honest without paying for the rest:
     * the entries themselves are this month's XP totals, and the one row that
     * moves fastest — the player's own — is written by this device (see
     * publishLeagueScore, called on every League open) and therefore always
     * reads back fresh from the cache regardless of this window.
     */
    private val profileFetchedAtMillis = com.sualtikasifi.cizimhafiza.util.PersistedClock(context, "friend_profiles")

    /**
     * This device's own friend code, once known — see [ensureFriendCode].
     *
     * Stored WITH the uid it belongs to, and only ever returned for that
     * same uid. Signing out and into another account used to leave this
     * holding the previous player's code, which the app then showed as
     * yours and handed to friends; it was only ever survivable because an
     * account change restarted the whole process. Keying it means the cache
     * cannot be stale rather than being cleared by somebody remembering to.
     */
    @Volatile
    private var cachedFriendCode: Pair<String, String>? = null

    private suspend fun readLeagueProfile(memberUid: String): DocumentSnapshot? {
        val doc = users.document(memberUid)
        val lastFetch = profileFetchedAtMillis[memberUid]
        if (lastFetch != null && System.currentTimeMillis() - lastFetch < PROFILE_CACHE_TTL_MILLIS) {
            // A cache miss here is not an error worth surfacing — fall
            // through to the server read the profile clearly needs.
            runCatching { doc.get(Source.CACHE).await() }
                .getOrNull()
                ?.takeIf { it.exists() }
                ?.let { return it }
        }
        val fresh = doc.get(Source.SERVER).await()
        ReadMeter.doc(ReadMeter.Source.PROFILE, fresh)
        profileFetchedAtMillis[memberUid] = System.currentTimeMillis()
        return fresh
    }

    private suspend fun requireUid(): String {
        auth.currentUser?.uid?.let { return it }
        return auth.signInAnonymously().await().user?.uid
            ?: throw IllegalStateException("Firebase oturumu açılamadı")
    }

    override suspend fun publicBadge(uid: String): com.sualtikasifi.cizimhafiza.domain.repository.PublicBadge? = runCatching {
        val doc = readLeagueProfile(uid)?.takeIf { it.exists() } ?: return@runCatching null
        com.sualtikasifi.cizimhafiza.domain.repository.PublicBadge(
            level = (doc.getLong("level") ?: 1L).toInt(),
            frameId = doc.getString("frameId") ?: AvatarFrame.DEFAULT.name,
            avatarUrl = doc.getString("avatarUrl").orEmpty()
        )
    }.getOrNull()

    override suspend fun ensureFriendCode(nickname: String): String {
        val uid = requireUid()
        // A friend code is assigned once and never rotates (see the class
        // doc), so re-reading it from the server every time the Friends
        // screen opens paid for an answer that cannot have changed. Cached
        // in memory first, then from Firestore's local cache, and only from
        // the server when this device genuinely has never seen it.
        cachedFriendCode?.takeIf { it.first == uid }?.let { return it.second }
        val meDoc = users.document(uid)
        val cached = runCatching { meDoc.get(Source.CACHE).await() }.getOrNull()?.getString("friendCode")
        if (cached != null) {
            cachedFriendCode = uid to cached
            return cached
        }
        val existing = meDoc.get(Source.SERVER).await().getString("friendCode")
        if (existing != null) {
            cachedFriendCode = uid to existing
            return existing
        }

        repeat(5) {
            val code = generateFriendCode()
            val codeRef = friendCodes.document(code)
            val created = firestore.runTransaction<Boolean> { tx ->
                if (tx.get(codeRef).exists()) {
                    false
                } else {
                    tx.set(codeRef, mapOf("uid" to uid))
                    // Merged: the profile may already hold the league score and who invited this account, and the
                    // rules refuse a write that would wipe them.
                    tx.set(
                        users.document(uid),
                        mapOf(
                            "nickname" to nickname,
                            "friendCode" to code,
                            "createdAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
                    true
                }
            }.await()
            if (created) {
                cachedFriendCode = uid to code
                return code
            }
        }
        throw IllegalStateException("Arkadaşlık kodu oluşturulamadı, tekrar dene")
    }

    override fun observeFriends(): Flow<List<Friend>> = firestoreFlow("friends") { emit, onError ->
        val uid = requireUid()
        users.document(uid).collection("friends")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                ReadMeter.query(ReadMeter.Source.FRIENDS, snapshot)
                val friends = snapshot?.documents?.mapNotNull { doc ->
                    val nickname = doc.getString("nickname") ?: return@mapNotNull null
                    Friend(uid = doc.id, nickname = nickname)
                } ?: emptyList()
                emit(friends)
                refreshStaleNicknames(uid, friends)
            }
    }

    /** When each friend's name was last compared with their live profile — see [refreshStaleNicknames]. */
    private val nicknameCheckedAtMillis = com.sualtikasifi.cizimhafiza.util.PersistedClock(context, "friend_nicknames")

    /**
     * A friendship stores the other player's name as it was the day it was made, so a friend who later renamed
     * themselves (a guest who signed in with Google and picked a real username, say) stayed under the old name here.
     * Each friend's public profile is compared with the stored copy, at most once every [NICKNAME_RECHECK_MS], and
     * the stored copy is corrected in this player's OWN friends list — the listener above then re-emits it.
     */
    private fun refreshStaleNicknames(myUid: String, friends: List<Friend>) {
        val now = System.currentTimeMillis()
        val due = friends.filter { now - (nicknameCheckedAtMillis[it.uid] ?: 0L) > NICKNAME_RECHECK_MS }
        if (due.isEmpty()) return
        due.forEach { nicknameCheckedAtMillis[it.uid] = now }
        scope.launch {
            due.forEach { friend ->
                runCatching {
                    val live = readLeagueProfile(friend.uid)?.getString("nickname")?.takeIf { it.isNotBlank() }
                    if (live != null && live != friend.nickname) {
                        users.document(myUid).collection("friends").document(friend.uid)
                            .update("nickname", live).await()
                    }
                }
            }
        }
    }

    override suspend fun addFriendByCode(code: String, myNickname: String): Result<AddFriendOutcome> = runCatching {
        // The bot's room code isn't a real friend code (no friendCodes/130246
        // doc exists, and can't — creating one would need a real signed-in
        // "karalak-bot" Auth user, which doesn't exist). Intercepted here,
        // before ever touching Firestore, so it always reads as a request
        // that was sent and is still pending — see the exception's doc.
        if (code == BotRoomEngine.ROOM_CODE) throw BotFriendRequestPendingException()

        val uid = requireUid()
        val friendUid = friendCodes.document(code).get().await().getString("uid")
            ?: throw FriendCodeNotFoundException()
        if (friendUid == uid) throw CannotAddSelfException()
        val friendNickname = users.document(friendUid).get().await().getString("nickname")
            ?: context.getString(R.string.default_nickname)
        requestFriend(uid, friendUid, friendNickname, myNickname)
    }

    override suspend fun sendFriendRequestToUid(friendUid: String, friendNickname: String, myNickname: String): Result<AddFriendOutcome> = runCatching {
        val uid = requireUid()
        if (friendUid == uid) throw CannotAddSelfException()
        requestFriend(uid, friendUid, friendNickname, myNickname)
    }

    /** The part of adding a friend that is the same however the other player was found. */
    private suspend fun requestFriend(uid: String, friendUid: String, friendNickname: String, myNickname: String): AddFriendOutcome {
        val friend = Friend(uid = friendUid, nickname = friendNickname)

        // Already friends: say so rather than sending a request that would
        // sit in their list asking for something they already gave.
        if (users.document(uid).collection("friends").document(friendUid).get().await().exists()) {
            return AddFriendOutcome.AlreadyFriends(friend)
        }

        // They asked first. Two people each holding the other's request want
        // the same thing, so this closes the loop instead of leaving them
        // both waiting — and it is the only path here that writes a
        // friendship, because consent from both sides already exists.
        val theirRequest = users.document(uid).collection("friendRequests").document(friendUid).get().await()
        if (theirRequest.exists()) {
            writeFriendship(uid, myNickname, friendUid, friendNickname, clearRequestOn = uid)
            return AddFriendOutcome.Added(friend)
        }

        // A day's quota of new requests (see FriendRequestLimit): refused here, before the write, because the rules cannot count.
        val limitPrefs = context.getSharedPreferences("friend_request_limit", Context.MODE_PRIVATE)
        val sentAt = limitPrefs.getString("sent_at", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
        val nowMillis = System.currentTimeMillis()
        if (!com.sualtikasifi.cizimhafiza.domain.model.FriendRequestLimit.allows(sentAt, nowMillis)) throw FriendRequestLimitException()

        // The normal path. One write, into THEIR inbox, carrying nothing but
        // who is asking — the friendship itself is theirs to create.
        users.document(friendUid).collection("friendRequests").document(uid).set(
            // fromUid repeats the sender inside the document so deleting the sender's account can find it.
            mapOf("fromNickname" to myNickname, "sentAt" to System.currentTimeMillis(), "fromUid" to uid)
        ).await()
        val kept = com.sualtikasifi.cizimhafiza.domain.model.FriendRequestLimit.recent(sentAt, nowMillis) + nowMillis
        limitPrefs.edit().putString("sent_at", kept.joinToString(",")).apply()
        return AddFriendOutcome.RequestSent(friendNickname)
    }

    override fun observeFriendRequests(): Flow<List<FriendRequest>> =
        firestoreFlow("friendRequests") { emit, onError ->
            val uid = requireUid()
            users.document(uid).collection("friendRequests")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        onError(error)
                        return@addSnapshotListener
                    }
                    ReadMeter.query(ReadMeter.Source.FRIEND_REQUESTS, snapshot)
                    val requests = snapshot?.documents?.map { doc ->
                        FriendRequest(
                            uid = doc.id,
                            nickname = doc.getString("fromNickname").orEmpty()
                                .ifBlank { context.getString(R.string.default_nickname) },
                            sentAtMillis = doc.getLong("sentAt") ?: 0L
                        )
                    }?.sortedBy { it.sentAtMillis } ?: emptyList()
                    emit(requests)
                }
        }

    override suspend fun acceptFriendRequest(request: FriendRequest, myNickname: String): Result<Unit> = runCatching {
        val uid = requireUid()
        writeFriendship(uid, myNickname, request.uid, request.nickname, clearRequestOn = uid)
    }

    override suspend fun declineFriendRequest(fromUid: String): Result<Unit> = runCatching {
        val uid = requireUid()
        users.document(uid).collection("friendRequests").document(fromUid).delete().await()
    }

    /**
     * Both halves of a friendship plus the request that authorised it, in one
     * batch. Writing the two friends/ documents separately would leave a
     * window where one person has a friend the other does not.
     */
    private suspend fun writeFriendship(
        uid: String,
        myNickname: String,
        friendUid: String,
        friendNickname: String,
        clearRequestOn: String
    ) {
        val now = System.currentTimeMillis()
        val batch = firestore.batch()
        batch.set(
            users.document(uid).collection("friends").document(friendUid),
            mapOf("nickname" to friendNickname, "addedAt" to now)
        )
        batch.set(
            users.document(friendUid).collection("friends").document(uid),
            mapOf("nickname" to myNickname, "addedAt" to now)
        )
        batch.delete(users.document(clearRequestOn).collection("friendRequests").document(friendUid))
        batch.commit().await()
    }

    override suspend fun removeFriend(friendUid: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val batch = firestore.batch()
        batch.delete(users.document(uid).collection("friends").document(friendUid))
        batch.delete(users.document(friendUid).collection("friends").document(uid))
        batch.commit().await()
        // The pair's friend streak goes with the friendship (its own call: a pair that never had one has nothing to delete,
        // and the rules refuse a delete of a missing document).
        runCatching {
            firestore.collection("friendStreaks").document(com.sualtikasifi.cizimhafiza.domain.model.FriendStreaks.pairId(uid, friendUid)).delete().await()
        }
    }

    override suspend fun prepareFriendMigration(): FriendMigration {
        val uid = requireUid()
        val snapshot = users.document(uid).collection("friends").get().await()
        val friends = snapshot.documents.map { doc ->
            Friend(
                uid = doc.id,
                nickname = doc.getString("nickname").orEmpty().ifBlank { context.getString(R.string.default_nickname) }
            )
        }
        if (friends.isEmpty()) return FriendMigration.NONE
        // The secret the new account will present (see firestore.rules, isSuccessorOf). Only this uid can read or
        // write its private/ documents, so nobody else can learn it. Friend-side entries are left in place on
        // purpose: the rules check that a friend's list still holds THIS uid before the new one may take its place.
        val token = java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID().toString()
        users.document(uid).collection(PRIVATE_COLLECTION).document(MIGRATION_DOC)
            .set(mapOf("token" to token, "at" to System.currentTimeMillis()))
            .await()
        return FriendMigration(fromUid = uid, token = token, friends = friends)
    }

    override suspend fun adoptMigratedFriends(migration: FriendMigration) {
        if (migration.friends.isEmpty() || migration.token.isEmpty()) return
        val uid = requireUid()
        if (uid == migration.fromUid) return
        users.document(uid).collection(PRIVATE_COLLECTION).document(MIGRATED_FROM_DOC)
            .set(mapOf("uid" to migration.fromUid, "token" to migration.token))
            .await()
        val myNickname = users.document(uid).get().await().getString("nickname")
            ?: context.getString(R.string.default_nickname)
        val now = System.currentTimeMillis()
        // One small batch per friend: a friend who blocked this account in the meantime (or deleted theirs) fails on
        // their own, and each batch stays well inside the rules' limit on document lookups per request.
        migration.friends.filter { it.uid != uid }.forEach { friend ->
            runCatching {
                val batch = firestore.batch()
                batch.set(
                    users.document(uid).collection("friends").document(friend.uid),
                    mapOf("nickname" to friend.nickname, "addedAt" to now)
                )
                batch.set(
                    users.document(friend.uid).collection("friends").document(uid),
                    mapOf("nickname" to myNickname, "addedAt" to now)
                )
                batch.delete(users.document(friend.uid).collection("friends").document(migration.fromUid))
                batch.commit().await()
            }.onFailure { NonFatal.report(TAG, "adoptMigratedFriends: ${friend.uid} not carried over", it) }
        }
    }

    override fun observeIncomingInvites(): Flow<List<MatchInvite>> = firestoreFlow("invites") { emit, onError ->
        val uid = requireUid()
        users.document(uid).collection("invites")
            .orderBy("sentAt")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                ReadMeter.query(ReadMeter.Source.INVITES, snapshot)
                val invites = snapshot?.documents?.mapNotNull { doc ->
                    val fromUid = doc.getString("fromUid") ?: return@mapNotNull null
                    val fromNickname = doc.getString("fromNickname") ?: return@mapNotNull null
                    val roomCode = doc.getString("roomCode") ?: return@mapNotNull null
                    MatchInvite(
                        id = doc.id,
                        fromUid = fromUid,
                        fromNickname = fromNickname,
                        roomCode = roomCode,
                        sentAtMillis = doc.getLong("sentAt") ?: 0L
                    )
                } ?: emptyList()
                emit(invites)
            }
    }

    // UX-only pre-check — the real enforcement (which a modified client
    // can't bypass) is in firestore.rules' invites create rule. This just
    // lets the UI show "bu kişi seni engellemiş" / "N dakika bekle" instead
    // of a raw permission error, or nothing at all, before even trying.
    override suspend fun canInvite(toUid: String): InviteEligibility {
        val uid = requireUid()
        val blocked = users.document(toUid).collection("blockedUsers").document(uid).get().await()
        if (blocked.exists()) return InviteEligibility.Blocked

        val cooldown = users.document(toUid).collection("inviteCooldowns").document(uid).get().await()
        val declinedAt = cooldown.getLong("declinedAt") ?: return InviteEligibility.Eligible
        val remaining = (declinedAt + GameConstants.FRIEND_INVITE_COOLDOWN_MILLIS) - System.currentTimeMillis()
        return if (remaining > 0) InviteEligibility.OnCooldown(remaining) else InviteEligibility.Eligible
    }

    override suspend fun sendMatchInvite(toUid: String, roomCode: String, myNickname: String): Result<Unit> = runCatching {
        val uid = requireUid()
        users.document(toUid).collection("invites").add(
            mapOf(
                "fromUid" to uid,
                "fromNickname" to myNickname,
                "roomCode" to roomCode,
                "sentAt" to System.currentTimeMillis()
            )
        ).await()
        Unit
    }

    override suspend fun consumeInvite(inviteId: String) {
        val uid = requireUid()
        users.document(uid).collection("invites").document(inviteId).delete().await()
    }

    override suspend fun declineInvite(invite: MatchInvite): Result<Unit> = runCatching {
        val uid = requireUid()
        val batch = firestore.batch()
        batch.delete(users.document(uid).collection("invites").document(invite.id))
        batch.set(
            users.document(uid).collection("inviteCooldowns").document(invite.fromUid),
            mapOf("declinedAt" to System.currentTimeMillis())
        )
        batch.commit().await()
    }

    override suspend fun blockUser(uid: String, nickname: String): Result<Unit> = runCatching {
        val myUid = requireUid()
        users.document(myUid).collection("blockedUsers").document(uid).set(
            mapOf("nickname" to nickname, "blockedAt" to System.currentTimeMillis())
        ).await()
    }

    override suspend fun unblockUser(uid: String): Result<Unit> = runCatching {
        val myUid = requireUid()
        users.document(myUid).collection("blockedUsers").document(uid).delete().await()
    }

    override fun observeBlockedUsers(): Flow<List<BlockedUser>> = firestoreFlow("blockedUsers") { emit, onError ->
        val uid = requireUid()
        users.document(uid).collection("blockedUsers")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                ReadMeter.query(ReadMeter.Source.BLOCKED, snapshot)
                val blocked = snapshot?.documents?.mapNotNull { doc ->
                    val nickname = doc.getString("nickname") ?: return@mapNotNull null
                    BlockedUser(uid = doc.id, nickname = nickname, blockedAtMillis = doc.getLong("blockedAt") ?: 0L)
                } ?: emptyList()
                emit(blocked)
            }
    }

    override suspend fun updateFcmToken(token: String) {
        val uid = requireUid()
        // users/{uid} itself is world-readable to any signed-in device — that
        // is what lets a friend resolve your nickname and badge. A push token
        // has no business being in a document with those read rules: it
        // identifies a specific physical device, and every other player could
        // read it. It lives in the owner-only private/ subcollection instead
        // (see firestore.rules). The Cloud Function that sends the push runs
        // with admin credentials, which bypass rules, so nothing is lost on
        // the delivery side — keep functions/src/index.ts's read path
        // pointing here.
        users.document(uid)
            .collection(PRIVATE_COLLECTION)
            .document(DEVICE_DOC)
            .set(mapOf("fcmToken" to token), SetOptions.merge())
            .await()
    }

    override suspend fun updatePublicNickname(nickname: String) {
        val uid = requireUid()
        // Merged onto the same world-readable profile document the friend
        // list and the league table read (see publishLeagueScore below).
        // Without this a rename only ever reached this device: friends kept
        // seeing the old name on their list, and the league table kept
        // showing it until the next score publish happened to overwrite it.
        users.document(uid).set(mapOf("nickname" to nickname), SetOptions.merge()).await()
    }

    override suspend fun publishFeatureConsent(consent: Boolean) {
        val uid = requireUid()
        users.document(uid).set(mapOf("featureConsent" to consent), SetOptions.merge()).await()
    }

    override suspend fun publishLeagueScore(
        nickname: String,
        periodXp: Int,
        periodId: Long,
        level: Int,
        frameId: String,
        avatarUrl: String,
        totalXp: Int
    ): Boolean {
        val uid = requireUid()
        val ref = users.document(uid)
        // Merged onto the public profile document rather than a subcollection:
        // users/{uid} is already world-readable to any signed-in device (that
        // is how a friend list resolves nicknames), so a friend can build the
        // whole table with one read per friend instead of a read plus a
        // profile lookup each. Nothing private goes in here — the FCM token
        // lives in private/device for exactly that reason.
        val profile = mapOf(
            "nickname" to nickname,
            // Lifetime XP, for the Friends table (the global one ranks by periodXp).
            "totalXp" to totalXp,
            "level" to level,
            "frameId" to frameId,
            "avatarUrl" to avatarUrl
        )
        // The rules accept a month's score only within LeagueScoreCap's limits, measured partly from what the server
        // already holds — read first, so the write carries a value it will take (the server copy when reachable; the
        // device's cached copy offline, where the write waits in the queue anyway).
        val stored = runCatching { ref.get(Source.SERVER).await() }.getOrNull()
            ?: runCatching { ref.get(Source.CACHE).await() }.getOrNull()
        val storedPeriodId = stored?.getLong("periodId")
        val plan = com.sualtikasifi.cizimhafiza.domain.model.LeagueScoreCap.plan(
            targetXp = periodXp.toLong(),
            periodId = periodId,
            storedPeriodId = storedPeriodId,
            storedStartMillis = stored?.getTimestamp("periodStartAt")?.toDate()?.time,
            storedXp = if (storedPeriodId == periodId) stored?.getLong("periodXp") else null,
            nowMillis = System.currentTimeMillis()
        )
        val score = buildMap<String, Any> {
            put("periodXp", plan.publishXp)
            // The server's own clock: the security rules measure how fast the score may grow from it.
            put("periodXpAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
            put("periodId", periodId)
            if (plan.freshStart) put("periodStartAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
        }
        try {
            ref.set(profile + score, SetOptions.merge()).await()
        } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
            if (e.code != com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            // A refused score must not keep the name, level and frame stale too: those go on their own.
            runCatching { ref.set(profile, SetOptions.merge()).await() }
            throw e
        }
        return plan.isComplete(periodXp.toLong())
    }

    override suspend fun recordReferralIfEligible(inviterFriendCode: String) {
        if (inviterFriendCode == BotRoomEngine.ROOM_CODE) return
        val uid = requireUid()
        val inviterUid = runCatching { friendCodes.document(inviterFriendCode).get().await().getString("uid") }
            .getOrNull() ?: return
        if (inviterUid == uid) return

        val meRef = users.document(uid)
        runCatching {
            firestore.runTransaction<Unit> { tx ->
                val me = tx.get(meRef)
                // Already attributed (to this inviter or an earlier one) —
                // one attribution per account, first one wins, and this must
                // never let re-opening the same (or a different) invite link
                // reset an already-rewarded relationship.
                if (me.exists() && me.get("invitedByUid") != null) return@runTransaction
                tx.set(
                    meRef,
                    mapOf(
                        "invitedByUid" to inviterUid,
                        "invitedByAtMillis" to System.currentTimeMillis(),
                        // Read by runGrantReferralRewards' query — see
                        // functions/src/index.ts. Stamped false (not simply
                        // left absent) because Firestore's `==` filter can't
                        // match a missing field.
                        "referralRewardGranted" to false
                    ),
                    SetOptions.merge()
                )
            }.await()
        }
    }

    override suspend fun claimPendingRewards(): PendingRewardTotals {
        val uid = requireUid()
        val rewardsRef = users.document(uid).collection(PRIVATE_COLLECTION).document(PENDING_REWARDS_DOC)
        return runCatching {
            firestore.runTransaction<PendingRewardTotals> { tx ->
                val doc = tx.get(rewardsRef)
                @Suppress("UNCHECKED_CAST")
                val pending = doc.get("pending") as? List<Map<String, Any?>> ?: emptyList()
                if (pending.isEmpty()) return@runTransaction PendingRewardTotals()
                // Cleared in the same transaction that reads it: a crash
                // between this commit and the caller applying the reward loses
                // that one reward rather than risking it being read (and
                // applied) twice on the next attempt.
                tx.update(rewardsRef, "pending", emptyList<Map<String, Any?>>())
                fun sum(gold: Boolean, gift: Boolean) = pending
                    .filter { ((it["currency"] as? String) == "gold") == gold && ((it["reason"] as? String) == "admin") == gift }
                    .sumOf { (it["amount"] as? Number)?.toLong() ?: 0L }
                    .coerceIn(0L, 1_000_000L).toInt()
                PendingRewardTotals(
                    xp = sum(gold = false, gift = false), gold = sum(gold = true, gift = false),
                    giftXp = sum(gold = false, gift = true), giftGold = sum(gold = true, gift = true)
                )
            }.await()
        }.getOrDefault(PendingRewardTotals())
    }

    override fun observeLeagueTable(): Flow<LeagueTable> =
        firestoreFlow("leagueTable") { emit, onError ->
            val uid = requireUid()
            val currentWeek = LeaguePeriod.periodIdFor(com.sualtikasifi.cizimhafiza.util.TurkeyTime.today())
            val daysRemaining = LeaguePeriod.daysRemainingIn(com.sualtikasifi.cizimhafiza.util.TurkeyTime.today())

            // Driven off the friends list rather than a query across all
            // users: there is no index that could scope "everyone I am
            // friends with" server-side, and the list is small enough that
            // reading each profile is cheaper than any alternative.
            users.document(uid).collection("friends")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        onError(error)
                        return@addSnapshotListener
                    }
                    ReadMeter.query(ReadMeter.Source.LEAGUE_FRIENDS, snapshot)
                    val friendUids = snapshot?.documents?.map { it.id }.orEmpty()
                    scope.launch {
                        val rows = runCatching {
                            (friendUids + uid).distinct().mapNotNull { memberUid ->
                                val doc = readLeagueProfile(memberUid)
                                if (doc == null || !doc.exists()) return@mapNotNull null
                                // A profile still stamped with last month's
                                // id has simply not played yet this month —
                                // show it at zero rather than dropping the
                                // row, so the table is complete on the first
                                // of the month instead of nearly empty.
                                val storedWeek = doc.getLong("periodId") ?: -1L
                                LeagueEntry(
                                    uid = memberUid,
                                    nickname = doc.getString("nickname").orEmpty().ifBlank { "?" },
                                    periodXp = if (storedWeek == currentWeek) (doc.getLong("periodXp") ?: 0L).toInt() else 0,
                                    level = (doc.getLong("level") ?: 1L).toInt(),
                                    totalXp = maxOf(
                                        (doc.getLong("totalXp") ?: 0L).toInt(),
                                        // A profile that has not published a total yet is at least as far as its level says.
                                        com.sualtikasifi.cizimhafiza.domain.model.PlayerLevel.totalXpForLevel((doc.getLong("level") ?: 1L).toInt())
                                    ),
                                    frameId = doc.getString("frameId") ?: AvatarFrame.DEFAULT.name,
                                    avatarUrl = doc.getString("avatarUrl").orEmpty(),
                                    isMe = memberUid == uid
                                )
                            }
                        }.getOrDefault(emptyList())
                        emit(LeagueTable.rank(rows, daysRemaining, byTotalXp = true))
                    }
                }
        }

    private companion object {
        /** How long a friend's stored name is trusted before it is compared with their live profile again. */
        const val NICKNAME_RECHECK_MS = 24 * 60 * 60_000L
        const val TAG = "FriendRepository"
        /** See profileFetchedAtMillis — long enough to collapse a burst of table opens, short enough that a friend's finished game shows up the same session. */
        const val PROFILE_CACHE_TTL_MILLIS = 30 * 60 * 1000L
        const val PRIVATE_COLLECTION = "private"
        const val DEVICE_DOC = "device"
        const val PENDING_REWARDS_DOC = "pendingRewards"
        const val MIGRATION_DOC = "migration"
        const val MIGRATED_FROM_DOC = "migratedFrom"
    }

    private fun generateFriendCode(): String = (100000..999999).random().toString()
}
