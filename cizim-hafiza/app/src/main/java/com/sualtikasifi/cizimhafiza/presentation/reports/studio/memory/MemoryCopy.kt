package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import kotlin.math.ceil

/**
 * The opening line over the deck. Each is true of the video it is used on: [needsRate] only where the players' own
 * recall rate is known, [needsHardLast] only where the last question really is the hardest one (a drawing its drawer
 * could not remember, or the hardest word), [needsForgot] only where that last one is a drawing its drawer forgot.
 */
enum class MemoryHook(val title: String, val needsRate: Boolean = false, val needsHardLast: Boolean = false, val needsForgot: Boolean = false) {
    Count("Kaç çizim"),
    Scroll("Kaydırma"),
    Photo("Fotoğrafik hafıza"),
    Seconds("Kaç saniye"),
    Rate("Oyuncu oranı", needsRate = true),
    ArtistForgot("Çizen bile unuttu", needsHardLast = true, needsForgot = true),
    Last("Sonuncusu en zoru", needsHardLast = true);

    companion object {
        fun of(name: String?): MemoryHook? = entries.find { it.name == name }
    }
}

/**
 * Everything "Hafıza Testi" writes on screen or says, in the four languages. Lines may mark the words to stand out with
 * asterisks (`*5 çizim* ezberle`); [plain] takes them out for the voice and the post text, [spans] splits them for the
 * lettering. {n} is the number of drawings, {total} the seconds they are shown for, {rate} the players' recall rate.
 */
object MemoryCopy {
    fun hook(kind: MemoryHook, lang: StudioLang): String = when (kind) {
        MemoryHook.Count -> when (lang) {
            StudioLang.Tr -> "*{n} çizim* ezberle. Kaçını hatırlayacaksın?"
            StudioLang.En -> "Memorize *{n} drawings.* How many will you remember?"
            StudioLang.Pt -> "Memorize *{n} desenhos.* Quantos você vai lembrar?"
            StudioLang.Es -> "Memoriza *{n} dibujos.* ¿Cuántos recordarás?"
        }
        MemoryHook.Scroll -> when (lang) {
            StudioLang.Tr -> "Hafızana güveniyorsan *kaydırma.*"
            StudioLang.En -> "Trust your memory? *Don't scroll.*"
            StudioLang.Pt -> "Confia na sua memória? *Não passe.*"
            StudioLang.Es -> "¿Confías en tu memoria? *No deslices.*"
        }
        MemoryHook.Photo -> when (lang) {
            StudioLang.Tr -> "Hepsini bilen *fotoğrafik hafızalı.*"
            StudioLang.En -> "Get them all? *Photographic memory.*"
            StudioLang.Pt -> "Acertou todos? *Memória fotográfica.*"
            StudioLang.Es -> "¿Los aciertas todos? *Memoria fotográfica.*"
        }
        MemoryHook.Seconds -> when (lang) {
            StudioLang.Tr -> "*{total} saniye* bak. Sonra hepsini hatırla."
            StudioLang.En -> "Look for *{total} seconds.* Then remember them all."
            StudioLang.Pt -> "Olhe por *{total} segundos.* Depois lembre de todos."
            StudioLang.Es -> "Mira *{total} segundos.* Luego recuérdalos todos."
        }
        MemoryHook.Rate -> when (lang) {
            StudioLang.Tr -> "Oyuncular kendi çizimini *%{rate}* oranla hatırladı. Ya sen?"
            StudioLang.En -> "Players remembered *{rate}%* of their own drawings. You?"
            StudioLang.Pt -> "Os jogadores lembraram *{rate}%* dos próprios desenhos. E você?"
            StudioLang.Es -> "Los jugadores recordaron el *{rate}%* de sus dibujos. ¿Y tú?"
        }
        MemoryHook.ArtistForgot -> when (lang) {
            StudioLang.Tr -> "Sonuncusunu *çizen bile* hatırlayamadı."
            StudioLang.En -> "Even *the artist* forgot the last one."
            StudioLang.Pt -> "Nem *quem desenhou* lembrou o último."
            StudioLang.Es -> "Ni *quien lo dibujó* recordó el último."
        }
        MemoryHook.Last -> when (lang) {
            StudioLang.Tr -> "*Sonuncusu* en zoru. Dikkat et!"
            StudioLang.En -> "*The last one* is the hardest. Focus!"
            StudioLang.Pt -> "*O último* é o mais difícil. Atenção!"
            StudioLang.Es -> "*El último* es el más difícil. ¡Atención!"
        }
    }

    /** What Karalak says over the break, to get in the way of the words: a sum, a joke, a question. */
    fun distractions(lang: StudioLang): List<String> = when (lang) {
        StudioLang.Tr -> listOf(
            "Hızlı soru: yedi kere sekiz kaç?",
            "Kelimeleri düşünme. Sakın düşünme!",
            "Bu arada... dün akşam ne yedin?",
            "Bir, iki, üç... dur, nerede kalmıştık?",
            "Bak orada bir kuş! Şaka şaka."
        )
        StudioLang.En -> listOf(
            "Quick: what's seven times eight?",
            "Don't think about the words. Don't!",
            "By the way... what did you eat last night?",
            "One, two, three... wait, where was I?",
            "Look, a bird! Just kidding."
        )
        StudioLang.Pt -> listOf(
            "Rápido: quanto é sete vezes oito?",
            "Não pense nas palavras. Não pense!",
            "Aliás... o que você jantou ontem?",
            "Um, dois, três... espera, onde eu estava?",
            "Olha um pássaro! Brincadeira."
        )
        StudioLang.Es -> listOf(
            "Rápido: ¿cuánto es siete por ocho?",
            "No pienses en las palabras. ¡No!",
            "Por cierto... ¿qué cenaste anoche?",
            "Uno, dos, tres... espera, ¿dónde iba?",
            "¡Mira, un pájaro! Es broma."
        )
    }

    /** The call over the score: what the comments are for. */
    fun cta(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Kaç tane bildin? *Yorumlara yaz!*"
        StudioLang.En -> "How many did you get? *Comment below!*"
        StudioLang.Pt -> "Quantos você acertou? *Comenta aí!*"
        StudioLang.Es -> "¿Cuántos acertaste? *¡Coméntalo!*"
    }

    fun phase(phase: MemoryPhase, lang: StudioLang): String = when (phase) {
        MemoryPhase.Intro, MemoryPhase.Encode -> when (lang) {
            StudioLang.Tr -> "EZBERLE"
            StudioLang.En -> "MEMORIZE"
            StudioLang.Pt -> "MEMORIZE"
            StudioLang.Es -> "MEMORIZA"
        }
        MemoryPhase.Break -> when (lang) {
            StudioLang.Tr -> "MOLA"
            StudioLang.En -> "BREAK"
            StudioLang.Pt, StudioLang.Es -> "PAUSA"
        }
        MemoryPhase.Recall -> when (lang) {
            StudioLang.Tr -> "HATIRLA"
            StudioLang.En -> "RECALL"
            StudioLang.Pt -> "LEMBRE"
            StudioLang.Es -> "RECUERDA"
        }
        MemoryPhase.Finale -> when (lang) {
            StudioLang.Tr -> "SONUÇ"
            StudioLang.En -> "RESULT"
            StudioLang.Pt, StudioLang.Es -> "RESULTADO"
        }
    }

    /** The big word stamped as the test starts. */
    fun recallStamp(lang: StudioLang): String = phase(MemoryPhase.Recall, lang) + "!"

    fun question(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Bu hangi kelimeydi?"
        StudioLang.En -> "Which word was this?"
        StudioLang.Pt -> "Que palavra era essa?"
        StudioLang.Es -> "¿Qué palabra era?"
    }

    /** The sticker on an answer whose drawing its own drawer could not remember in the game. */
    fun forgot(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Çizen bile hatırlayamadı!"
        StudioLang.En -> "Even its artist forgot!"
        StudioLang.Pt -> "Nem quem desenhou lembrou!"
        StudioLang.Es -> "¡Ni quien lo dibujó lo recordó!"
    }

    fun series(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "HAFIZA TESTİ"
        StudioLang.En -> "MEMORY TEST"
        StudioLang.Pt -> "TESTE DE MEMÓRIA"
        StudioLang.Es -> "TEST DE MEMORIA"
    }

    /** The series tag over the hook: "HAFIZA TESTİ · #12". */
    fun seriesTag(lang: StudioLang, episode: Int): String = series(lang) + if (episode > 0) " · #$episode" else ""

    /** The line under the score: how often the game's players remember their own drawings (only when it is known). */
    fun benchmark(lang: StudioLang, rate: Int): String = when (lang) {
        StudioLang.Tr -> "Oyuncular kendi çizimini %$rate oranla hatırlıyor"
        StudioLang.En -> "Players remember $rate% of their own drawings"
        StudioLang.Pt -> "Jogadores lembram $rate% dos próprios desenhos"
        StudioLang.Es -> "Los jugadores recuerdan el $rate% de sus dibujos"
    }

    /** The game's own slogan (strings.xml app_tagline), under the logo at the end. */
    fun tagline(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Çiz, Hatırla, Tahmin Et!"
        StudioLang.En -> "Draw, Remember, Guess!"
        StudioLang.Pt -> "Desenhe, Lembre, Adivinhe!"
        StudioLang.Es -> "¡Dibuja, Recuerda, Adivina!"
    }

    /** The three steps of the score, best first: the range of right answers each covers and what it is called. */
    fun ladder(count: Int, lang: StudioLang): List<Pair<String, String>> {
        val sharp = sharpFrom(count)
        val top = when (lang) {
            StudioLang.Tr -> "Fotoğrafik hafıza"
            StudioLang.En -> "Photographic memory"
            StudioLang.Pt -> "Memória fotográfica"
            StudioLang.Es -> "Memoria fotográfica"
        }
        val mid = when (lang) {
            StudioLang.Tr -> "Keskin hafıza"
            StudioLang.En -> "Sharp memory"
            StudioLang.Pt -> "Memória afiada"
            StudioLang.Es -> "Memoria afilada"
        }
        val low = when (lang) {
            StudioLang.Tr -> "Bir daha izle"
            StudioLang.En -> "Watch it again"
            StudioLang.Pt -> "Assista de novo"
            StudioLang.Es -> "Míralo otra vez"
        }
        fun range(from: Int, to: Int) = if (from == to) "$from" else "$from–$to"
        return listOf(
            "$count/$count" to top,
            range(sharp, count - 1) to mid,
            range(0, sharp - 1) to low
        )
    }

    /** The fewest right answers that count as a sharp memory: three in five, rounded up. */
    fun sharpFrom(count: Int): Int = ceil(count * 0.6).toInt().coerceIn(1, count - 1)

    /** The post's text under the video. */
    fun caption(lang: StudioLang, episode: Int, count: Int): String {
        val ep = if (episode > 0) " #$episode" else ""
        return when (lang) {
            StudioLang.Tr -> "Hafıza Testi$ep 🧠 $count çizimden kaçını hatırladın? Skorunu yorumlara yaz, arkadaşını etiketle 👇"
            StudioLang.En -> "Memory Test$ep 🧠 How many of the $count drawings did you remember? Drop your score below and tag a friend 👇"
            StudioLang.Pt -> "Teste de Memória$ep 🧠 Quantos dos $count desenhos você lembrou? Deixa seu placar nos comentários e marca um amigo 👇"
            StudioLang.Es -> "Test de Memoria$ep 🧠 ¿Cuántos de los $count dibujos recordaste? Deja tu puntuación en los comentarios y etiqueta a un amigo 👇"
        }
    }

    fun hashtags(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "#hafızatesti #beyinoyunu #zekaoyunu #karalak #çizim"
        StudioLang.En -> "#memorytest #braingame #challenge #karalak #drawing"
        StudioLang.Pt -> "#testedememoria #desafio #jogo #karalak #desenho"
        StudioLang.Es -> "#testdememoria #reto #juego #karalak #dibujo"
    }

    /** [text] with {n}, {total} and {rate} filled in. */
    fun fill(text: String, count: Int, totalSeconds: Int, rate: Int?): String =
        text.replace("{n}", count.toString()).replace("{total}", totalSeconds.toString()).replace("{rate}", rate?.toString() ?: "?")

    /** The line without its asterisks, as it is said and posted. */
    fun plain(text: String): String = text.replace("*", "").replace(Regex("\\s+"), " ").trim()

    /**
     * The line cut into runs, each with whether it stands out: "*5 çizim* ezberle" → ("5 çizim", true), (" ezberle", false).
     * An asterisk left open marks the rest of the line.
     */
    fun spans(text: String): List<Pair<String, Boolean>> {
        val out = ArrayList<Pair<String, Boolean>>()
        var accent = false
        val run = StringBuilder()
        for (c in text) {
            if (c == '*') {
                if (run.isNotEmpty()) out += run.toString() to accent
                run.clear()
                accent = !accent
            } else run.append(c)
        }
        if (run.isNotEmpty()) out += run.toString() to accent
        return out
    }
}
