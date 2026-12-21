package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Amateur, absurd animal doodles drawn by rules and chance, with no assistant and no download: what the "Üret" tab of
 * the drawing step offers. An animal is a recipe of parts (body, head, ears, legs, tail, and the one feature that tells
 * it apart: a trunk, a long neck, a shell …) drawn with a wobbling finger's line (one thin line, loops that do not
 * close, legs that stand beside the body, parts floating off). The absurdity only bends sizes, leg counts and floating
 * bits: the feature that names the animal is always drawn, so a picture model can still read it.
 */
object DoodleAnimals {
    /** One doodle: the word it was asked for, the recipe it was drawn with, and what it takes to draw it again. */
    class Doodle(val word: String, val template: String, val exact: Boolean, val strokes: List<List<DrawingPoint>>, val seconds: Int, val seed: Int, val absurd: Float) {
        /** What a favourite remembers: the same word, seed and absurdity give the same drawing. */
        val key: String get() = "$word|$seed|${(absurd * 100).roundToInt()}"
    }

    enum class Kind(val label: String, val templates: Set<String>) {
        All("Hepsi", emptySet()),
        Home("Evcil", setOf("kedi", "köpek", "inek", "domuz", "at", "tavşan")),
        Wild("Vahşi", setOf("fil", "zürafa", "aslan", "kaplan", "yılan", "kaplumbağa")),
        Sea("Deniz", setOf("balık", "ahtapot", "penguen", "kaplumbağa")),
        Bird("Kuş", setOf("kuş", "penguen")),
        Bug("Böcek", setOf("böcek", "örümcek"))
    }

    private val QUADS = mapOf(
        "kedi" to Triple(78.0, 52.0, .7), "köpek" to Triple(88.0, 56.0, .62), "fil" to Triple(100.0, 70.0, .62), "zürafa" to Triple(70.0, 48.0, .38),
        "tavşan" to Triple(62.0, 55.0, .7), "domuz" to Triple(85.0, 60.0, .62), "inek" to Triple(95.0, 60.0, .62), "at" to Triple(92.0, 50.0, .55),
        "aslan" to Triple(85.0, 55.0, .75), "kaplan" to Triple(88.0, 52.0, .62)
    )
    private val OTHERS = setOf("kuş", "penguen", "balık", "kaplumbağa", "yılan", "ahtapot", "örümcek", "böcek")

    /** The templates there are. */
    val TEMPLATES: List<String> = QUADS.keys.toList() + OTHERS

    /** Words that are drawn with another animal's recipe (a fox is a dog, an owl is a bird …); the recipe's own names are not listed. */
    private val ALIASES: Map<String, String> = buildMap {
        fun add(template: String, vararg words: String) = words.forEach { put(StudioCopy.normalize(it), template) }
        add("kedi", "puma", "lynx", "vaşak")
        add("köpek", "çakal", "sırtlan", "kurt", "tilki", "kutup tilkisi", "kunduz", "kirpi", "sincap", "fare", "kanguru", "maymun", "örümcek maymunu", "köpekbalığı")
        add("fil", "mamut", "gergedan", "su aygırı", "karıncayiyen")
        add("zürafa", "lama", "deve", "dinozor", "geyik", "dağ keçisi", "flamingo", "leylek")
        add("domuz", "yaban domuzu", "ayı", "kutup ayısı", "panda", "koala", "goril")
        add("inek", "dana", "öküz", "manda", "boğa", "koyun", "keçi")
        add("at", "yarış atı", "eşek", "zebra")
        add("kaplan", "leopar", "çita")
        add("kuş", "güvercin", "karga", "baykuş", "bülbül", "bıldırcın", "hindi", "horoz", "tavuk", "tavus kuşu", "kuğu", "ördek", "papağan", "muhabbet kuşu", "ağaçkakan", "yarasa")
        add("balık", "hamsi", "balon balığı", "kılıç balığı", "balina", "katil balina", "yunus", "deniz aslanı", "denizatı", "karides", "yılan balığı")
        add("kaplumbağa", "tosbağa", "istiridye", "salyangoz", "timsah")
        add("yılan", "anakonda", "engerek", "kobra", "piton", "çıngıraklı yılan", "solucan", "kertenkele", "tırtıl", "kırkayak")
        add("ahtapot", "denizanası", "denizyıldızı", "denizkestanesi")
        add("örümcek", "tarantula", "akrep", "yengeç", "kene", "bit")
        add("böcek", "arı", "karınca", "sinek", "sivrisinek", "kelebek", "uğur böceği", "ateş böceği", "ağustos böceği", "bokböceği", "çekirge", "pervane")
    }

    /** Every animal word the "Üret" tab knows, as the game writes it. */
    val WORDS: List<String> = TEMPLATES + ALIASES.keys.toList()

    /** Which recipe draws [word] and whether it is the animal's own (false: a near one, or the plain four-legged one for a word that is no animal here). */
    fun resolve(word: String): Pair<String, Boolean> {
        val w = StudioCopy.normalize(word)
        TEMPLATES.firstOrNull { StudioCopy.normalize(it) == w }?.let { return it to true }
        return (ALIASES[w] ?: "köpek") to false
    }

    /** Whether the word is one of the animals this knows (its own recipe or a near one). */
    fun knows(word: String): Boolean = StudioCopy.normalize(word).let { w -> TEMPLATES.any { StudioCopy.normalize(it) == w } || w in ALIASES }

    fun kindOf(word: String): Set<Kind> = resolve(word).first.let { t -> Kind.entries.filter { it != Kind.All && t in it.templates }.toSet() }

    /** The doodle a favourite's [Doodle.key] stands for, or null when the key is not one. */
    fun fromKey(key: String): Doodle? {
        val parts = key.split('|')
        if (parts.size != 3) return null
        val seed = parts[1].toIntOrNull() ?: return null
        val absurd = parts[2].toIntOrNull() ?: return null
        return draw(parts[0], seed, absurd / 100f)
    }

    /** [count] drawings of [word], new for every [round]. */
    fun batch(word: String, absurd: Float, round: Int, count: Int): List<Doodle> {
        val base = StudioCopy.normalize(word).hashCode()
        return List(count) { i -> draw(word, base + round * 7919 + i * 131, absurd) }
    }

    /** [count] drawings of different animals (not twice the same word), of the [kind] when one is asked for; the animals' own recipes come up more often than the near ones. */
    fun mixed(absurd: Float, round: Int, count: Int, kind: Kind = Kind.All): List<Doodle> {
        val r = Random(round * 104729L + 17)
        val pool = WORDS.filter { kind == Kind.All || resolve(it).first in kind.templates }
        val weighted = pool.flatMap { w -> if (resolve(w).second) List(3) { w } else listOf(w) }.shuffled(r)
        val words = weighted.distinct().take(count)
        return words.mapIndexed { i, w -> draw(w, r.nextInt(1_000_000) + i, absurd) }
    }

    /** One doodle of [word] from [seed]: the same arguments always draw the same picture. [absurd] is 0..1 (0: as tame as it gets). */
    fun draw(word: String, seed: Int, absurd: Float): Doodle {
        val (template, exact) = resolve(word)
        val a = absurd.toDouble().coerceIn(0.0, 1.0)
        val pen = Pen(seed.toLong() * 2654435761L + template.hashCode())
        val strokes = pen.animal(template, a)
        val pts = strokes.flatMap { it }
        val x0 = pts.minOf { it.x }
        val y0 = pts.minOf { it.y }
        // moved to the top-left corner of the sheet, the way the game's own drawings sit
        val out = strokes.map { s -> s.map { DrawingPoint(((it.x - x0) + 20).toFloat(), ((it.y - y0) + 20).toFloat()) } }
        val seconds = (3 + min(out.size, 12) / 2 + pen.r.nextInt(0, 4)).coerceIn(3, 9)
        return Doodle(word.trim().ifBlank { template }, template, exact, out, seconds, seed, absurd)
    }

    private data class P(val x: Double, val y: Double)

    private class Pen(seed: Long) {
        val r = Random(seed)
        fun rr(a: Double, b: Double) = a + r.nextDouble() * (b - a)
        fun jit(a: Double, lo: Double, hi: Double) = 1 + a * rr(lo, hi)
        fun pick(vararg v: Double) = v[r.nextInt(v.size)]

        /** A smooth line through the control points (Catmull-Rom), sampled about every [step]. */
        fun spline(ctrl: List<P>, step: Double = 5.0): List<P> {
            val p = listOf(ctrl.first()) + ctrl + listOf(ctrl.last())
            val out = mutableListOf<P>()
            for (i in 1 until p.size - 2) {
                val p0 = p[i - 1]; val p1 = p[i]; val p2 = p[i + 1]; val p3 = p[i + 2]
                val n = max(2, (hypot(p2.x - p1.x, p2.y - p1.y) / step).toInt())
                for (k in 0 until n) {
                    val t = k.toDouble() / n
                    fun c(a: Double, b: Double, c2: Double, d: Double) =
                        0.5 * ((2 * b) + (-a + c2) * t + (2 * a - 5 * b + 4 * c2 - d) * t * t + (-a + 3 * b - 3 * c2 + d) * t * t * t)
                    out += P(c(p0.x, p1.x, p2.x, p3.x), c(p0.y, p1.y, p2.y, p3.y))
                }
            }
            out += p[p.size - 2]
            return out
        }

        /** The shake of a finger: slow waves added to the line. */
        fun wob(pts: List<P>, amp: Double): List<P> {
            val f = List(3) { Triple(rr(.02, .06), rr(0.0, 6.3), rr(.7, 1.3)) }
            return pts.mapIndexed { i, (x, y) ->
                P(x + f.sumOf { (fr, ph, a) -> a * sin(fr * i * 3 + ph) } * amp, y + f.sumOf { (fr, ph, a) -> a * cos(fr * i * 3 + ph * 1.3) } * amp)
            }
        }

        /** One round stroke that does not quite close (it overshoots or stops short), a little lopsided. */
        fun loop(cx: Double, cy: Double, rx: Double, ry: Double, irr: Double = .12, rot: Double = 0.0, over: Double = .12, amp: Double = 2.0): List<P> {
            val n = r.nextInt(7, 11)
            val a0 = rr(0.0, 6.28)
            val sign = if (r.nextBoolean()) 1 else -1
            val c = cos(rot); val s = sin(rot)
            val ctrl = (0..n).map { k ->
                val a = a0 + (k.toDouble() / n) * (6.28 + over * 6.28 * sign * 0.8)
                val sc = 1 + rr(-irr, irr)
                val x = rx * sc * cos(a); val y = ry * sc * sin(a)
                P(cx + x * c - y * s, cy + x * s + y * c)
            }
            return wob(spline(ctrl, 4.0), amp)
        }

        fun line(pts: List<P>, amp: Double = 1.5, step: Double = 5.0) = wob(spline(pts, step), amp)
        fun dot(x: Double, y: Double, s: Double = 2.0) = listOf(P(x - s, y), P(x, y - s), P(x + s, y), P(x, y + s), P(x - s, y))
        fun tri(x: Double, y: Double, w: Double, h: Double, tilt: Double = 0.0) = line(listOf(P(x - w / 2, y), P(x + tilt, y - h), P(x + w / 2, y)), 1.0)

        /** A leg: two lines side by side ("u") or a single one, ending where it likes. */
        fun leg(x: Double, y: Double, len: Double, style: Char): List<List<P>> =
            if (style == 'u') {
                val w = rr(7.0, 13.0); val b = rr(-6.0, 6.0)
                listOf(
                    line(listOf(P(x, y), P(x + b * .3, y + len * .6), P(x + b, y + len))),
                    line(listOf(P(x + w, y + rr(-3.0, 3.0)), P(x + w + b * .3, y + len * .6), P(x + w + b + rr(-4.0, 4.0), y + len * rr(.85, 1.05))))
                )
            } else listOf(line(listOf(P(x, y), P(x + rr(-4.0, 4.0), y + len * .55), P(x + rr(-7.0, 7.0), y + len))))

        fun legs(s: MutableList<List<P>>, cx: Double, cy: Double, bw: Double, bh: Double, count: Int, len: Double, thick: Boolean, a: Double) {
            var n = count
            val style = if (thick || r.nextBoolean()) 'u' else 'l'
            if (a > .6 && r.nextDouble() < .6) n = (n + if (r.nextBoolean()) -1 else 1).coerceIn(2, 7)
            for (k in 0 until n) {
                val x = cx - bw * .7 + k * (bw * 1.4 / max(n - 1, 1)) + rr(-5.0, 5.0)
                val top = cy + bh * .85
                if (thick) {
                    val w = rr(13.0, 19.0)
                    s += line(listOf(P(x, top), P(x + rr(-3.0, 3.0), top + len)), 1.2)
                    s += line(listOf(P(x + w, top), P(x + w + rr(-3.0, 3.0), top + len)), 1.2)
                    s += line(listOf(P(x - 1, top + len), P(x + w / 2, top + len + rr(0.0, 5.0)), P(x + w + 1, top + len)), 1.0)
                } else leg(x, top, len, style).forEach { s += it }
            }
        }

        fun dome(cx: Double, cy: Double, bw: Double, bh: Double): List<P> =
            wob(spline(listOf(P(cx - bw, cy), P(cx - bw * .8, cy - bh * .7), P(cx, cy - bh * 1.05), P(cx + bw * .8, cy - bh * .7), P(cx + bw, cy)), 4.0), 2.0)

        fun animal(name: String, a: Double): List<List<P>> {
            val s = mutableListOf<List<P>>()
            val cx = 170.0; val cy = 175.0
            when (name) {
                "kuş", "penguen" -> bird(s, cx, cy, name == "penguen", a)
                "balık" -> fish(s, cx, 180.0, a)
                "kaplumbağa" -> turtle(s, cx, cy, a)
                "yılan" -> snake(s, a)
                "ahtapot" -> octopus(s, cx, cy, a)
                "örümcek" -> spider(s, cx, cy, a)
                "böcek" -> bug(s, cx, cy, a)
                else -> quad(s, name, cx, cy, a)
            }
            return s
        }

        fun bird(s: MutableList<List<P>>, cx: Double, cy: Double, pe: Boolean, a: Double) {
            var bw = if (pe) 48.0 else rr(55.0, 75.0)
            var bh = if (pe) 78.0 else rr(48.0, 62.0)
            bw *= jit(a, -.1, .3); bh *= jit(a, -.1, .3)
            s += loop(cx, cy, bw, bh, .06)
            val hr = rr(22.0, 30.0) * jit(a, -.2, .6)
            val hx = cx + if (pe) 5.0 else bw * .65
            val hy = if (pe) cy - bh - hr * .55 else cy - bh * 1.1
            s += loop(hx, hy, hr, hr, .06)
            s += dot(hx + hr * .3, hy - hr * .15, 2.4)
            s += line(listOf(P(hx + hr * .85, hy - 3), P(hx + hr * 1.9, hy + 4), P(hx + hr * .85, hy + 9)), 1.0)
            if (pe) {
                s += loop(cx, cy + 8, bw * .6, bh * .7, .06, over = .05)
                for (sx in listOf(-1, 1)) s += line(listOf(P(cx + sx * bw * .95, cy - bh * .3), P(cx + sx * bw * 1.5, cy + bh * .25), P(cx + sx * bw * .95, cy + bh * .35)), 1.5)
                for (dx in listOf(-16, 14)) s += line(listOf(P(cx + dx - 8, cy + bh + 6), P(cx + dx.toDouble(), cy + bh), P(cx + dx + 10, cy + bh + 6)), 1.0)
            } else {
                s += line(listOf(P(cx - bw * .2, cy - bh * .2), P(cx - bw * .7, cy), P(cx - bw * .3, cy + bh * .5)), 2.0)
                for (dx in listOf(-12, 12)) {
                    val x = cx + dx; val y = cy + bh * 1.7
                    s += line(listOf(P(x, cy + bh * .95), P(x + rr(-3.0, 3.0), y)), 1.0)
                    s += line(listOf(P(x - 8, y + 6), P(x, y), P(x + 8, y + 6)), 1.0)
                }
                for (k in 0 until 3) s += line(listOf(P(cx - bw, cy - 5 + k * 8), P(cx - bw - rr(22.0, 38.0), cy - 12 + k * 14)), 1.0)
            }
        }

        fun fish(s: MutableList<List<P>>, cx: Double, cy: Double, a: Double) {
            val bw = rr(75.0, 100.0) * jit(a, -.1, .3); val bh = rr(38.0, 58.0) * jit(a, -.1, .5)
            s += loop(cx, cy, bw, bh, .05)
            s += line(listOf(P(cx - bw, cy), P(cx - bw - rr(35.0, 52.0), cy - rr(25.0, 38.0)), P(cx - bw - rr(25.0, 42.0), cy + rr(25.0, 38.0)), P(cx - bw + 8, cy + 2)), 2.0)
            s += dot(cx + bw * .6, cy - bh * .2, rr(2.5, 3.5))
            s += line(listOf(P(cx + bw * .85, cy + bh * .15), P(cx + bw * .7, cy + bh * .3)), 1.0)
            s += line(listOf(P(cx - bw * .1, cy - bh), P(cx, cy - bh * 1.8), P(cx + bw * .3, cy - bh * .9)), 1.0)
            for (k in 0 until 3) s += loop(cx + bw + rr(12.0, 35.0), cy - rr(25.0, 60.0) - k * 16, rr(4.0, 7.0), rr(4.0, 7.0))
        }

        fun turtle(s: MutableList<List<P>>, cx: Double, cy: Double, a: Double) {
            val bw = rr(75.0, 95.0) * jit(a, -.1, .3); val bh = rr(45.0, 60.0) * jit(a, -.1, .4)
            s += dome(cx, cy, bw, bh)
            s += line(listOf(P(cx - bw, cy), P(cx + bw, cy)), 1.5)
            for (k in 0 until 3) s += line(listOf(P(cx - bw * .5 + k * bw * .5, cy - bh * .95 + abs(k - 1) * bh * .25), P(cx - bw * .5 + k * bw * .5 + rr(-8.0, 8.0), cy)), 1.0)
            s += loop(cx + bw + 22, cy - 8, 22.0, 17.0, .06)
            s += dot(cx + bw + 30, cy - 12, 2.2)
            for (sx in listOf(-.6, .55)) s += loop(cx + sx * bw, cy + 22, 12.0, rr(14.0, 22.0), .1)
            s += line(listOf(P(cx - bw, cy), P(cx - bw - 25, cy + 6)), 1.0)
        }

        fun snake(s: MutableList<List<P>>, a: Double) {
            val w = rr(14.0, 19.0) * jit(a, -.1, .5)
            val pts = listOf(P(40.0, 200.0), P(100.0, 150.0), P(170.0, 215.0), P(240.0, 150.0), P(290.0, 185.0))
            val c = spline(pts.map { P(it.x + rr(-8.0, 8.0), it.y + rr(-8.0, 8.0)) }, 6.0)
            s += wob(c.map { P(it.x, it.y - w) }, 1.5)
            s += wob(c.map { P(it.x, it.y + w) }, 1.5)
            val h = c.last()
            s += loop(h.x + 14, h.y - 4, 22.0, 17.0, .05)
            s += dot(h.x + 22, h.y - 9, 2.4)
            s += line(listOf(P(h.x + 36, h.y - 2), P(h.x + 54, h.y - 3), P(h.x + 60, h.y - 9)), 1.0)
            s += line(listOf(P(h.x + 54, h.y - 3), P(h.x + 61, h.y + 3)), 1.0)
            s += line(listOf(P(40.0, 200 - w), P(24.0, 200.0), P(40.0, 200 + w)), 1.0)
        }

        fun octopus(s: MutableList<List<P>>, cx: Double, cy: Double, a: Double) {
            val rx = rr(48.0, 60.0) * jit(a, -.1, .4); val ry = rr(50.0, 64.0) * jit(a, -.1, .4)
            s += loop(cx, cy - 20, rx, ry, .07)
            s += dot(cx - rx * .35, cy - 25, 2.6); s += dot(cx + rx * .3, cy - 25, 2.6)
            s += line(listOf(P(cx - 14, cy + 2), P(cx, cy + 8), P(cx + 14, cy + 1)), 1.0)
            var n = 7
            if (a > .6 && r.nextDouble() < .6) n = pick(5.0, 6.0, 8.0, 9.0).toInt()
            for (k in 0 until n) {
                val x = cx - rx * .8 + k * (rx * 1.6 / (n - 1))
                val off = (k - (n - 1) / 2.0) * rr(10.0, 18.0)
                s += line(listOf(P(x, cy + ry * .8 - 20), P(x + off * .5 + rr(-6.0, 6.0), cy + ry * .8 + 30), P(x + off + rr(-8.0, 8.0), cy + ry * .8 + rr(70.0, 100.0))), 1.8)
            }
        }

        fun spider(s: MutableList<List<P>>, cx: Double, cy: Double, a: Double) {
            val rx = rr(30.0, 42.0) * jit(a, -.1, .4); val ry = rr(26.0, 36.0) * jit(a, -.1, .4)
            s += loop(cx, cy, rx, ry, .08)
            s += loop(cx + rx * .95, cy - 4, rx * .45, ry * .5, .06)
            s += dot(cx + rx * 1.1, cy - 8, 2.2)
            var n = 4
            if (a > .6 && r.nextDouble() < .6) n = pick(3.0, 5.0).toInt()
            for (side in listOf(-1, 1)) for (k in 0 until n) {
                val y = cy - ry * .5 + k * 9
                s += line(listOf(P(cx + side * rx * .9, y), P(cx + side * (rx + 28 + k * 5), y - 34 + k * 12), P(cx + side * (rx + 52 + k * 7), y + 34 + k * 10)), 1.5)
            }
        }

        fun bug(s: MutableList<List<P>>, cx: Double, cy: Double, a: Double) {
            val rx = rr(30.0, 38.0) * jit(a, -.1, .35); val ry = rr(40.0, 52.0) * jit(a, -.1, .35)
            s += loop(cx, cy + 20, rx, ry, .07)
            s += loop(cx, cy - ry * .75 + 8, rr(17.0, 22.0), rr(15.0, 19.0), .06)
            s += dot(cx - 7, cy - ry * .75, 2.2); s += dot(cx + 7, cy - ry * .75, 2.2)
            for (side in listOf(-1, 1)) {
                s += line(listOf(P(cx + side * 8, cy - ry * .75 - 8), P(cx + side * 24, cy - ry * .75 - 40)), 1.0)
                for (k in 0 until 3) {
                    val y = cy + 5 + k * 22
                    s += line(listOf(P(cx + side * rx * .9, y), P(cx + side * (rx + 26), y - 10 + k * 14), P(cx + side * (rx + 40), y + 18 + k * 10)), 1.2)
                }
            }
        }

        fun quad(s: MutableList<List<P>>, name: String, cx: Double, cy: Double, a: Double) {
            val (bw0, bh0, hs0) = QUADS.getValue(name)
            val bw = bw0 * jit(a, -.2, .35); val bh = bh0 * jit(a, -.2, .3); val hs = hs0 * jit(a, -.25, .55)
            s += loop(cx, cy, bw, bh, .1)
            var hr = bh * hs
            var hx: Double; var hy: Double
            when (name) {
                "zürafa" -> {
                    hx = cx + bw * .85; hy = cy - bh - rr(85.0, 105.0) * jit(a, -.1, .35)
                    s += line(listOf(P(cx + bw * .45, cy - bh * .85), P(hx - hr * .4, hy + hr * .8)), 1.5)
                    s += line(listOf(P(cx + bw * .8, cy - bh * .5), P(hx + hr * .4, hy + hr * .7)), 1.5)
                    hr = rr(16.0, 22.0)
                    s += loop(hx, hy, hr * 1.3, hr, .05, rot = .2)
                    for (sx in listOf(-.3, .4)) { s += line(listOf(P(hx + sx * hr, hy - hr * .9), P(hx + sx * hr, hy - hr * 1.8)), .6); s += loop(hx + sx * hr, hy - hr * 1.9, 3.0, 3.0, .02) }
                    repeat(r.nextInt(4, 7)) { s += loop(cx - bw * .6 + rr(0.0, 1.2) * bw, cy + rr(-.5, .5) * bh, rr(7.0, 12.0), rr(6.0, 10.0), .15) }
                    s += dot(hx + hr * .35, hy - hr * .2, 2.4)
                }
                "at" -> {
                    hx = cx + bw * .95; hy = cy - bh - 40 * jit(a, -.1, .3)
                    s += line(listOf(P(cx + bw * .5, cy - bh * .85), P(hx - hr * .3, hy + hr * .5)), 1.5)
                    s += line(listOf(P(cx + bw * .85, cy - bh * .4), P(hx + hr * .9, hy + hr * 1.4)), 1.5)
                    s += loop(hx + hr * .4, hy + hr * .3, hr * 1.3, hr * .75, .05, rot = .6)
                    s += dot(hx + hr * .3, hy, 2.4)
                    s += tri(hx - hr * .3, hy - hr * .4, 10.0, 16.0)
                    for (k in 0 until 5) s += line(listOf(P(cx + bw * .5 - k * 4, cy - bh * .8 - k * 7), P(cx + bw * .5 - k * 4 - 14, cy - bh * .8 - k * 7 - 6)), .5)
                }
                else -> {
                    hx = cx + bw * (if (name != "aslan") .9 else .95); hy = cy - bh * (if (name != "domuz") .5 else .15)
                    if (name == "fil") { hx = cx + bw * .95; hy = cy - bh * .35; hr = bh * hs * 1.05 }
                    s += loop(hx, hy, hr * 1.15, hr, .07)
                    s += dot(hx + hr * .45, hy - hr * .25, rr(2.0, 3.0))
                    head(s, name, cx, cy, bw, bh, hx, hy, hr, a)
                }
            }
            val len = bh * when (name) { "zürafa" -> 2.1; "at" -> 1.6; "kedi" -> .8; "domuz" -> .55; "fil" -> 1.0; "tavşan" -> .6; "inek" -> .9; else -> 1.0 } * jit(a, -.15, .4)
            legs(s, cx, cy, bw, bh, 4, len, name == "fil", a)
            if (a > .55 && r.nextDouble() < .7) s += loop(cx + rr(-bw, bw), cy - bh - rr(35.0, 60.0), rr(6.0, 14.0), rr(6.0, 14.0))
        }

        /** What tells the animal apart on its head and behind it: ears, snout, horns, trunk, mane, stripes, tail. */
        fun head(s: MutableList<List<P>>, name: String, cx: Double, cy: Double, bw: Double, bh: Double, hx: Double, hy: Double, hr: Double, a: Double) {
            when (name) {
                "kedi" -> {
                    for (sx in listOf(-.65, .45)) s += tri(hx + sx * hr, hy - hr * .85, hr * .6, hr * .85 * jit(a, 0.0, .4), tilt = sx * 3)
                    for (sy in listOf(-4, 3, 10)) {
                        s += line(listOf(P(hx + hr * 1.0, hy + hr * .35 + sy * .3), P(hx + hr * 1.9, hy + hr * .35 + sy * 1.3)), .5)
                        s += line(listOf(P(hx + hr * .6, hy + hr * .35 + sy * .3), P(hx - hr * .1, hy + hr * .35 + sy * 1.3)), .5)
                    }
                    s += line(listOf(P(cx - bw, cy), P(cx - bw - 30, cy - 25), P(cx - bw - 18, cy - 60), P(cx - bw - 35, cy - 85)), 2.0)
                }
                "köpek" -> {
                    s += loop(hx + hr * 1.1, hy + hr * .3, hr * .65, hr * .42, .06)
                    s += loop(hx + hr * 1.6, hy + hr * .15, 3.5, 3.0, .02)
                    s += loop(hx - hr * .55, hy - hr * .1, hr * .38, hr * .85 * jit(a, 0.0, .3), .08, rot = .15)
                    s += line(listOf(P(cx - bw, cy - 10), P(cx - bw - 28, cy - 35), P(cx - bw - 34, cy - 58)), 2.0)
                    s += line(listOf(P(hx + hr * 1.2, hy + hr * .65), P(hx + hr * 1.15, hy + hr * 1.2)), 1.0)
                }
                "fil" -> {
                    s += loop(hx - hr * .7, hy + hr * .05, hr * .95 * jit(a, 0.0, .35), hr * 1.15 * jit(a, 0.0, .35), .08, rot = .1)
                    s += line(listOf(P(hx + hr * .95, hy + hr * .1), P(hx + hr * 1.5, hy + hr * .9), P(hx + hr * 1.3, hy + hr * 1.9), P(hx + hr * .7, hy + hr * 2.4)), 2.0)
                    s += line(listOf(P(hx + hr * 1.0, hy + hr * .55), P(hx + hr * 1.55, hy + hr * .95)), .8)
                    s += line(listOf(P(cx - bw, cy), P(cx - bw - 12, cy + 30)), 1.2)
                }
                "kaplan" -> {
                    for (sx in listOf(-.6, .5)) s += loop(hx + sx * hr, hy - hr * .95, hr * .3, hr * .3, .05)
                    for (k in 0 until 5) { val x = cx - bw * .6 + k * bw * .3; s += line(listOf(P(x, cy - bh * .8), P(x + rr(-5.0, 5.0), cy + bh * .1)), 1.0) }
                    for (k in 0 until 3) s += line(listOf(P(hx - hr * .5 + k * hr * .5, hy - hr * .7), P(hx - hr * .5 + k * hr * .5, hy - hr * .3)), .5)
                    s += line(listOf(P(cx - bw, cy), P(cx - bw - 40, cy - 18), P(cx - bw - 60, cy - 10)), 2.0)
                }
                "tavşan" -> {
                    for (sx in listOf(-.35, .35)) s += loop(hx + sx * hr, hy - hr * 2.1, hr * .28, hr * 1.0 * jit(a, 0.0, .35), .06, rot = sx * .25)
                    s += loop(cx - bw - 10, cy, 10.0, 10.0, .05)
                    s += line(listOf(P(hx + hr * .9, hy + hr * .4), P(hx + hr * .9, hy + hr * .75)), .5)
                }
                "domuz" -> {
                    s += loop(hx + hr * 1.0, hy + hr * .15, hr * .45, hr * .5, .05)
                    s += dot(hx + hr * .95, hy + hr * .1, 1.6); s += dot(hx + hr * 1.2, hy + hr * .25, 1.6)
                    s += tri(hx - hr * .2, hy - hr * .85, hr * .5, hr * .55)
                    s += line(listOf(P(cx - bw, cy - 5), P(cx - bw - 20, cy - 22), P(cx - bw - 10, cy - 34), P(cx - bw - 26, cy - 34)), 1.5)
                }
                "inek" -> {
                    s += loop(hx + hr * .9, hy + hr * .45, hr * .55, hr * .4, .06)
                    s += dot(hx + hr * .9, hy + hr * .4, 1.6)
                    for (sx in listOf(-.55, .45)) s += line(listOf(P(hx + sx * hr, hy - hr * .95), P(hx + sx * hr * 1.3, hy - hr * 1.5), P(hx + sx * hr * 1.8, hy - hr * 1.3)), 1.0)
                    repeat(r.nextInt(3, 5)) { s += loop(cx - bw * .6 + rr(0.0, 1.2) * bw, cy + rr(-.5, .4) * bh, rr(10.0, 18.0), rr(8.0, 13.0), .25) }
                    s += line(listOf(P(cx - bw, cy), P(cx - bw - 8, cy + 40)), 1.2)
                    s += loop(cx - bw - 8, cy + 45, 5.0, 7.0, .1)
                }
                "aslan" -> {
                    s += loop(hx, hy, hr * 1.9, hr * 1.8, .2, over = .1, amp = 2.5)
                    s += loop(hx, hy, hr * 1.35, hr * 1.25, .15, over = .1, amp = 2.0)
                    s += line(listOf(P(cx - bw, cy), P(cx - bw - 35, cy + 10), P(cx - bw - 45, cy + 30)), 2.0)
                    s += loop(cx - bw - 45, cy + 34, 6.0, 8.0, .1)
                }
            }
        }
    }
}
