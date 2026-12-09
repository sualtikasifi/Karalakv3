package com.sualtikasifi.cizimhafiza.presentation.reports.console

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** One thing the developer taught the assistant (a rule, a preference, a lesson about ads). */
data class MemoryNote(val text: String, val at: Long) {
    val id: String get() = at.toString()
}

/**
 * What the developer has taught the assistant in the dashboard chat. Every request to the model carries these notes (the
 * client appends [block] to the system text), so the chat, the plans and the video studio's voice-over and captions all
 * follow the same lessons.
 */
object AiMemory {
    const val MAX_NOTES = 60
    const val MAX_NOTE_CHARS = 600
    /** The most the notes may add to one request. */
    private const val MAX_BLOCK_CHARS = 8000

    @Volatile private var notes: List<MemoryNote> = emptyList()

    fun set(list: List<MemoryNote>) { notes = list }

    /** Added at the end of the system text; empty when nothing has been taught yet. */
    fun block(): String = block(notes)

    internal fun block(list: List<MemoryNote>): String {
        if (list.isEmpty()) return ""
        val sb = StringBuilder("\n\n## Geliştiricinin sana öğrettikleri (kalıcı eğitim notları)\n")
        sb.append("Bunlar geliştiricinin seni eğittiği kurallar ve derslerdir. Seslendirme, altyazı, gönderi ve plan yazarken hepsine uy; ")
        sb.append("bir not diğeriyle çelişirse yenisi (listede daha aşağıda olan) geçerlidir.\n")
        // newest notes survive when the block has to be cut
        val kept = ArrayDeque<String>()
        var size = sb.length
        for (n in list.sortedByDescending { it.at }) {
            val line = "- " + n.text.replace('\n', ' ').take(MAX_NOTE_CHARS) + "\n"
            if (size + line.length > MAX_BLOCK_CHARS) break
            kept.addFirst(line); size += line.length
        }
        kept.forEach { sb.append(it) }
        return sb.toString()
    }

    fun toJson(list: List<MemoryNote>): String {
        val arr: JsonArray = buildJsonArray { list.forEach { n -> addJsonObject { put("text", n.text); put("at", n.at) } } }
        return arr.toString()
    }

    fun fromJson(raw: String?): List<MemoryNote> = runCatching {
        Json.parseToJsonElement(raw ?: "[]").jsonArray.mapNotNull { e ->
            val o = e.jsonObject
            MemoryNote(o["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null, o["at"]?.jsonPrimitive?.longOrNull ?: 0L)
        }
    }.getOrDefault(emptyList())

    /** The newest [MAX_NOTES], oldest first. */
    fun tidy(list: List<MemoryNote>): List<MemoryNote> =
        list.distinctBy { it.id }.sortedByDescending { it.at }.take(MAX_NOTES).sortedBy { it.at }
}
