package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Backoff
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * The "Üret" tab's other way of drawing: for a word with no recipe of its own the assistant is asked for the lines
 * of amateur doodles (a few points per line on a 300 × 300 sheet), which [DoodleAnimals.fromPoints] smooths and shakes
 * like the rule-drawn ones. A text answer only: no picture is generated, so a batch costs a small fraction of a cent.
 */
object DoodleAiRules {
    const val COUNT = 4
    const val MAX_TOKENS = 7000
    const val ATTEMPTS = 2

    const val SYSTEM = "Sen, bir çizim-tahmin oyununda acemi oyuncuların parmakla çizdiği hayvan karalamalarını birebir taklit eden bir çizim motorusun. " +
        "Yalnızca geçerli JSON döndür: bir şey açıklama, kod bloğu kullanma."

    fun prompt(word: String, absurd: Float, round: Int): String {
        val level = when {
            absurd < .3f -> "az absürt: oranlar biraz bozuk ama hayvan hemen tanınıyor"
            absurd < .7f -> "orta absürt: oranlar ve bacak sayısı hafif bozuk, tuhaf ama tanınıyor"
            else -> "çok absürt: orantılar komik biçimde bozuk, bir uzuv fazla ya da eksik, parçalar havada; yine de hayvanı belirleyen özellik net"
        }
        return """"$word" için $COUNT farklı, acemi parmak karalaması çiz.
Kurallar:
- Tuval 300 × 300; x sağa, y aşağı artar. Hayvan yandan (profilden) görünür ve tuvalin büyük kısmını doldurur.
- Çizim tek ince çizgidir: gövde, baş, bacaklar, kulaklar, kuyruk ayrı ayrı çizilir; çizgiler tam kapanmaz, biraz taşar ya da kısa kalır.
- "$word" kelimesini diğer hayvanlardan ayıran özellik (hortum, boyun, kabuk, yele, pençe, kanat, diş, ibik …) mutlaka ve belirgin çizilir.
- Gözler küçük bir nokta ya da küçük bir daire; tüy, gölge, dolgu, ayrıntı yok.
- Her çizimde 8–22 çizgi (stroke); her çizgi 3–14 nokta. Gövde ve baş gibi yuvarlak biçimler 7–10 noktalı yaklaşık bir çevrimdir.
- Absürtlük: $level.
- $COUNT çizimin her biri öncekilerden farklı bir fikir olsun (farklı oran, farklı duruş, farklı bozukluk). Tur: ${round + 1}.
Yalnızca şu JSON: {"doodles":[{"strokes":[[[x,y],[x,y],...],[[x,y],...]]}]}"""
    }

    /** The lines the answer holds (null when it has no readable doodle), tolerant of text around the JSON and of a doodle cut short. */
    fun parse(text: String): List<List<List<Pair<Double, Double>>>>? {
        val start = text.indexOf('{'); val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = runCatching { Json.parseToJsonElement(text.substring(start, end + 1)) }.getOrNull() as? JsonObject ?: return null
        val doodles = (root["doodles"] as? JsonArray) ?: return null
        val out = doodles.mapNotNull { d ->
            val strokes = (d as? JsonObject)?.get("strokes") as? JsonArray ?: return@mapNotNull null
            strokes.mapNotNull { st ->
                (st as? JsonArray)?.mapNotNull { p ->
                    val a = p as? JsonArray ?: return@mapNotNull null
                    val x = (a.getOrNull(0) as? JsonPrimitive)?.doubleOrNull; val y = (a.getOrNull(1) as? JsonPrimitive)?.doubleOrNull
                    if (x == null || y == null) null else x to y
                }?.takeIf { it.size >= 2 }
            }.takeIf { it.size >= 3 }
        }
        return out.ifEmpty { null }
    }
}

class DoodleAiDirector(private val client: OpenRouterClient, private val model: String) {
    class Drawn(val doodles: List<DoodleAnimals.Doodle>, val costUsd: Double?, val model: String?)

    suspend fun draw(word: String, absurd: Float, round: Int, seedBase: Int): Result<Drawn> = runCatching {
        var cost: Double? = null
        var used: String? = null
        var doodles: List<DoodleAnimals.Doodle> = emptyList()
        for (attempt in 1..DoodleAiRules.ATTEMPTS) {
            val answer = Backoff.retrying {
                client.generate(DoodleAiRules.SYSTEM, DoodleAiRules.prompt(word, absurd, round), model, webSearch = false, json = true, temperature = 1.0, maxTokens = DoodleAiRules.MAX_TOKENS)
            }.getOrThrow()
            cost = (cost ?: 0.0) + (answer.costUsd ?: 0.0)
            used = answer.model
            doodles = DoodleAiRules.parse(answer.text).orEmpty().mapIndexedNotNull { i, raw -> DoodleAnimals.fromPoints(word, seedBase + i, absurd, raw) }
            if (doodles.isNotEmpty()) break
        }
        if (doodles.isEmpty()) error("Asistan okunabilir bir çizim veremedi (iki deneme); biraz sonra tekrar dene ya da Ayarlar'dan modeli değiştir.")
        Drawn(doodles, cost, used)
    }
}
