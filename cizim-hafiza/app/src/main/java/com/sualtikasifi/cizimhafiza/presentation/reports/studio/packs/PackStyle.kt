package com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.MEMORY_LOG
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.PublishEntry
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioFormat
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.TOM_CURTIS_LOG
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.LibraryItem
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PostStats
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.SocialPlatform
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.VideoPost
import kotlin.math.floor

/** What the next packs are about: the developer's own mix of formats, or one format only. */
enum class PackChoice(val title: String) {
    Mixed("Geçmişime göre"),
    Curtis("Tom Curtis"),
    Real("Gerçek Olsaydı"),
    Duel("Düello")
}

/** One earlier video as the assistant is shown it: what it said and showed, and how it did once posted. */
data class StyleExample(
    /** "Tom Curtis" or "Gerçek Olsaydı". */
    val format: String,
    val word: String,
    /** The line over the top (Tom Curtis) or the spoken hook (Gerçek Olsaydı). */
    val hook: String,
    val narration: String = "",
    val outro: String = "",
    val scene: String = "",
    val posts: Int = 0,
    val views: Int = 0,
    val hold3s: Int = 0,
    val finished: Int = 0,
    val shares: Int = 0,
    val installs: Int = 0,
    val at: Long = 0L
) {
    /** Whether its numbers are worth comparing (see [PostStats.MIN_VIEWS]). */
    val measured: Boolean get() = views >= PostStats.MIN_VIEWS
}

/**
 * The developer's earlier videos, read for the next packs: which formats they make, what the best of them said and how
 * they did, the words already used, and which ready packs they used or threw away.
 */
data class StyleProfile(
    /** Videos in the log (made, not drafts), and how many of them were posted. */
    val made: Int = 0,
    val posted: Int = 0,
    /** The last [PackStyle.WINDOW] made videos by the log's format names, the most made first. */
    val byFormat: List<Pair<String, Int>> = emptyList(),
    /** The library's videos, the best result first (unmeasured ones after, newest first). */
    val examples: List<StyleExample> = emptyList(),
    val bestHooks: List<PostStats.HookResult> = emptyList(),
    /** Installs per thousand views, by platform, where there are views enough to say. */
    val perThousand: List<Pair<SocialPlatform, Int>> = emptyList(),
    /** Words a video was already about (or a pack was already written for), as [StudioCopy.normalize] gives them. */
    val usedWords: Set<String> = emptySet(),
    /** Lines of packs the developer used, and of those they threw away, the latest first. */
    val liked: List<String> = emptyList(),
    val disliked: List<String> = emptyList(),
    /** "Tom Curtis": the series on the tag, and the episode the next video gets. */
    val series: String = "",
    val nextCurtisEpisode: Int = 1,
    /** How many of the library's videos have their results typed in. */
    val measuredVideos: Int = 0
) {
    val empty: Boolean get() = made == 0 && examples.isEmpty()
}

/** Reads the earlier videos into a [StyleProfile], decides the formats of the next packs, and puts the profile in words. */
object PackStyle {
    /** The last videos the mix of formats is read from. */
    const val WINDOW = 30
    const val EXAMPLES = 6
    const val HOOKS = 5
    /** Lines of used and of thrown-away packs shown to the assistant. */
    const val TASTE = 6
    /** A scene is cut to this many characters in the prompt: the gist is enough to keep the style. */
    private const val SCENE_CHARS = 160

    /** The studio format a line of the log stands for; null for one no pack is made of (the story picture). */
    fun formatOf(logName: String): StudioFormat? = when (logName.trim()) {
        TOM_CURTIS_LOG -> StudioFormat.TomCurtis
        "Gerçek Olsaydı-Organik" -> StudioFormat.RealOrganic
        "Gerçek Olsaydı-Ad", "Gerçek Olsaydı" -> StudioFormat.RealLife
        "Düello-Organik" -> StudioFormat.ForgotOrganic
        "Düello" -> StudioFormat.Forgot
        MEMORY_LOG -> StudioFormat.Memory
        else -> null
    }

    /** Whether a library piece was made as a "Tom Curtis" video: it has the line over the top or comments, and no spoken lines. */
    private fun isCurtis(item: LibraryItem): Boolean {
        val r = item.reveal
        return r.topLine.isNotBlank() || r.comments.isNotEmpty() || (r.hook.text.isBlank() && r.narration.text.isBlank() && r.outro.text.isBlank())
    }

    /** A piece's postings with the hook filled in: a "Tom Curtis" post kept no spoken hook, its line over the top stands for it. */
    private fun postsOf(item: LibraryItem): List<VideoPost> {
        val line = item.reveal.hook.text.trim().ifBlank { item.reveal.topLine.trim() }
        return item.posts.map { if (it.hook.isBlank() && line.isNotEmpty()) it.copy(hook = line) else it }
    }

    private fun example(item: LibraryItem): StyleExample {
        val r = item.reveal
        val posts = postsOf(item)
        val views = posts.sumOf { it.views }
        fun weighted(of: (VideoPost) -> Int): Int = if (views <= 0) 0 else (posts.sumOf { of(it).toLong() * it.views } / views).toInt()
        val curtis = isCurtis(item)
        return StyleExample(
            format = if (curtis) TOM_CURTIS_LOG else "Gerçek Olsaydı",
            word = item.drawing.word.trim(),
            hook = if (curtis) r.topLine.trim() else r.hook.text.trim(),
            narration = if (curtis) "" else r.narration.text.trim(),
            outro = if (curtis) "" else r.outro.text.trim(),
            scene = r.motion.trim(),
            posts = posts.size,
            views = views,
            hold3s = weighted { it.hold3s },
            finished = weighted { it.finished },
            shares = posts.sumOf { it.shares },
            installs = posts.sumOf { it.installs },
            at = item.savedAt
        )
    }

    fun profile(
        log: List<PublishEntry>,
        library: List<LibraryItem>,
        packs: List<ContentPack>,
        series: String,
        curtisLastEpisode: Int
    ): StyleProfile {
        val made = log.filter { !it.draft }
        val recent = made.sortedByDescending { it.madeAt }.take(WINDOW)
        val byFormat = recent.groupingBy { it.format }.eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        val all = library.map(::example).filter { it.hook.isNotBlank() || it.scene.isNotBlank() }
        val examples = all.filter { it.measured }.sortedWith(
            compareByDescending<StyleExample> { it.hold3s }.thenByDescending { it.installs }.thenByDescending { it.views }
        ) + all.filterNot { it.measured }.sortedByDescending { it.at }
        val posts = library.flatMap(::postsOf)
        // the subject of a video is its word for the formats made of one drawing; "Hafıza Testi" shows many, none of them the subject
        val logWords = made.filter { formatOf(it.format)?.let { f -> f != StudioFormat.Memory } == true }
            .flatMap { it.label.split(',') }
        val words = (logWords + library.map { it.drawing.word } + packs.mapNotNull { it.drawing?.word })
            .map { StudioCopy.normalize(it) }.filter { it.isNotEmpty() && it != "cizimler" }.toSet()
        fun lines(of: List<ContentPack>) = of.sortedByDescending { maxOf(it.statusAt, it.createdAt) }.map { it.headline.trim() }.filter { it.isNotEmpty() }.distinct().take(TASTE)
        return StyleProfile(
            made = made.size,
            posted = made.count { it.published },
            byFormat = byFormat,
            examples = examples.take(EXAMPLES),
            bestHooks = PostStats.bestHooks(posts).take(HOOKS),
            perThousand = SocialPlatform.entries.mapNotNull { p -> PostStats.installsPerThousand(posts, p)?.let { p to it } },
            usedWords = words,
            liked = lines(packs.filter { it.status == PackStatus.Opened || it.status == PackStatus.Done }),
            disliked = lines(packs.filter { it.status == PackStatus.Dismissed }),
            series = series.trim(),
            nextCurtisEpisode = curtisLastEpisode.coerceAtLeast(0) + 1,
            measuredVideos = all.count { it.measured }
        )
    }

    /**
     * The formats of the next [count] packs. [PackChoice.Mixed] follows the developer's own mix over the last [WINDOW]
     * videos (the formats made of one drawing, shared out by largest remainder, the most made first), and is all
     * "Tom Curtis" with no such video yet. "Hafıza Testi" is never a slot: its pack is made without the assistant.
     */
    fun slots(choice: PackChoice, profile: StyleProfile, count: Int): List<StudioFormat> {
        val n = count.coerceAtLeast(1)
        val counts = profile.byFormat.mapNotNull { (name, c) -> formatOf(name)?.takeIf { it != StudioFormat.Memory }?.let { it to c } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        fun most(a: StudioFormat, b: StudioFormat) = if ((counts[b] ?: 0) > (counts[a] ?: 0)) b else a
        return when (choice) {
            PackChoice.Curtis -> List(n) { StudioFormat.TomCurtis }
            PackChoice.Real -> List(n) { most(StudioFormat.RealOrganic, StudioFormat.RealLife) }
            PackChoice.Duel -> List(n) { most(StudioFormat.ForgotOrganic, StudioFormat.Forgot) }
            PackChoice.Mixed -> {
                if (counts.isEmpty()) return List(n) { StudioFormat.TomCurtis }
                val total = counts.values.sum().toDouble()
                val order = counts.entries.sortedWith(compareByDescending<Map.Entry<StudioFormat, Int>> { it.value }.thenBy { it.key.ordinal }).map { it.key }
                val quota = order.associateWith { counts.getValue(it) * n / total }
                val given = order.associateWith { floor(quota.getValue(it)).toInt() }.toMutableMap()
                var left = n - given.values.sum()
                for (f in order.sortedByDescending { quota.getValue(it) - floor(quota.getValue(it)) }) {
                    if (left == 0) break
                    given[f] = given.getValue(f) + 1
                    left--
                }
                order.flatMap { f -> List(given.getValue(f)) { f } }
            }
        }
    }

    private fun quote(s: String) = "“" + s.trim().replace('\n', ' ') + "”"

    private fun numbers(e: StyleExample): String =
        if (!e.measured) "henüz sonucu girilmedi"
        else listOfNotNull(
            "${e.views} izlenme",
            "%${e.hold3s} 3. saniyede kaldı",
            "%${e.finished} sonuna kadar izledi",
            e.shares.takeIf { it > 0 }?.let { "$it paylaşım" },
            "${e.installs} kurulum"
        ).joinToString(", ")

    /** The profile as the assistant reads it (Turkish, like the studio's other prompts). */
    fun prompt(p: StyleProfile): String = buildString {
        append("GEÇMİŞ VİDEOLARIN (yeni paketler bunların tarzında olacak):\n")
        if (p.empty) {
            append("- Henüz kayıtlı video yok: serinin kurallarına göre, en güçlü hâliyle yaz.\n")
        } else {
            append("- Yapılan ").append(p.made).append(" video, paylaşılan ").append(p.posted).append(". ")
            if (p.byFormat.isNotEmpty()) append("Son ").append(WINDOW).append(" videonun dağılımı: ").append(p.byFormat.joinToString(", ") { "${it.first} ${it.second}" }).append('.')
            append('\n')
        }
        if (p.series.isNotEmpty()) append("- Tom Curtis serisinin etiketi: ").append(quote(p.series)).append(", sıradaki bölüm ").append(p.nextCurtisEpisode).append(".\n")
        if (p.bestHooks.isNotEmpty()) {
            append("- En çok tutan kancalar (3. saniyede kalan izleyici, izlenmeyle ağırlıklı; en iyisi başta):\n")
            p.bestHooks.forEach { h -> append("  • ").append(quote(h.hook)).append(" — %").append(h.hold3s).append(" 3. sn, %").append(h.finished).append(" sonuna kadar, ").append(h.views).append(" izlenme, ").append(h.installs).append(" kurulum\n") }
        }
        if (p.examples.isNotEmpty()) {
            append("- Örnek videolar (sonucu en iyi olan önce):\n")
            p.examples.forEach { e ->
                append("  • ").append(e.format).append(" · ").append(quote(e.word))
                if (e.hook.isNotEmpty()) append(" · kanca: ").append(quote(e.hook))
                if (e.narration.isNotEmpty()) append(" · anlatıcı: ").append(quote(e.narration))
                if (e.outro.isNotEmpty()) append(" · kapanış: ").append(quote(e.outro))
                if (e.scene.isNotEmpty()) append(" · sahne: ").append(quote(e.scene.take(SCENE_CHARS) + if (e.scene.length > SCENE_CHARS) "…" else ""))
                append(" · ").append(numbers(e)).append('\n')
            }
        }
        if (p.perThousand.isNotEmpty()) append("- Bin izlenmede kurulum: ").append(p.perThousand.joinToString(", ") { "${it.first.label} ${it.second}" }).append(".\n")
        if (p.liked.isNotEmpty()) append("- Geliştiricinin seçip kullandığı paketlerin satırları (bu tona yakın dur): ").append(p.liked.joinToString("; ") { quote(it) }).append('\n')
        if (p.disliked.isNotEmpty()) append("- Geliştiricinin silip beğenmediği paket satırları (bunlara BENZEME): ").append(p.disliked.joinToString("; ") { quote(it) }).append('\n')
        if (!p.empty) append("Bu videoların tonunu, uzunluğunu ve espri tarzını sürdür; sonucu iyi olanlara daha çok yaslan. Hiçbir satırı kopyalama ya da küçük bir değişiklikle tekrarlama: her paket yeni ve farklı olsun.\n")
    }

    /** The profile in a few lines for the page, so the developer sees what the packs are written from. */
    fun summary(p: StyleProfile): List<String> = buildList {
        if (p.empty) {
            add("Henüz kayıtlı video yok: paketler serilerin kurallarıyla yazılır. Videolarını yapıp Geçmiş'e kaydettikçe kendi tarzına göre yazılır.")
        } else {
            add("Okunan: ${p.made} video (${p.posted} paylaşılmış)" + if (p.byFormat.isNotEmpty()) " · son $WINDOW: " + p.byFormat.joinToString(", ") { "${it.first} ${it.second}" } else "")
            p.bestHooks.firstOrNull()?.let { add("En iyi tutan kanca: ${quote(it.hook)} · 3. saniyede %${it.hold3s}") }
            if (p.perThousand.isNotEmpty()) add("Bin izlenmede kurulum: " + p.perThousand.joinToString(" · ") { "${it.first.label} ${it.second}" })
            add(
                if (p.measuredVideos == 0) "Sonucu girilmiş video yok: Kütüphane'de videonun gönderisine izlenme ve 3. saniye oranını yazarsan paketler neyin tuttuğunu öğrenir."
                else "Sonucu girilmiş ${p.measuredVideos} video örnek alınır."
            )
        }
        if (p.usedWords.isNotEmpty()) add("Kullanılmış ${p.usedWords.size} kelime yeniden seçilmez.")
        if (p.liked.isNotEmpty() || p.disliked.isNotEmpty()) add("Kullandığın ${p.liked.size}, sildiğin ${p.disliked.size} paket dikkate alınır.")
    }
}
