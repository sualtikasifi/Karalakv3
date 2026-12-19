package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale

/** One word of the game's word files (app/src/main/assets/words*.json). */
@Serializable
data class WordRow(
    val id: Long,
    val text: String,
    val category: String = "",
    val difficulty: String = "EASY",
    /** False for a word that only makes sense in Turkey (simit seller…): left out of the other languages' videos. */
    val approved: Boolean? = null
)

/**
 * The game's words in its four languages, to put a drawing's word on screen in the video's language whatever language it
 * was played in: a pool round played in English still shows "kedi" in a Turkish video. Words are found by id, or by their
 * text in any of the languages.
 */
class MemoryWords(rows: Map<StudioLang, List<WordRow>>) {
    private val byId: Map<StudioLang, Map<Long, WordRow>> = rows.mapValues { (_, list) -> list.associateBy { it.id } }
    private val idByText: Map<String, Long>

    init {
        val index = HashMap<String, Long>()
        // the video languages in a fixed order: the same text in two files (a loan word) resolves the same way every time
        for (lang in StudioLang.entries) {
            rows[lang]?.forEach { row -> index.putIfAbsent(key(row.text), row.id) }
        }
        idByText = index
    }

    val size: Int get() = byId.values.maxOfOrNull { it.size } ?: 0

    /** The word's text in [lang], or null when that file lacks it or keeps it out of that language. */
    fun word(id: Long, lang: StudioLang): String? {
        val row = byId[lang]?.get(id) ?: return null
        if (lang != StudioLang.Tr && row.approved == false) return null
        return row.text.trim().takeIf { it.isNotEmpty() }
    }

    fun category(id: Long, lang: StudioLang): String = byId[lang]?.get(id)?.category?.trim().orEmpty()

    /** 0 easy, 1 medium, 2 hard (the game's draw time: 5, 7, 10 seconds). */
    fun difficulty(id: Long): Int = when (byId[StudioLang.Tr]?.get(id)?.difficulty ?: byId.values.firstNotNullOfOrNull { it[id] }?.difficulty) {
        "HARD" -> 2
        "MEDIUM" -> 1
        else -> 0
    }

    /** The id of the word written [text] in any of the languages, or null. */
    fun idOf(text: String): Long? = idByText[key(text)]

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(files: Map<StudioLang, String>): MemoryWords =
            MemoryWords(files.mapValues { (_, body) -> runCatching { json.decodeFromString<List<WordRow>>(body) }.getOrDefault(emptyList()) })

        /** The asset file each language's words are in. */
        fun asset(lang: StudioLang): String = if (lang == StudioLang.Tr) "words.json" else "words_${lang.code}.json"

        /** Texts compared without case, accents written two ways, or extra spaces. */
        internal fun key(text: String): String =
            Normalizer.normalize(text.trim(), Normalizer.Form.NFC).replace('\u0130', 'i').lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    }
}
