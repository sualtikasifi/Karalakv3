package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * Where the three bands of a [StretchBackground] land, in pixels: the top band from [off] down [topDst], the middle band
 * [midDst] (never less than nothing) and the bottom band always ending exactly on the bottom edge, at [bottomY].
 *
 * The bottom band is anchored to the bottom whatever happens, because everything drawn over the scene (the answer tray,
 * the joker tiles, the send button) is placed from the bottom up. When the space is too short for both bands, the bottom
 * one used to start right under the top one and so ran past the bottom edge: the painted buttons slid down while what
 * sits on them stayed put, and the pictures looked lifted out of their buttons. Now the bottom band covers the lower end
 * of the top band instead (see [PaintedBands.fit], which keeps that from happening at all on the guessing screen).
 */
internal data class BandLayout(val off: Int, val topDst: Int, val midDst: Int, val bottomY: Int, val botDst: Int)

internal fun bandLayout(h: Int, off: Int, topDst: Int, botDst: Int): BandLayout =
    BandLayout(off, topDst, (h - off - topDst - botDst).coerceAtLeast(0), h - botDst, botDst)

/** Fitting a painted scene's bands into a box that is too short for them, by giving up plain stretches of the art. */
object PaintedBands {
    /** The top band's end and the bottom band's start to use: each moved into the plain part of the art only as far as needed. */
    data class Fit(val topEnd: Float, val bottomStart: Float)

    /**
     * The bands need [needArt] art units of height and the box has [haveArt]. The shortfall is taken first from the
     * bottom band's start (up to [bottomStartMax]), then from the top band's end (down to [topEndMin]): both limits lie in
     * the part of the picture that is the same plain paper row after row, so cutting there leaves no seam.
     */
    fun fit(needArt: Float, haveArt: Float, topEnd: Float, topEndMin: Float, bottomStart: Float, bottomStartMax: Float): Fit {
        var short = (needArt - haveArt).coerceAtLeast(0f)
        val fromBottom = minOf(short, (bottomStartMax - bottomStart).coerceAtLeast(0f))
        short -= fromBottom
        val fromTop = minOf(short, (topEnd - topEndMin).coerceAtLeast(0f))
        return Fit(topEnd - fromTop, bottomStart + fromBottom)
    }
}

/**
 * A full-screen painted scene cut into three bands: a top and a bottom band drawn at their natural proportions, and a
 * middle band (only straight frame sides in the art) that stretches to whatever height is left. All measurements are in
 * "art units" of the source picture ([artHeight] units tall, as wide as the screen is). [topFrom]..[topEnd] is the part
 * of the top band that is shown (so the very top can be dropped on a short screen), [bottomStart]..[bottomTo] likewise
 * for the bottom band, and [shift] pushes the whole picture down (a tall status bar).
 */
@Composable
fun StretchBackground(
    res: Int,
    artHeight: Float,
    topFrom: Float,
    topEnd: Float,
    bottomStart: Float,
    bottomTo: Float,
    modifier: Modifier = Modifier,
    shift: Dp = Dp.Hairline
) {
    val img: ImageBitmap = ImageBitmap.imageResource(res)
    Box(
        modifier = modifier.drawBehind {
            val ks = img.height / artHeight
            val unit = size.width / img.width * ks
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            val off = shift.toPx().roundToInt().coerceAtLeast(0)
            val topDst = ((topEnd - topFrom) * unit).roundToInt()
            val botDst = ((bottomTo - bottomStart) * unit).roundToInt()
            val bands = bandLayout(h, off, topDst, botDst)
            fun slice(srcA: Float, srcB: Float, dy: Int, dh: Int) {
                if (dh <= 0) return
                val sy = (srcA * ks).roundToInt()
                val sh = ((srcB - srcA) * ks).roundToInt().coerceAtLeast(1)
                drawImage(
                    image = img,
                    srcOffset = IntOffset(0, sy),
                    srcSize = IntSize(img.width, sh),
                    dstOffset = IntOffset(0, dy),
                    dstSize = IntSize(w, dh),
                    filterQuality = FilterQuality.Medium
                )
            }
            if (off > 0) slice(topFrom, topFrom + 1f, 0, off)
            slice(topFrom, topEnd, off, topDst)
            slice(topEnd, bottomStart, off + topDst, bands.midDst)
            // anchored to the bottom edge, where everything over the scene is placed from (see BandLayout)
            slice(bottomStart, bottomTo, bands.bottomY, botDst)
        }
    )
}
