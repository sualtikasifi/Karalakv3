package com.sualtikasifi.cizimhafiza.util

import com.google.firebase.firestore.DocumentSnapshot
import com.sualtikasifi.cizimhafiza.domain.model.PenaltyEvidence
import com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice
import com.sualtikasifi.cizimhafiza.domain.model.ViolationReason

/**
 * How a [ViolationNotice] rides on a `penalties/{id}` document: `reasonCode`, `evidence` (a list of `{w: word, s: drawing}`,
 * the drawing in GuessCodec's compact form, which the web game reads too) and `badName`. All optional: an older penalty, or
 * one written without a notice, simply has none and is shown as before.
 */
object ViolationFields {
    /** At most this many drawings go with one penalty: a whole round (ten words), kept light by thinning each drawing. */
    const val MAX_EVIDENCE = 10

    /** Points kept per drawing; a thumbnail needs far fewer than a replay. */
    private const val EVIDENCE_POINTS = 600

    fun of(notice: ViolationNotice?): Map<String, Any> {
        if (notice == null) return emptyMap()
        val out = mutableMapOf<String, Any>("reasonCode" to notice.reason.code)
        val drawings = notice.evidence.filter { e -> e.strokes.any { it.isNotEmpty() } }.take(MAX_EVIDENCE)
        if (drawings.isNotEmpty()) {
            out["evidence"] = drawings.map { mapOf("w" to it.word.take(40), "s" to GuessCodec.encodeStrokes(it.strokes, EVIDENCE_POINTS)) }
        }
        notice.badName?.trim()?.takeIf { it.isNotEmpty() }?.let { out["badName"] = it.take(40) }
        return out
    }

    fun reason(doc: DocumentSnapshot): ViolationReason? = ViolationReason.of(doc.getString("reasonCode"))

    fun evidence(doc: DocumentSnapshot): List<PenaltyEvidence> =
        (doc.get("evidence") as? List<*>).orEmpty().mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val strokes = GuessCodec.decodeStrokes(m["s"] as? String ?: return@mapNotNull null)
            if (strokes.isEmpty()) null else PenaltyEvidence(m["w"] as? String ?: "", strokes)
        }.take(MAX_EVIDENCE)

    fun badName(doc: DocumentSnapshot): String? = doc.getString("badName")?.takeIf { it.isNotBlank() }
}
