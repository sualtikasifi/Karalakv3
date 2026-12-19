package com.sualtikasifi.cizimhafiza.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * The running totals of XP and gold by [EarnSource] for ONE league month: they start again when the month changes, so the panel
 * reads "this month". Kept as a small JSON string in the settings file (no database, nothing to migrate) and written with the
 * XP / gold themselves, so it cannot drift away from them.
 *
 * Gold that leaves the wallet is counted too ([out], by [GoldSink]), in the same edit as the balance it lowers (EconomyLedger):
 * with both sides in the backup, `balance change = earned - spent` holds for an honest wallet, which is what the server's economy
 * watchdog checks (functions/src/watchdog.ts).
 *
 * It only counts what is earned from now on: an account that has not played since this was added shows nothing for the past.
 */
object EarnLog {
    /** What the log holds: the month it belongs to and the total of each source, for XP and for gold, and each sink of gold. */
    data class Totals(val period: Long, val xp: Map<String, Long>, val gold: Map<String, Long>, val out: Map<String, Long> = emptyMap()) {
        val isEmpty: Boolean get() = xp.isEmpty() && gold.isEmpty() && out.isEmpty()
    }

    val EMPTY = Totals(-1L, emptyMap(), emptyMap())

    fun parse(raw: String?): Totals {
        if (raw.isNullOrBlank()) return EMPTY
        return runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            fun read(name: String): Map<String, Long> =
                (o[name] as? JsonObject)?.mapValues { it.value.jsonPrimitive.longOrNull ?: 0L }.orEmpty().filterValues { it > 0L }
            Totals(o["p"]?.jsonPrimitive?.longOrNull ?: -1L, read("xp"), read("gold"), read("out"))
        }.getOrDefault(EMPTY)
    }

    fun encode(t: Totals): String = buildJsonObject {
        put("p", t.period)
        put("xp", buildJsonObject { t.xp.forEach { (k, v) -> put(k, v) } })
        put("gold", buildJsonObject { t.gold.forEach { (k, v) -> put(k, v) } })
        put("out", buildJsonObject { t.out.forEach { (k, v) -> put(k, v) } })
    }.toString()

    /** [raw] with [amount] of [kind] ("xp" or "gold") added to [source] in [period]; a log of an earlier month starts again. */
    fun add(raw: String?, period: Long, kind: String, source: EarnSource, amount: Int): String {
        if (amount <= 0) return raw.orEmpty()
        val current = thisMonth(raw, period)
        return encode(if (kind == "xp") current.copy(xp = bump(current.xp, source.key, amount)) else current.copy(gold = bump(current.gold, source.key, amount)))
    }

    /** [raw] with [amount] gold that left the wallet through [sink] in [period]; a log of an earlier month starts again. */
    fun addOut(raw: String?, period: Long, sink: GoldSink, amount: Int): String {
        if (amount <= 0) return raw.orEmpty()
        val current = thisMonth(raw, period)
        return encode(current.copy(out = bump(current.out, sink.key, amount)))
    }

    private fun thisMonth(raw: String?, period: Long): Totals = parse(raw).let { if (it.period == period) it else Totals(period, emptyMap(), emptyMap()) }

    private fun bump(m: Map<String, Long>, key: String, amount: Int) = m + (key to (m[key] ?: 0L) + amount)
}

/** Where gold leaves the wallet (EarnLog.out): what the panel and the economy watchdog read as spending. */
enum class GoldSink(val key: String, val label: String) {
    RUNE("rune", "Rün"),
    STORE("store", "Mağaza"),
    JOKER("joker", "Joker"),
    STAKE("stake", "Bahisli düello"),
    GIFT("gift", "Hediye"),
    PENALTY("penalty", "Ceza"),
    OTHER("other", "Diğer");

    companion object {
        fun labelOf(key: String): String = entries.firstOrNull { it.key == key }?.label ?: key
    }
}
