package com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs

import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioFormat
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RecentDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.ScenePitch
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.VoicedLine
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Where a ready pack stands: waiting on the "Hazır" page, opened in the studio, finished (made and posted), or thrown
 * away. The finished and the thrown-away ones are kept a while: what the developer used and what they threw away
 * teaches the next packs.
 */
@Serializable
enum class PackStatus { New, Opened, Done, Dismissed }

/** A drawing of the game's pool, kept whole in the pack so the pack still opens after the pool has moved on. */
@Serializable
data class PackDrawing(
    val id: String,
    val word: String,
    val seconds: Int = 0,
    val nickname: String = "",
    val level: Int = 0,
    val frameId: String = "",
    val strokes: List<List<DrawingPoint>> = emptyList(),
    /** Whether its drawer recognised it afterwards (false: what the Düello wants). */
    val correct: Boolean = true
) {
    fun toRecent() = RecentDrawing(id, word, seconds, nickname, level, frameId, strokes, correct)

    companion object {
        fun of(d: RecentDrawing) = PackDrawing(d.id, d.word, d.seconds, d.nickname, d.level, d.frameId, d.strokes, d.correct)
    }
}

/** What the drawing turns into, as the "Tarif" step writes it: the picture prompt for ChatGPT is made of these. */
@Serializable
data class PackReveal(
    val kind: String = "",
    val describe: String = "",
    val parts: String = "",
    val material: String = "",
    /** The one real place the picture is set in ([RealReveal.scene]). */
    val place: String = "",
    val size: String = "",
    val scaleHint: String = "",
    val fixed: String = ""
) {
    val filled: Boolean get() = describe.isNotBlank()
}

/**
 * One video written out before it is made, in the style of the developer's earlier ones: the drawing, everything said
 * and shown, the notes the picture and video prompts are made of, and the post texts. The developer makes the picture
 * in ChatGPT and the clip in Gemini, voices the lines with ElevenLabs in the studio, and puts it together.
 */
@Serializable
data class ContentPack(
    val id: String,
    val createdAt: Long,
    /** A [StudioFormat] name. */
    val format: String,
    /** A [StudioLang] name: the language the video's own words and the post texts are written in. */
    val lang: String = StudioLang.Tr.name,
    /** The idea in a few words, the card's title (Turkish, for the developer). */
    val title: String = "",
    /** Why this drawing and this idea, measured against the earlier videos (Turkish, for the developer). */
    val why: String = "",
    val drawing: PackDrawing? = null,
    /** "Tom Curtis": the line over the top of the video, and other ideas for it. */
    val topLine: String = "",
    val topLineOptions: List<String> = emptyList(),
    /** "Tom Curtis": the word under the card in the video's language (empty: the drawing's own word). */
    val wordLabel: String = "",
    /** "Gerçek Olsaydı": a few ideas for each of Karalak's three lines; the first of each is used. */
    val hooks: List<String> = emptyList(),
    val narrations: List<String> = emptyList(),
    val outros: List<String> = emptyList(),
    val reveal: PackReveal? = null,
    /** The video scene (as the "Sahne" step writes it): the joke in one sentence, and the beats of the eight seconds. */
    val joke: String = "",
    val scene: String = "",
    val caption: String = "",
    val hashtags: String = "",
    /** The title for YouTube Shorts, and the comment the account pins under the video. */
    val ytTitle: String = "",
    val pinned: String = "",
    val status: PackStatus = PackStatus.New,
    val statusAt: Long = 0L,
    /** What writing this pack's batch cost, in US dollars, and the model that wrote it (null: written without the assistant). */
    val costUsd: Double? = null,
    val model: String? = null
) {
    val studioFormat: StudioFormat? get() = StudioFormat.entries.find { it.name == format }
    val studioLang: StudioLang get() = StudioLang.entries.find { it.name == lang } ?: StudioLang.Tr
    val waiting: Boolean get() = status == PackStatus.New || status == PackStatus.Opened

    /** The line that stands for the pack when the next ones are written (what was liked or thrown away). */
    val headline: String get() = topLine.ifBlank { hooks.firstOrNull().orEmpty() }.ifBlank { title }

    /**
     * The drawing's reveal with this pack's notes, lines and scene written onto it. Fields the developer already filled
     * by hand stay as they are, so opening the same pack again never undoes their edits.
     */
    fun applyTo(r: RealReveal, curtis: Boolean): RealReveal {
        var out = r
        reveal?.let { p ->
            out = out.copy(
                kind = out.kind.ifBlank { p.kind }, describe = out.describe.ifBlank { p.describe }, parts = out.parts.ifBlank { p.parts },
                material = out.material.ifBlank { p.material }, scene = out.scene.ifBlank { p.place }, size = out.size.ifBlank { p.size },
                scaleHint = out.scaleHint.ifBlank { p.scaleHint }, fixed = out.fixed.ifBlank { p.fixed }
            )
        }
        if (scene.isNotBlank() && out.motion.isBlank()) {
            val pitch = ScenePitch(joke, scene.take(MOTION_CHARS))
            out = out.copy(pitches = listOf(pitch) + out.pitches.filterNot { it.scene == pitch.scene }, motion = pitch.scene)
        }
        if (curtis) {
            if (out.topLine.isBlank() && topLine.isNotBlank()) out = out.copy(topLine = topLine)
            if (out.topOptions.isEmpty()) out = out.copy(topOptions = (listOf(topLine) + topLineOptions).map { it.trim() }.filter { it.isNotEmpty() }.distinct())
            if (out.wordLabel.isBlank() && wordLabel.isNotBlank()) out = out.copy(wordLabel = wordLabel)
        } else {
            fun line(old: VoicedLine, ideas: List<String>): VoicedLine =
                if (ideas.isEmpty() || old.text.isNotBlank()) old.copy(options = (old.options + ideas).distinct())
                else old.copy(text = ideas.first(), options = (ideas + old.options).distinct(), voice = null, voiceMs = 0L, words = emptyList())
            out = out.copy(hook = line(out.hook, hooks), narration = line(out.narration, narrations), outro = line(out.outro, outros))
        }
        return out
    }

    companion object {
        /** As much of a scene as the studio keeps (see RealReveal.sceneChosen). */
        const val MOTION_CHARS = 1800
    }
}

/** The packs kept on this phone: the ones waiting first, then a few finished and thrown-away ones the next packs learn from. */
object Packs {
    /** The most packs kept at all, and the most waiting at once (more is a list nobody gets through). */
    const val MAX_KEPT = 40
    const val MAX_WAITING = 9

    private val json = Json { ignoreUnknownKeys = true }

    fun waiting(list: List<ContentPack>): List<ContentPack> = list.filter { it.waiting }

    /** [fresh] on top; past [MAX_KEPT] the oldest finished or thrown-away ones go first, the waiting ones last. */
    fun add(list: List<ContentPack>, fresh: List<ContentPack>): List<ContentPack> = prune(fresh + list.filterNot { old -> fresh.any { it.id == old.id } })

    fun prune(list: List<ContentPack>): List<ContentPack> {
        if (list.size <= MAX_KEPT) return list
        val keepWaiting = list.filter { it.waiting }.take(MAX_KEPT)
        val room = MAX_KEPT - keepWaiting.size
        val keepPast = list.filterNot { it.waiting }.sortedByDescending { maxOf(it.statusAt, it.createdAt) }.take(room).map { it.id }.toSet()
        val keep = keepWaiting.map { it.id }.toSet() + keepPast
        return list.filter { it.id in keep }
    }

    fun setStatus(list: List<ContentPack>, id: String, status: PackStatus, now: Long): List<ContentPack> =
        list.map { if (it.id == id && it.status != status) it.copy(status = status, statusAt = now) else it }

    fun encode(list: List<ContentPack>): String = json.encodeToString(ListSerializer(ContentPack.serializer()), list)

    /** What [encode] wrote; anything unreadable is an empty list, never a crash. */
    fun decode(text: String?): List<ContentPack> =
        if (text.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString(ListSerializer(ContentPack.serializer()), text) }.getOrDefault(emptyList())
}

/** The packs on this phone: one JSON file beside the studio's other files (the drawings make it too big for the preferences). */
class PackStore(private val file: File) {
    fun load(): List<ContentPack> = runCatching { if (file.exists()) Packs.decode(file.readText()) else emptyList() }.getOrDefault(emptyList())

    /** Written to a side file first and moved over, so a crash halfway never leaves a broken list. */
    fun save(list: List<ContentPack>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(Packs.encode(list))
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }
}
