package com.sualtikasifi.cizimhafiza.presentation.reports

import android.content.Context
import android.content.res.Configuration
import com.sualtikasifi.cizimhafiza.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/** What the translator wrote: a text for each language asked, what it cost, and which ones still run over the limits. */
data class Translation(val texts: Map<String, PushText>, val costUsd: Double?, val tooLong: List<String>)

/**
 * "4 dile çevir" in the panel's forms (the home-screen notice, the push): the developer writes one language, the other
 * three are filled in, in the game's own words, and wait in their fields to be read and corrected before anything is
 * sent. The AI is the developer's own key on this phone ([PanelAi]); nothing runs anywhere until the button is pressed.
 */
object PanelTranslate {
    /** The game's languages, in the order the forms show them. */
    val LANGS = listOf("tr", "en", "pt", "es")

    fun name(lang: String): String = when (lang) {
        "tr" -> "Türkçe"; "en" -> "İngilizce"; "pt" -> "Portekizce"; "es" -> "İspanyolca"; else -> lang
    }

    private fun english(lang: String): String = when (lang) {
        "tr" -> "Turkish"; "en" -> "English"; "pt" -> "Brazilian Portuguese"; "es" -> "Spanish"; else -> lang
    }

    /** The app's own names for its modes and things, so "Düello" becomes what the English app calls it, not a synonym. */
    private val GLOSSARY = listOf(
        R.string.quick_match_title, R.string.duel_play_title_generic, R.string.menu_play_online, R.string.daily_challenge_title,
        R.string.menu_league, R.string.menu_levels, R.string.chest_ready_channel_name, R.string.chests_reward_gold_label,
        R.string.joker_reward_label, R.string.rune_screen_title, R.string.store_title, R.string.menu_achievements,
        R.string.menu_friends, R.string.tool_pen, R.string.avatar_frame_section
    )

    /** One line per term, its four languages side by side, read from the app's own texts. */
    fun glossary(context: Context): List<List<String>> {
        val res = LANGS.map { lang ->
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale(lang)) }
            context.createConfigurationContext(config).resources
        }
        return GLOSSARY.mapNotNull { id -> runCatching { res.map { it.getString(id) } }.getOrNull() }
    }

    fun system(glossary: List<List<String>>): String = buildString {
        append("You localize short texts for Karalak, a casual mobile drawing-and-guessing game: one player draws a word, ")
        append("the others guess it. The texts are pushes and home-screen notices that players read on their phones.\n")
        append("Write each one as a native copywriter for that market would: natural, warm, playful and short. Keep the ")
        append("meaning, the facts (numbers, dates, times, rewards) and the call to action exactly; keep emojis and the name ")
        append("Karalak as they are. Talk to the player informally, as the app does (Turkish \"sen\", Portuguese \"você\", ")
        append("Spanish \"tú\"). Do not add anything that is not in the source.\n")
        if (glossary.isNotEmpty()) {
            append("Use the game's own terms exactly (Turkish | English | Portuguese | Spanish):\n")
            glossary.forEach { append("- ").append(it.joinToString(" | ")).append('\n') }
        }
        append("Answer with one JSON object only, no other text.")
    }

    fun prompt(from: String, source: PushText, to: List<String>, maxTitle: Int, maxBody: Int): String = buildString {
        append("Source language: ").append(english(from)).append('\n')
        append("Title: ").append(source.title.trim().ifEmpty { "(none)" }).append('\n')
        append("Text: ").append(source.body.trim().ifEmpty { "(none)" }).append("\n\n")
        append("Translate into: ").append(to.joinToString(", ") { "${english(it)} (\"$it\")" }).append(".\n")
        append("Limits: a title at most $maxTitle characters, a text at most $maxBody characters; shorten the wording rather ")
        append("than drop meaning. Where the source has no title (or no text), leave that one empty.\n")
        append("Answer: {")
        append(to.joinToString(", ") { "\"$it\": {\"title\": \"…\", \"body\": \"…\"}" })
        append("}")
    }

    /** The texts in the answer, one for each language asked; null when the answer is not that JSON or misses a language. */
    fun parse(raw: String, to: List<String>): Map<String, PushText>? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = runCatching { Json.parseToJsonElement(raw.substring(start, end + 1)).jsonObject }.getOrNull() ?: return null
        val out = LinkedHashMap<String, PushText>()
        for (lang in to) {
            val o = root[lang] as? JsonObject ?: return null
            fun field(name: String) = (o[name])?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }.orEmpty().trim()
            out[lang] = PushText(field("title"), field("body"))
        }
        return out
    }

    /** "İngilizce başlık 64/60" for each text over its limit. */
    fun tooLong(texts: Map<String, PushText>, maxTitle: Int, maxBody: Int): List<String> = texts.flatMap { (lang, t) ->
        listOfNotNull(
            if (t.title.length > maxTitle) "${name(lang)} başlık ${t.title.length}/$maxTitle" else null,
            if (t.body.length > maxBody) "${name(lang)} metin ${t.body.length}/$maxBody" else null
        )
    }

    /** The languages to fill from [from]: the game's other three. */
    fun targets(from: String): List<String> = LANGS.filter { it != from }

    /**
     * Translates [source] (written in [from]) into the other three languages. A text that comes back over its limit is
     * sent back once to be shortened; what is still too long after that is returned anyway, named in [Translation.tooLong],
     * for the developer to cut by hand.
     */
    suspend fun run(context: Context, from: String, source: PushText, maxTitle: Int, maxBody: Int): Result<Translation> {
        if (source.title.isBlank() && source.body.isBlank()) return Result.failure(IllegalStateException("Önce ${name(from)} metni yaz."))
        val to = targets(from)
        val system = system(runCatching { glossary(context) }.getOrDefault(emptyList()))
        val first = PanelAi.ask(context, system, prompt(from, source, to, maxTitle, maxBody), json = true, temperature = 0.3, maxTokens = 1500)
            .getOrElse { return Result.failure(it) }
        var texts = parse(first.text, to) ?: return Result.failure(IllegalStateException("Yapay zekânın cevabı okunamadı; bir daha dene."))
        var cost = first.costUsd
        val long = texts.filter { (_, t) -> t.title.length > maxTitle || t.body.length > maxBody }
        if (long.isNotEmpty()) {
            val again = buildString {
                append("These came out too long. Shorten each to at most $maxTitle characters for the title and $maxBody for the text, ")
                append("keeping the meaning and the facts. Answer in the same JSON shape with only these languages.\n")
                long.forEach { (lang, t) -> append("\"$lang\": title (${t.title.length}): ${t.title} | text (${t.body.length}): ${t.body}\n") }
            }
            PanelAi.ask(context, system, again, json = true, temperature = 0.2, maxTokens = 1200).onSuccess { a ->
                parse(a.text, long.keys.toList())?.let { shorter -> texts = texts + shorter }
                cost = listOfNotNull(cost, a.costUsd).takeIf { it.isNotEmpty() }?.sum()
            }
        }
        // a source with no title gets none back, whatever the model wrote there
        texts = texts.mapValues { (_, t) -> PushText(if (source.title.isBlank()) "" else t.title, if (source.body.isBlank()) "" else t.body) }
        return Result.success(Translation(texts, cost, tooLong(texts, maxTitle, maxBody)))
    }

    /** The line the form shows once the texts are in. */
    fun doneMessage(from: String, t: Translation): String {
        val filled = t.texts.keys.joinToString(", ") { name(it) }
        val cost = t.costUsd?.let { " (maliyet ${"$"}${String.format(Locale.US, "%.4f", it)})" }.orEmpty()
        return if (t.tooLong.isEmpty()) "${name(from)} metinden yazıldı: $filled$cost. Göndermeden önce oku ve gerekiyorsa düzelt."
        else "Yazıldı$cost, ama sınırı aşıyor: ${t.tooLong.joinToString(", ")}. Kısaltmadan gönderilemez."
    }
}
