// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.Size
import android.util.SizeF
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** Draws the pictures of the widgets. All sizes are in dp, [scale] turns them into pixels. */
class WidgetPictures(private val context: Context, private val scale: Float) {
    private val loaded = HashMap<Long, Bitmap?>()

    private fun px(dp: Float) = dp * scale
    private fun page(w: Float, h: Float) = Bitmap.createBitmap(max(1, px(w).roundToInt()), max(1, px(h).roundToInt()), Bitmap.Config.ARGB_8888)

    /** Android's small picture of a photo. Null when the file is damaged or gone. */
    fun photo(item: Media): Bitmap? = loaded.getOrPut(item.key) {
        runCatching {
            val small = context.contentResolver.loadThumbnail(item.uri, Size(1024, 1024), null)
            if (small.config == Bitmap.Config.HARDWARE) small.copy(Bitmap.Config.ARGB_8888, false) else small
        }.getOrNull()
    }

    /** Fills the space with a photo. A tall photo keeps more of its upper part, where faces usually are. */
    private fun fitted(photo: Bitmap, w: Float, h: Float): Bitmap = page(w, h).also { out ->
        val grow = max(out.width / photo.width.toFloat(), out.height / photo.height.toFloat())
        val extra = out.height - photo.height * grow
        val move = Matrix().apply { setScale(grow, grow); postTranslate((out.width - photo.width * grow) / 2, extra * if (photo.height > photo.width) .36f else .5f) }
        Canvas(out).drawBitmap(photo, move, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    /** The picture from the icon: two mountains, the sun and the water. */
    private fun art(w: Float, h: Float): Bitmap = page(w, h).also { out ->
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val grow = max(out.width / 108f, out.height / 84f)
        c.drawColor(Color.rgb(0xFF, 0x94, 0x68))
        c.translate((out.width - 108 * grow) / 2, (out.height - 84 * grow) / 2); c.scale(grow, grow); c.translate(-10f, -22f)
        p.color = Color.rgb(0xFF, 0xE0, 0x8A); c.drawCircle(84f, 50f, 13f, p)
        p.color = Color.WHITE
        c.drawPath(Path().apply { moveTo(-40f, 130f); lineTo(46f, 46f); lineTo(74f, 82f); lineTo(88f, 68f); lineTo(150f, 128f); lineTo(150f, 190f); lineTo(-40f, 190f); close() }, p)
        p.color = Color.rgb(0x8F, 0x86, 0xF2)
        c.drawPath(Path().apply { moveTo(-40f, 100f); quadTo(40f, 66f, 70f, 80f); quadTo(100f, 94f, 170f, 72f); lineTo(170f, 190f); lineTo(-40f, 190f); close() }, p)
    }

    /** White words need a dark enough ground. A bright photo gets more shade than a dark one. */
    private fun shade(full: Bitmap, words: RectF) {
        val l = words.left.toInt().coerceIn(0, full.width - 1); val t = words.top.toInt().coerceIn(0, full.height - 1)
        val part = Bitmap.createBitmap(full, l, t, (words.width().toInt()).coerceIn(1, full.width - l), words.height().toInt().coerceIn(1, full.height - t))
        val few = Bitmap.createScaledBitmap(part, 8, 6, true)
        val light = (0 until 48).map { Color.luminance(few.getPixel(it % 8, it / 8)) }.sortedDescending().take(8).average()
        val need = if (light <= .16) .3 else 1 - (.16 / light).pow(1 / 2.2)
        val dark = Paint()
        val top = (words.top - px(56f)).coerceAtLeast(0f)
        val at = ((words.top - top) / (full.height - top)).coerceIn(.05f, .95f)
        // It starts slowly, so nobody sees where it begins.
        dark.shader = LinearGradient(0f, top, 0f, full.height.toFloat(), intArrayOf(0, black(need * .1), black(need * .38), black(need * .8), black(need), black(max(need, .74))), floatArrayOf(0f, at * .25f, at * .55f, at * .85f, at, 1f), Shader.TileMode.CLAMP)
        Canvas(full).drawRect(0f, top, full.width.toFloat(), full.height.toFloat(), dark)
    }

    private fun black(part: Double) = Color.argb((part.coerceIn(0.0, 1.0) * 255).roundToInt(), 0, 0, 0)

    private fun cut(full: Bitmap, frames: List<RectF>, radius: Float): Bitmap {
        val out = Bitmap.createBitmap(full.width, full.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(full, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        frames.forEach { Canvas(out).drawRoundRect(it, px(radius), px(radius), p) }
        return out
    }

    /** One picture across three frames, the middle one taller, like the icon. [words] is the height of the words in the first frame. */
    fun panes(photo: Bitmap?, w: Float, h: Float, tall: Boolean, words: Float = 0f): Bitmap {
        val full = if (photo != null) fitted(photo, w, h) else art(w, h)
        val pane = (w - 2 * GAP) / 3
        val side = h * if (tall) .88f else .86f
        val frames = (0..2).map { i ->
            val high = if (i == 1) h else side
            RectF(px(i * (pane + GAP)), px((h - high) / 2), px(i * (pane + GAP) + pane), px((h + high) / 2))
        }
        if (words > 0) {
            // Only the first frame carries words, so only that part gets darker.
            val first = Bitmap.createBitmap(full, 0, 0, frames[0].right.roundToInt().coerceIn(1, full.width), frames[0].bottom.roundToInt().coerceIn(1, full.height)).copy(Bitmap.Config.ARGB_8888, true)
            shade(first, RectF(px(8f), first.height - px(12f + words), first.width.toFloat(), first.height - px(8f)))
            Canvas(full).drawBitmap(first, 0f, 0f, null)
        }
        return cut(full, frames, if (tall) 22f else 20f)
    }

    /** One picture with round corners. */
    fun single(photo: Bitmap?, w: Float, h: Float, radius: Float, words: Float = 0f): Bitmap {
        val full = if (photo != null) fitted(photo, w, h) else art(w, h)
        if (words > 0) shade(full, RectF(px(8f), full.height - px(12f + words), full.width - px(8f), full.height - px(8f)))
        return cut(full, listOf(RectF(0f, 0f, full.width.toFloat(), full.height.toFloat())), radius)
    }

    companion object {
        private const val GAP = 8f

        /** The sizes of the tiles in Favorites, in the same proportions as the layouts. [w] and [h] are the space inside the card. */
        fun tiles(form: Form, count: Int, w: Float, h: Float): List<SizeF> {
            val g = 4f
            return when {
                count <= 1 -> listOf(SizeF(w, h))
                form == Form.Tall && count == 2 -> List(2) { SizeF(w, (h - g) / 2) }
                form == Form.Tall -> {
                    val top = (h - g) * 170 / 253; val low = (h - g) * 83 / 253
                    if (count == 3) listOf(SizeF(w, top), SizeF((w - g) / 2, low), SizeF((w - g) / 2, low))
                    else {
                        val side = (w - g) * 81 / 245; val small = (w - 2 * g) / 3
                        listOf(SizeF((w - g) * 164 / 245, top), SizeF(side, (top - g) / 2), SizeF(side, (top - g) / 2)) + List(3) { SizeF(small, low) }
                    }
                }
                count == 2 -> List(2) { SizeF((w - g) / 2, h) }
                else -> {
                    val rest = (w - g) * 123 / 245; val half = (h - g) / 2
                    listOf(SizeF((w - g) * 122 / 245, h)) + if (count == 3) List(2) { SizeF(rest, half) } else List(4) { SizeF((rest - g) / 2, half) }
                }
            }
        }
    }
}
