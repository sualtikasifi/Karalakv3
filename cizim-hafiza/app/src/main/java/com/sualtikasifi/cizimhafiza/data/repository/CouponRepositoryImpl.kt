package com.sualtikasifi.cizimhafiza.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.sualtikasifi.cizimhafiza.domain.model.ChestTier
import com.sualtikasifi.cizimhafiza.domain.model.Coupon
import com.sualtikasifi.cizimhafiza.domain.model.CouponCodes
import com.sualtikasifi.cizimhafiza.domain.model.CouponExistsException
import com.sualtikasifi.cizimhafiza.domain.model.CouponLive
import com.sualtikasifi.cizimhafiza.util.AdminAudit
import com.sualtikasifi.cizimhafiza.domain.model.RedeemResult
import com.sualtikasifi.cizimhafiza.domain.repository.CouponRepository
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * Firestore layout: coupons/{CODE} — { gold, xp, chest, maxUses, usedCount, expiresAt, createdAt } — and
 * coupons/{CODE}/redemptions/{uid} — { redeemedAt }, one per account, which is what stops a code being used twice
 * by the same person. See firestore.rules: the use counter can only go up by one, and only together with that
 * redemption document, so a code cannot be used more often than its [Coupon.maxUses] allows.
 */
class CouponRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : CouponRepository {

    private val coupons get() = firestore.collection("coupons")
    private val liveDoc get() = firestore.collection("config").document("coupons")
    private val prefs by lazy { context.getSharedPreferences("coupons_used", android.content.Context.MODE_PRIVATE) }

    /** The ids (see CouponLive) of the codes used on this phone, so the count of open codes leaves them out. */
    private fun usedIds(): Set<Long> = prefs.getStringSet(USED_KEY, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    private fun rememberUsed(id: Long) {
        if (id <= 0L) return
        // the newest few hundred are plenty: the summary only ever holds the codes still open
        val all = (usedIds() + id).sortedDescending().take(300).map { it.toString() }.toSet()
        prefs.edit().putStringSet(USED_KEY, all).apply()
    }

    private suspend fun requireUid(): String {
        auth.currentUser?.uid?.let { return it }
        return auth.signInAnonymously().await().user?.uid ?: throw IllegalStateException("auth-failed")
    }

    override suspend fun redeem(rawCode: String): RedeemResult {
        val code = CouponCodes.normalize(rawCode) ?: return RedeemResult.Invalid
        return try {
            val uid = requireUid()
            val couponRef = coupons.document(code)
            val redemptionRef = couponRef.collection("redemptions").document(uid)
            firestore.runTransaction<RedeemResult> { tx ->
                val snapshot = tx.get(couponRef)
                if (!snapshot.exists()) return@runTransaction RedeemResult.NotFound
                val coupon = snapshot.toCoupon()
                val now = System.currentTimeMillis()
                if (coupon.expiresAtMillis > 0 && now >= coupon.expiresAtMillis) return@runTransaction RedeemResult.Expired
                if (coupon.usedCount >= coupon.maxUses) return@runTransaction RedeemResult.Exhausted
                if (tx.get(redemptionRef).exists()) {
                    rememberUsed(coupon.createdAtMillis)
                    return@runTransaction RedeemResult.AlreadyUsed
                }
                tx.set(redemptionRef, mapOf("redeemedAt" to now))
                tx.update(couponRef, "usedCount", (coupon.usedCount + 1).toLong())
                RedeemResult.Success(coupon.copy(usedCount = coupon.usedCount + 1))
            }.await().also { if (it is RedeemResult.Success) rememberUsed(it.coupon.createdAtMillis) }
        } catch (e: Exception) {
            RedeemResult.NetworkError
        }
    }

    override suspend fun find(code: String): Result<Coupon?> = runCatching {
        requireUid()
        val snapshot = coupons.document(code).get().await()
        if (snapshot.exists()) snapshot.toCoupon() else null
    }

    override suspend fun create(coupon: Coupon): Result<Unit> = runCatching {
        requireUid()
        val ref = coupons.document(coupon.code)
        val by = auth.currentUser?.email
        firestore.runTransaction { tx ->
            // inside the transaction, so two creations of the same name cannot both pass the check
            if (tx.get(ref).exists()) throw CouponExistsException(coupon.code)
            tx.set(
                ref,
                mapOf(
                    "gold" to coupon.gold.toLong(),
                    "xp" to coupon.xp.toLong(),
                    "chestSilver" to (coupon.chests[ChestTier.SILVER] ?: 0).toLong(),
                    "chestGold" to (coupon.chests[ChestTier.GOLD] ?: 0).toLong(),
                    "chestRare" to (coupon.chests[ChestTier.RARE] ?: 0).toLong(),
                    "maxUses" to coupon.maxUses.toLong(),
                    "usedCount" to 0L,
                    "expiresAt" to coupon.expiresAtMillis,
                    "createdAt" to System.currentTimeMillis()
                ) + (if (coupon.source.isNotBlank()) mapOf("source" to coupon.source.trim().take(60)) else emptyMap())
            )
            AdminAudit.add(firestore, tx, by, "coupon-create", coupon.code, couponSummary(coupon))
        }.await()
        // the players' count of open codes goes up at once, not at the next hourly job
        publishLive()
        Unit
    }

    private fun liveEntries(raw: List<*>): List<CouponLive.Entry> = raw.mapNotNull { e ->
        val m = e as? Map<*, *> ?: return@mapNotNull null
        val id = (m["id"] as? Number)?.toLong() ?: return@mapNotNull null
        CouponLive.Entry(id, (m["e"] as? Number)?.toLong() ?: 0L)
    }

    override fun cachedLiveCount(): Int? {
        val raw = prefs.getString(LIVE_CACHE_KEY, null) ?: return null
        val entries = raw.split(',').filter { it.isNotBlank() }.mapNotNull { part ->
            val bits = part.split(':')
            val id = bits.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            CouponLive.Entry(id, bits.getOrNull(1)?.toLongOrNull() ?: 0L)
        }
        return CouponLive.count(entries, usedIds(), System.currentTimeMillis())
    }

    override suspend fun liveCount(): Int? = runCatching {
        requireUid()
        val snap = liveDoc.get().await()
        val entries = liveEntries((snap.get("live") as? List<*>).orEmpty())
        prefs.edit().putString(LIVE_CACHE_KEY, entries.joinToString(",") { "${it.id}:${it.expiresAt}" }).apply()
        CouponLive.count(entries, usedIds(), System.currentTimeMillis())
    }.getOrNull()

    override suspend fun publishLive(): Result<Unit> = runCatching {
        requireUid()
        val all = coupons.limit(1000).get().await().documents.map { it.toCoupon() }
        val live = CouponLive.entries(all, System.currentTimeMillis()).map { mapOf("id" to it.id, "e" to it.expiresAt) }
        liveDoc.set(mapOf("live" to live, "updatedAt" to System.currentTimeMillis())).await()
        Unit
    }

    override suspend fun recent(limit: Int): Result<List<Coupon>> = runCatching {
        coupons.orderBy("createdAt", Query.Direction.DESCENDING).limit(limit.toLong()).get().await()
            .documents.map { it.toCoupon() }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toCoupon() = Coupon(
        code = id,
        gold = (getLong("gold") ?: 0L).toInt().coerceIn(0, CouponCodes.MAX_GOLD),
        xp = (getLong("xp") ?: 0L).toInt().coerceIn(0, CouponCodes.MAX_XP),
        chests = buildMap {
            val silver = (getLong("chestSilver") ?: 0L).toInt().coerceIn(0, CouponCodes.MAX_CHESTS)
            val gold = (getLong("chestGold") ?: 0L).toInt().coerceIn(0, CouponCodes.MAX_CHESTS)
            val rare = (getLong("chestRare") ?: 0L).toInt().coerceIn(0, CouponCodes.MAX_CHESTS)
            if (silver > 0) put(ChestTier.SILVER, silver)
            if (gold > 0) put(ChestTier.GOLD, gold)
            if (rare > 0) put(ChestTier.RARE, rare)
        },
        maxUses = (getLong("maxUses") ?: 1L).toInt(),
        usedCount = (getLong("usedCount") ?: 0L).toInt(),
        expiresAtMillis = getLong("expiresAt") ?: 0L,
        source = getString("source").orEmpty(),
        createdAtMillis = getLong("createdAt") ?: 0L
    )
}

private const val USED_KEY = "ids"
private const val LIVE_CACHE_KEY = "live_cache"

/** One line for the audit log: what a code gives, how many may use it and until when. */
internal fun couponSummary(c: Coupon): String {
    val reward = listOfNotNull(
        c.gold.takeIf { it > 0 }?.let { "$it altın" },
        c.xp.takeIf { it > 0 }?.let { "$it XP" },
        c.chests[ChestTier.SILVER]?.let { "$it Çırak kasa" },
        c.chests[ChestTier.GOLD]?.let { "$it Sanatçı kasa" },
        c.chests[ChestTier.RARE]?.let { "$it Sürpriz kasa" }
    ).joinToString(" + ").ifEmpty { "ödülsüz" }
    val until = if (c.expiresAtMillis > 0) java.time.Instant.ofEpochMilli(c.expiresAtMillis).toString().take(16).replace('T', ' ') + " UTC" else "süresiz"
    return "$reward · ${c.maxUses} kişi · $until" + if (c.source.isNotBlank()) " · ${c.source}" else ""
}
