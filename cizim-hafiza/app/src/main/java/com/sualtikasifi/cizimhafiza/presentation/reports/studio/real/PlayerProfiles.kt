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

    // ---- made up on the phone, with no assistant call: instant and free

    private val FEMALE = mapOf(
        StudioLang.Tr to listOf("zeynep", "elif", "ayse", "defne", "ecrin", "nehir", "su", "asya", "melisa", "ceren", "irem", "naz", "buse", "yagmur", "duru", "eylul", "azra", "miray", "ilayda", "beren"),
        StudioLang.En to listOf("emma", "olivia", "ava", "mia", "chloe", "lily", "ella", "grace", "zoe", "ruby", "hannah", "layla", "nora", "ivy", "maya", "ellie", "sophie", "amelia", "lucy", "ada"),
        StudioLang.Pt to listOf("maria", "julia", "beatriz", "laura", "livia", "clara", "isabela", "manuela", "sofia", "alice", "helena", "luiza", "valentina", "lara", "bia", "nina", "carol", "bruna", "duda", "lorena"),
        StudioLang.Es to listOf("lucia", "sofia", "valeria", "paula", "carla", "martina", "camila", "daniela", "alba", "irene", "noa", "carmen", "elena", "claudia", "marta", "andrea", "sara", "laia", "vega", "ines")
    )
    private val MALE = mapOf(
        StudioLang.Tr to listOf("mert", "can", "emir", "yusuf", "ali", "kerem", "arda", "efe", "baran", "burak", "omer", "eren", "ata", "deniz", "kaan", "berk", "aras", "ege", "mirac", "hamza"),
        StudioLang.En to listOf("liam", "noah", "jack", "ethan", "mason", "leo", "ryan", "owen", "luke", "dylan", "caleb", "adam", "max", "finn", "jake", "theo", "sam", "nate", "eli", "ben"),
        StudioLang.Pt to listOf("pedro", "lucas", "gabriel", "miguel", "davi", "heitor", "arthur", "enzo", "bruno", "caio", "rafael", "joao", "theo", "vitor", "felipe", "gui", "samuel", "nicolas", "diego", "leo"),
        StudioLang.Es to listOf("mateo", "hugo", "martin", "lucas", "pablo", "daniel", "alex", "adrian", "diego", "dario", "marcos", "ivan", "leo", "nico", "sergio", "ruben", "javi", "oscar", "iker", "bruno")
    )
    private val HANDLE_A = mapOf(
        StudioLang.Tr to listOf("kara", "mavi", "minik", "sessiz", "pembe", "gece", "hizli", "cilgin", "tatli", "buyuk", "gizli", "neseli", "uykulu", "sari", "yesil"),
        StudioLang.En to listOf("silent", "tiny", "blue", "pixel", "night", "happy", "lucky", "wild", "sleepy", "crazy", "cosmic", "sunny", "quick", "pink", "mini"),
        StudioLang.Pt to listOf("nuvem", "azul", "mini", "gato", "noite", "feliz", "doce", "rapido", "louco", "sol", "lua", "verde", "bravo", "sono", "rosa"),
        StudioLang.Es to listOf("azul", "mini", "noche", "feliz", "rapido", "loco", "dulce", "sol", "luna", "verde", "bravo", "gato", "rosa", "gris", "super")
    )
    private val HANDLE_B = mapOf(
        StudioLang.Tr to listOf("kedi", "baykus", "pikselci", "cizgi", "tilki", "ordek", "yildiz", "bulut", "kalem", "ejder", "panda", "balik", "tavsan", "kurt", "ressam"),
        StudioLang.En to listOf("cat", "owl", "doodle", "fox", "duck", "star", "cloud", "pencil", "dragon", "panda", "fish", "bunny", "wolf", "artist", "panther"),
        StudioLang.Pt to listOf("coruja", "rabisco", "raposa", "pato", "estrela", "lapis", "dragao", "panda", "peixe", "coelho", "lobo", "artista", "gatinho", "tigre", "urso"),
        StudioLang.Es to listOf("buho", "garabato", "zorro", "pato", "estrella", "lapiz", "dragon", "panda", "pez", "conejo", "lobo", "artista", "gatito", "tigre", "oso")
    )
    private val CUTE = mapOf(
        StudioLang.Tr to listOf("minikcadi", "tatlibisi", "pamukprenses", "kucukdahi", "cilekkiz", "bebekcizgi", "sekerpare", "miniminnak", "kedicik", "tavsancik"),
        StudioLang.En to listOf("tinybean", "cutiepie", "doodlebug", "sprinkles", "littlestar", "peachy", "bubbles", "muffin", "pipsqueak", "snugglebug"),
        StudioLang.Pt to listOf("bolachinha", "docinho", "fofinha", "estrelinha", "pipoca", "docinha", "chuchu", "bombom", "gatinha", "tampinha"),
        StudioLang.Es to listOf("galletita", "dulzura", "estrellita", "palomita", "bombon", "cielito", "ratoncito", "chispita", "florcita", "pipo")
    )

    private fun <T> List<T>.pick(random: Random): T = this[random.nextInt(size)]

    /** A name of the given kind from the phone's own lists, with Latin letters and digits only. */
    private fun localName(lang: StudioLang, gender: Gender, style: NameStyle, random: Random): String {
        val first = when (gender) {
            Gender.Female -> FEMALE.getValue(lang)
            Gender.Male -> MALE.getValue(lang)
            Gender.Neutral -> FEMALE.getValue(lang) + MALE.getValue(lang)
        }.pick(random)
        val sep = listOf("", "_", ".").pick(random)
        return when (style) {
            NameStyle.Name -> first
            NameStyle.NameDigits -> first + when (random.nextInt(3)) {
                0 -> sep + (2006 + random.nextInt(9)).toString()
                1 -> sep + (random.nextInt(98) + 1).toString().padStart(2, '0')
                else -> sep + (random.nextInt(900) + 100).toString()
            }
            NameStyle.Handle -> HANDLE_A.getValue(lang).pick(random) + listOf(".", "_", "").pick(random) + HANDLE_B.getValue(lang).pick(random)
            NameStyle.NameInitial -> first + listOf("_", ".").pick(random) + ('a' + random.nextInt(26))
            NameStyle.Cute -> CUTE.getValue(lang).pick(random)
        }.take(NAME_CHARS).trim('.', '_')
    }

    /**
     * One made-up player with no assistant: a name of a random kind, a level that suits it, the ladder or store frame
     * of that level, and a picture that suits the name's gender. Names in [avoid] (the last few made) are not given again.
     */
    fun local(lang: StudioLang, avoid: List<String> = emptyList(), random: Random = Random()): PlayerProfile {
        val gender = Gender.entries[random.nextInt(Gender.entries.size)]
        val taken = avoid.map { StudioCopy.normalize(it) }.toSet()
        var name = ""
        for (i in 0 until 12) {
            name = localName(lang, gender, NameStyle.entries.pick(random), random)
            if (name.length >= 3 && StudioCopy.normalize(name) !in taken) break
        }
        // most players are under 60; the digits-in-the-name kind and the cute kind sit lower
        val level = (3 + random.nextInt(18) + if (random.nextInt(3) == 0) random.nextInt(45) else 0).coerceIn(1, MAX_LEVEL)
        val frames = usable(level)
        val frame = if (frames.isNotEmpty() && random.nextInt(4) == 0) frames.pick(random) else ladderFor(level)
        val avatar = AvatarGallery.entries.filter { avatarSuits(it.id, gender) }.pick(random).id
        return PlayerProfile(name, level, frame.name, avatar)
    }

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
