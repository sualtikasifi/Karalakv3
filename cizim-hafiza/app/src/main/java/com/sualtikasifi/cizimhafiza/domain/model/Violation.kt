package com.sualtikasifi.cizimhafiza.domain.model

/**
 * Why a penalty was given, picked by the reviewer from a fixed list in the developer panel and shown to the player when the
 * penalty reaches them. [code] is what the penalty document stores (`reasonCode`), so it must never change once shipped;
 * [panelLabel] is the reviewer's short Turkish name for it. The player sees the translated sentence (see ViolationTexts).
 */
enum class ViolationReason(val code: String, val panelLabel: String) {
    WRITTEN("written", "Kelimeyi yazdı"),
    LETTERS("letters", "Harf / rakam kullandı"),
    SEXUAL("sexual", "Cinsel / müstehcen"),
    PROFANITY("profanity", "Küfür / argo / hakaret"),
    HATE("hate", "Nefret / ayrımcılık"),
    VIOLENCE("violence", "Şiddet / rahatsız edici"),
    SCRIBBLE("scribble", "Anlamsız karalama"),
    EMPTY("empty", "Boş / alakasız çizim"),
    PERSONAL("personal", "Kişisel bilgi / reklam"),
    NAME("name", "Uygunsuz kullanıcı adı"),
    /** Gold or XP gained unfairly: what the economy watchdog's findings are punished with (functions/src/watchdog.ts). */
    CHEAT("cheat", "Hile / haksız kazanç");

    companion object {
        fun of(code: String?): ViolationReason? = entries.firstOrNull { it.code == code }

        /** The reviewer's starting pick for a player report, so upholding one is a single tap in the common case. */
        fun forReport(reason: DrawingReportReason): ViolationReason = when (reason) {
            DrawingReportReason.WRITTEN -> WRITTEN
            DrawingReportReason.OFFENSIVE -> PROFANITY
            DrawingReportReason.MEANINGLESS -> SCRIBBLE
        }
    }
}

/** One offending drawing shown to the player with their penalty: the word they were given and what they drew for it. */
data class PenaltyEvidence(val word: String, val strokes: List<DrawingStroke>)

/**
 * What the reviewer attaches to a penalty so the player learns why: the [reason], the drawings they picked (all, some or one)
 * and, when the name itself was the problem, the [badName]. Written with the penalty by the panel (see ViolationFields).
 */
data class ViolationNotice(
    val reason: ViolationReason,
    val evidence: List<PenaltyEvidence> = emptyList(),
    val badName: String? = null
)
