package com.sualtikasifi.cizimhafiza.presentation.reports

/**
 * One finding of the server's economy watchdog, as `econFindings/{id}` stores it (functions/src/watchdog.ts writes it every
 * night; the panel reads it and closes it). [uids] lead with the account the finding is about: the one a punishment falls on.
 */
data class EconFinding(
    val id: String,
    val kind: String,
    val severity: String,
    val title: String,
    val lines: List<String>,
    val uids: List<String>,
    val names: List<String>,
    /** The latest evidence: gold or XP for a wallet, the flow of a pair, accounts for a referral farm, taps for ads. */
    val amount: Long,
    /** A wallet finding's running total since it opened; for the other kinds the same as [amount]. */
    val total: Long,
    val metric: Map<String, Long>,
    val status: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val seenCount: Int,
    val reopenedAt: Long,
    val closedAmount: Long?,
    val note: String,
    val action: String,
    val resolvedAt: Long,
    val resolvedBy: String
) {
    val isOpen: Boolean get() = status == EconWatch.OPEN
    val rank: Int get() = EconWatch.severityRank(severity)
    val subject: String get() = uids.firstOrNull().orEmpty()

    /** The name the watchdog knew for the [i]th account, or the start of its uid. */
    fun nameOf(i: Int): String = names.getOrNull(i).orEmpty().ifBlank { uids.getOrNull(i).orEmpty().take(8) }

    /** What a closing records as the finding's size: the watchdog reopens a closed one only once it has grown past this. */
    val size: Long get() = if (EconWatch.isCumulative(kind)) total else amount
}

/** One of the richest wallets in the summary. */
data class EconWallet(val uid: String, val gold: Long, val name: String)

/** One night of the economy's shape: the gold held, and what came in, went out, was staked and was gifted that night. */
data class EconDay(val day: String, val supply: Long, val accounts: Long, val minted: Long, val burned: Long, val staked: Long, val gifted: Long)

/** `econWatch/summary`: the last run, what is open, and the economy as the backups show it. */
data class EconSummary(
    val lastRunAt: Long,
    val scanned: Map<String, Long>,
    val openHigh: Int,
    val openMedium: Int,
    val openLow: Int,
    val newAlerts: Int,
    val supply: Long,
    val accounts: Long,
    val median: Long,
    val top: List<EconWallet>,
    val minted: Map<String, Long>,
    val burned: Map<String, Long>,
    val staked: Long,
    val gifted: Long,
    val series: List<EconDay>
) {
    val openTotal: Int get() = openHigh + openMedium + openLow
}

/** The watchdog's documents, the labels the panel shows for them and the closing the rules allow, apart from Firestore so they can be tested. */
object EconWatch {
    const val FINDINGS = "econFindings"
    const val SUMMARY = "econWatch/summary"
    const val CONFIG = "econWatch/config"
    const val OPEN = "open"
    const val RESOLVED = "resolved"
    const val DISMISSED = "dismissed"

    /** The longest allow list firestore.rules accepts (econWatch/config.allow). */
    const val MAX_ALLOW = 200
    const val MAX_NOTE = 300

    /** What one accepted invitation paid its inviter (functions referral reward; a referral farm is taken back at this rate). */
    const val REFERRAL_GOLD = 500L

    /** The most a penalty takes back in one go: PlayerAdmin.penalize refuses more. */
    const val MAX_REVOKE = 100_000_000L

    fun severityRank(s: String): Int = when (s) {
        "high" -> 3
        "medium" -> 2
        "low" -> 1
        else -> 0
    }

    fun severityLabel(s: String): String = when (s) {
        "high" -> "Yüksek"
        "medium" -> "Orta"
        "low" -> "Düşük"
        else -> s
    }

    /** Wallet and XP findings add up night after night; the rest are re-measured over a window. */
    fun isCumulative(kind: String): Boolean = kind == "wallet" || kind == "xp"

    fun kindLabel(kind: String): String = when (kind) {
        "wallet" -> "Kaynaksız altın"
        "xp" -> "Kaynaksız XP"
        "pair" -> "Bahis aktarımı"
        "gifts" -> "Tek yönlü hediye"
        "hub" -> "Toplayıcı hesap"
        "referral" -> "Davet çiftliği"
        "league" -> "Lig temposu"
        "ads" -> "Reklam trafiği"
        "devices" -> "Cihaz değiştirme"
        else -> kind
    }

    /** What each kind means and what usually settles it: the panel's one-line guidance under a finding. */
    fun kindAdvice(kind: String): String = when (kind) {
        "wallet" -> "Bakiyesi kayıtlı kazanç ve harcamayla açıklanamayacak kadar arttı: hile ya da değiştirilmiş uygulama. Fazlayı geri al; tekrar ederse ceza ver."
        "xp" -> "XP'si kayıtlı kazancından hızlı arttı. Fazlayı geri al; lig sıralamasını da etkiler."
        "pair" -> "Aynı iki hesap arasında altın hep bir yöne akıyor (yan hesap ya da anlaşmalı düello). Kazanandan geri al, ikisinin de bahislerini kapat."
        "gifts" -> "Bir hesap diğerine karşılıksız çok hediye gönderdi. Tek başına kötü değil; yan hesap şüphesi varsa bahis ve hediyeleri kapat."
        "hub" -> "Birçok hesaptan altın toplayan bir hesap. Yan hesap çiftliği olabilir: toplananı geri al, bahisleri kapat."
        "referral" -> "Davet ettiği hesapların çoğu ödülden sonra oynamadı: sahte davet. Ödülleri geri al."
        "league" -> "Ligde insan temposunun üstünde XP. Kaydına bak; kaynaksız XP de varsa geri al."
        "ads" -> "Bu cihaz kendi reklamlarına çok tıklıyor ya da olağandışı çok ödüllü reklam izliyor. AdMob bunu geçersiz trafik sayabilir; tekrar ederse kilitle."
        "devices" -> "Hesap kısa sürede cihazlar arasında gidip geliyor. Tek başına ceza sebebi değil; başka bulgularla birlikte değerlendir."
        else -> ""
    }

    /** Open first; within that the most serious, then the most recently seen. */
    fun sorted(list: List<EconFinding>): List<EconFinding> =
        list.sortedWith(compareByDescending<EconFinding> { it.isOpen }.thenByDescending { it.rank }.thenByDescending { it.lastSeenAt })

    /**
     * What the panel offers to take back from the finding's subject, as (xp, gold): the unexplained amount of a wallet or XP
     * finding, the flow a pair or a hub received, a referral farm's rewards. Nothing for the kinds a take-back does not fit.
     */
    fun suggestedRevoke(f: EconFinding): Pair<Long, Long> {
        val gold = when (f.kind) {
            "wallet" -> f.total
            "pair", "hub", "gifts" -> f.amount
            // the rewards of the invitees who never came back: the share the watchdog measured, of the month's invites
            "referral" -> Math.round(f.amount * (f.metric["inactivePercent"] ?: 100L) / 100.0) * REFERRAL_GOLD
            else -> 0L
        }
        val xp = if (f.kind == "xp") f.total else 0L
        return xp.coerceIn(0L, MAX_REVOKE) to gold.coerceIn(0L, MAX_REVOKE)
    }

    /** The fields a closing writes on econFindings/{id}: exactly the keys firestore.rules lets the reviewer change. */
    fun closing(status: String, note: String, action: String, closedAmount: Long, by: String, now: Long): Map<String, Any> {
        require(status == RESOLVED || status == DISMISSED) { "status" }
        return mapOf(
            "status" to status,
            "note" to note.trim().take(MAX_NOTE),
            "action" to action.take(60),
            "closedAmount" to closedAmount.coerceAtLeast(0L),
            "resolvedAt" to now,
            "resolvedBy" to by.take(120)
        )
    }

    /** The allow list after [uid] is added or taken off, kept within the rules' limit; null when nothing changes. */
    fun allowAfter(current: List<String>, uid: String, add: Boolean): List<String>? {
        val id = uid.trim()
        if (id.isEmpty() || id.length > 128) return null
        return when {
            add && id in current -> null
            add -> if (current.size >= MAX_ALLOW) null else current + id
            id !in current -> null
            else -> current - id
        }
    }

    // ------------------------------------------------------------ reading

    private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
    private fun Any?.text(): String = this as? String ?: ""
    private fun Any?.strings(): List<String> = (this as? List<*>).orEmpty().map { it as? String ?: "" }
    private fun Any?.numbers(): Map<String, Long> =
        (this as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { it to v.long() } }.toMap()

    fun finding(id: String, d: Map<String, Any?>): EconFinding = EconFinding(
        id = id,
        kind = d["kind"].text(),
        severity = d["severity"].text(),
        title = d["title"].text().ifBlank { id },
        lines = d["lines"].strings().filter { it.isNotBlank() },
        uids = d["uids"].strings().filter { it.isNotBlank() },
        names = d["names"].strings(),
        amount = d["amount"].long(),
        total = if (d.containsKey("total")) d["total"].long() else d["amount"].long(),
        metric = d["metric"].numbers(),
        status = d["status"].text().ifBlank { OPEN },
        firstSeenAt = d["firstSeenAt"].long(),
        lastSeenAt = d["lastSeenAt"].long(),
        seenCount = d["seenCount"].long().toInt(),
        reopenedAt = d["reopenedAt"].long(),
        closedAmount = (d["closedAmount"] as? Number)?.toLong(),
        note = d["note"].text(),
        action = d["action"].text(),
        resolvedAt = d["resolvedAt"].long(),
        resolvedBy = d["resolvedBy"].text()
    )

    fun summary(d: Map<String, Any?>): EconSummary {
        val open = d["open"] as? Map<*, *>
        val supply = d["supply"] as? Map<*, *>
        return EconSummary(
            lastRunAt = d["lastRunAt"].long(),
            scanned = d["scanned"].numbers(),
            openHigh = open?.get("high").long().toInt(),
            openMedium = open?.get("medium").long().toInt(),
            openLow = open?.get("low").long().toInt(),
            newAlerts = d["newAlerts"].long().toInt(),
            supply = supply?.get("gold").long(),
            accounts = supply?.get("accounts").long(),
            median = supply?.get("median").long(),
            top = (supply?.get("top") as? List<*>).orEmpty().mapNotNull { r ->
                val m = r as? Map<*, *> ?: return@mapNotNull null
                EconWallet(m["uid"].text(), m["gold"].long(), m["name"].text()).takeIf { it.uid.isNotEmpty() }
            },
            minted = d["minted"].numbers().filterValues { it > 0L },
            burned = d["burned"].numbers().filterValues { it > 0L },
            staked = d["staked"].long(),
            gifted = d["gifted"].long(),
            series = (d["series"] as? List<*>).orEmpty().mapNotNull { r ->
                val m = r as? Map<*, *> ?: return@mapNotNull null
                EconDay(
                    m["day"].text(), m["supply"].long(), m["accounts"].long(), m["minted"].long(), m["burned"].long(),
                    m["staked"].long(), m["gifted"].long()
                ).takeIf { it.day.isNotEmpty() }
            }.sortedBy { it.day }
        )
    }
}
