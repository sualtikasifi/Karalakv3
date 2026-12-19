package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.domain.model.AvatarGallery
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Random

/** A made-up player for the card: the name, level, frame and picture that go together (a girl's name never gets a boy's picture). */
data class PlayerProfile(val nickname: String, val level: Int, val frame: String, val avatar: String)

/** What kind of name this one is: asked of the assistant in turn, so pressing again gives another kind and not three of the same. */
enum class NameStyle(val ask: String) {
    Name("yalnızca bir ilk ad (ör. Zeynep, Mert, Emma, Mateo)"),
    NameDigits("ad ve rakam: doğum yılı ya da şans sayısı (ör. ayse34, mert_07, can2009, lucas_10)"),
    Handle("takma ad (nick): oyun ya da hayvan, renk, nesne sözcükleri; kısa, küçük harf, gerekirse . ya da _ (ör. kara.kedi, pikselci, sessiz_baykus, nuvem_azul)"),
    NameInitial("ad ve soyadının baş harfi (ör. elif_k, deniz.t, sofia_m)"),
    Cute("sevimli ya da şakacı lakap, çocukların kendine koyduğu türden (ör. minikcadi, tatlibisi, bolachinha)")
}

enum class Gender(val ask: String) { Female("kız / kadın"), Male("erkek"), Neutral("belirsiz (cinsiyeti belli olmayan bir takma ad)") }

object PlayerProfiles {
    const val NAME_CHARS = 20
    const val MAX_LEVEL = 100
    /** Store frames are bought with gold: a player with one has played a while. */
    private const val STORE_FRAME_LEVEL = 30

    /** The gallery's pictures and whom they suit: "f" girl's, "m" boy's, "n" either. Judged from the pictures' own characters. */
    val AVATAR_GENDER: Map<String, String> = mapOf(
        "puppy_girl" to "f", "unicorn" to "f",
        "lion" to "m", "dino" to "m", "robot" to "m", "tiger" to "m", "bear" to "m", "wolf" to "m", "panther" to "m"
    )

    private fun avatarSuits(id: String, g: Gender): Boolean {
        val tag = AVATAR_GENDER[id] ?: "n"
        return when (g) { Gender.Female -> tag != "m"; Gender.Male -> tag != "f"; Gender.Neutral -> true }
    }

    /** Frames a player could really show: the level ladder, and the store's (retired, league, rune ones left out). */
    private fun usable(level: Int): List<AvatarFrame> = AvatarFrame.entries.filter { f ->
        !f.retired && !f.isLeagueReward && !f.isRuneReward &&
            if (f.storePrice > 0) level >= STORE_FRAME_LEVEL else f.unlockLevel in 1..level
    }

    /** The ladder frame the level has reached, when the assistant's pick does not fit. */
    private fun ladderFor(level: Int): AvatarFrame =
        AvatarFrame.entries.filter { it.storePrice == 0 && !it.isLeagueReward && !it.retired && it.unlockLevel in 1..level }.maxByOrNull { it.unlockLevel } ?: AvatarFrame.DEFAULT

    fun prompt(lang: StudioLang, gender: Gender, style: NameStyle, avoid: List<String>): String {
        val culture = when (lang) {
            StudioLang.Tr -> "Türkiye'de bir oyuncu"
            StudioLang.En -> "ABD/İngiltere'de bir oyuncu"
            StudioLang.Pt -> "Brezilya'da bir oyuncu"
            StudioLang.Es -> "İspanya/Latin Amerika'da bir oyuncu"
        }
        val avatars = AvatarGallery.entries.joinToString(", ") { e ->
            e.id + when (AVATAR_GENDER[e.id]) { "f" -> " (kız)"; "m" -> " (erkek)"; else -> "" }
        }
        val frames = AvatarFrame.entries.filter { !it.retired && !it.isLeagueReward && !it.isRuneReward }.joinToString(", ") { f ->
            f.name + if (f.storePrice > 0) " (mağaza, $STORE_FRAME_LEVEL+ seviye)" else " (${f.unlockLevel}+ seviye)"
        }
        return """
            Bir çizim oyununda ($culture) gerçekçi görünen TEK bir oyuncu profili uydur: kullanıcı adı, seviye, profil resmi ve çerçeve; hepsi birbirine uysun.
            Kullanıcı adı: ${gender.ask} bir oyuncuya ait; türü: ${style.ask}. En fazla $NAME_CHARS karakter, boşluksuz, @ ve emoji yok, Latin harf ve rakam (. ve _ olabilir). Gerçek ünlü, marka ya da hakaret içermesin; gerçekten bir oyuncunun seçeceği türden olsun, yapay ya da reklam gibi durmasın.
            ${if (avoid.isNotEmpty()) "Şunlara benzemesin: ${avoid.joinToString(", ")}." else ""}
            Seviye (1–$MAX_LEVEL) adla uyumlu olsun: çocuksu ya da doğum yılı taşıyan adlar düşük/orta seviyede (3–25), özenli ya da kısa nickler genelde daha yüksekte (20–70); çoğu oyuncu 60'ın altındadır.
            Profil resmi şunlardan biri (cinsiyete uysun: kız adına erkek resmi seçme, tersi de): $avatars.
            Çerçeve şunlardan biri ve seviyesi oyuncunun seviyesini geçmesin: $frames.
            Yalnızca şu JSON'u yaz: {"nickname":"…","gender":"f|m|n","level":12,"avatar":"…","frame":"…"}
        """.trimIndent().replace("\n\n", "\n")
    }

    private fun clean(raw: String): String =
        raw.trim().trimStart('@').replace(' ', '_').filter { it.isLetterOrDigit() || it == '.' || it == '_' }.take(NAME_CHARS).trim('.', '_')

    /** The answer made into a profile that holds together, or null when there is no usable name; [avoid] names are refused. */
    fun parse(text: String, gender: Gender, avoid: List<String>, random: Random = Random()): PlayerProfile? {
        val o = StudioCopy.objectIn(text) ?: return null
        fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val name = clean(str("nickname"))
        if (name.length < 3) return null
        val key = StudioCopy.normalize(name)
        if (avoid.any { StudioCopy.normalize(it) == key }) return null
        val level = ((o["level"] as? JsonPrimitive)?.intOrNull ?: 10).coerceIn(1, MAX_LEVEL)
        val avatar = str("avatar").takeIf { id -> AvatarGallery.entries.any { it.id == id } && avatarSuits(id, gender) }
            ?: AvatarGallery.entries.filter { avatarSuits(it.id, gender) }.let { list -> list[random.nextInt(list.size)] }.id
        val frame = AvatarFrame.entries.find { it.name == str("frame") }?.takeIf { it in usable(level) } ?: ladderFor(level)
        return PlayerProfile(name, level, frame.name, avatar)
    }
}
