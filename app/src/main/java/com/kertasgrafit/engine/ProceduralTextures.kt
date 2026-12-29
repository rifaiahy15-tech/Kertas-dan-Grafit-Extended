package com.kertasgrafit.engine

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.PaperTone
import com.kertasgrafit.model.PaperType
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object ProceduralTextures {

    private class DeterministicRng(seed: Long = 1337L) {
        private var state = seed and 0x7FFFFFFFL
        fun nextFloat(): Float {
            state = (state * 16807L) % 2147483647L
            if (state <= 0L) state += 2147483646L
            return (state - 1L).toFloat() / 2147483646f
        }
    }

    private val grainTileCache = HashMap<String, Bitmap>()
    private val graphiteStampCache = HashMap<Long, Bitmap>()
    private var eraserStampCache: Bitmap? = null

    fun createWoodColorBitmap(size: Int = 1024): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.rgb(0x5b, 0x3c, 0x26))

        val rng = DeterministicRng(4242L)
        val plankH = size / 4f
        val path = Path()
        for (p in 0 until 4) {
            val y0 = p * plankH
            val hueShift = if (p % 2 == 0) 7 else -7
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(88 + hueShift, 57 + hueShift, 35 + hueShift)
            canvas.drawRect(0f, y0, size.toFloat(), y0 + plankH, paint)

            paint.style = Paint.Style.STROKE
            for (i in 0 until 120) {
                val gy = y0 + rng.nextFloat() * plankH
                val alpha = (0.04f + rng.nextFloat() * 0.1f)
                val dark = rng.nextFloat() > 0.35f
                paint.color = if (dark) {
                    Color.argb((alpha * 255).roundToInt().coerceIn(0, 255), 34, 19, 10)
                } else {
                    Color.argb((alpha * 0.7f * 255).roundToInt().coerceIn(0, 255), 138, 96, 62)
                }
                paint.strokeWidth = 0.8f + rng.nextFloat() * 2.4f
                path.reset()
                path.moveTo(0f, gy)
                val freq = 0.008f + rng.nextFloat() * 0.012f
                val amp = 1.5f + rng.nextFloat() * 4f
                var x = 24
                while (x <= size) {
                    val cy = gy + sin(x * freq + p * 2.1f + i * 0.1f) * amp
                    path.lineTo(x.toFloat(), cy)
                    x += 24
                }
                canvas.drawPath(path, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((0.55f * 255).roundToInt(), 20, 11, 6)
            canvas.drawRect(0f, y0, size.toFloat(), y0 + 3f, paint)
        }
        return bmp
    }

    fun createFloorWoodBitmap(size: Int = 512): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        canvas.drawColor(Color.rgb(0x7e, 0x5d, 0x40))
        val planks = 6
        val pH = size / planks.toFloat()
        for (i in 0 until planks) {
            val y = i * pH
            val shift = (i * 17) % 12 - 6
            paint.color = Color.rgb(124 + shift, 92 + shift, 64 + shift)
            canvas.drawRect(0f, y, size.toFloat(), y + pH, paint)
            paint.color = Color.argb((0.36f * 255).roundToInt(), 38, 22, 12)
            canvas.drawRect(0f, y, size.toFloat(), y + 2f, paint)
        }
        return bmp
    }

    fun createGrassBitmap(size: Int = 512): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        canvas.drawColor(Color.rgb(0x68, 0x9c, 0x49))
        for (i in 0 until 2400) {
            val x = ((i * 137) % size).toFloat()
            val y = ((i * 293) % size).toFloat()
            paint.color = when (i % 3) {
                0 -> Color.argb((0.34f * 255).roundToInt(), 132, 178, 86)
                1 -> Color.argb((0.28f * 255).roundToInt(), 72, 120, 48)
                else -> Color.argb((0.25f * 255).roundToInt(), 116, 162, 74)
            }
            canvas.drawRect(x, y, x + 3f, y + 7f, paint)
        }
        return bmp
    }

    fun createCarpetBitmap(): Bitmap {
        val w = 512
        val h = 704
        val wf = w.toFloat()
        val hf = h.toFloat()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.rgb(0xd3, 0xcd, 0xc3))

        for (i in 0 until 6500) {
            val x = ((i * 197 + 13) % w).toFloat()
            val y = ((i * 313 + 29) % h).toFloat()
            paint.color = if (i % 2 == 0) {
                Color.argb((0.08f * 255).roundToInt(), 255, 252, 247)
            } else {
                Color.argb((0.05f * 255).roundToInt(), 62, 58, 54)
            }
            canvas.drawRect(x, y, x + 2f, y + 3f, paint)
        }

        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(0x7e, 0x8c, 0x88)
        canvas.drawRoundRect(
            RectF(wf * 0.34f, hf * 0.08f, wf * 0.90f, hf * 0.50f),
            42f, 42f, paint
        )

        paint.color = Color.rgb(0xb4, 0xa5, 0x94)
        canvas.drawRoundRect(
            RectF(wf * 0.46f, hf * 0.56f, wf * 0.90f, hf * 0.88f),
            90f, 90f, paint
        )

        val archOuter = Path().apply {
            moveTo(wf * 0.09f, hf * 0.92f)
            lineTo(wf * 0.09f, hf * 0.36f)
            val r = wf * 0.46f
            arcTo(RectF(wf * 0.09f - r, hf * 0.36f - r, wf * 0.09f + r, hf * 0.36f + r), -90f, 90f, false)
            lineTo(wf * 0.55f, hf * 0.92f)
            close()
        }
        paint.color = Color.rgb(0x36, 0x39, 0x3e)
        canvas.drawPath(archOuter, paint)

        val archInner = Path().apply {
            moveTo(wf * 0.21f, hf * 0.92f)
            lineTo(wf * 0.21f, hf * 0.58f)
            val r = wf * 0.13f
            arcTo(RectF(wf * 0.34f - r, hf * 0.58f - r, wf * 0.34f + r, hf * 0.58f + r), 180f, 180f, false)
            lineTo(wf * 0.47f, hf * 0.92f)
            close()
        }
        paint.color = Color.rgb(0xd3, 0xcd, 0xc3)
        canvas.drawPath(archInner, paint)

        paint.style = Paint.Style.STROKE
        paint.color = Color.rgb(0x2b, 0x2d, 0x31)
        paint.strokeWidth = 6f
        canvas.drawCircle(wf * 0.62f, hf * 0.31f, wf * 0.17f, paint)

        paint.color = Color.rgb(0xed, 0xe9, 0xe1)
        paint.strokeWidth = 5f
        val wave = Path().apply {
            moveTo(wf * 0.12f, hf * 0.21f)
            quadTo(wf * 0.48f, hf * 0.14f, wf * 0.84f, hf * 0.26f)
        }
        canvas.drawPath(wave, paint)

        paint.color = Color.rgb(0x36, 0x39, 0x3e)
        paint.strokeWidth = 4f
        canvas.drawLine(wf * 0.56f, hf * 0.72f, wf * 0.82f, hf * 0.72f, paint)

        paint.style = Paint.Style.FILL
        for (y in 0 until h step 3) {
            paint.color = if (y % 6 == 0) {
                Color.argb((0.032f * 255).roundToInt(), 255, 255, 255)
            } else {
                Color.argb((0.038f * 255).roundToInt(), 28, 28, 30)
            }
            canvas.drawRect(0f, y.toFloat(), wf, y + 1f, paint)
        }
        for (x in 0 until w step 4) {
            paint.color = Color.argb((0.02f * 255).roundToInt(), 28, 28, 30)
            canvas.drawRect(x.toFloat(), 0f, x + 1f, hf, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.color = Color.argb((0.28f * 255).roundToInt(), 54, 57, 62)
        paint.strokeWidth = 10f
        canvas.drawRect(5f, 5f, wf - 5f, hf - 5f, paint)
        return bmp
    }

    fun createSkyBackdropBitmap(mode: TimeOfDay): Bitmap {
        val w = if (mode == TimeOfDay.NIGHT) 1024 else 64
        val h = 512
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        val grad = if (mode == TimeOfDay.NIGHT) {
            LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFF040813.toInt(), 0xFF0B152A.toInt(), 0xFF13223E.toInt(), 0xFF101C2D.toInt()),
                floatArrayOf(0f, 0.45f, 0.74f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFF74BAE8.toInt(), 0xFFA9D7F5.toInt(), 0xFFDCEEFA.toInt(), 0xFFCCE2C6.toInt()),
                floatArrayOf(0f, 0.50f, 0.75f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        paint.shader = grad
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        if (mode == TimeOfDay.NIGHT) {
            for (i in 0 until 360) {
                val sx = ((i * 263 + 47) % w).toFloat()
                val sy = ((i * 131 + 23) % 330).toFloat()
                val alpha = 0.35f + ((i * 37) % 60) / 100f
                val size = if (i % 11 == 0) 2f else 1f
                paint.color = Color.argb((alpha * 255).roundToInt().coerceIn(0, 255), 232, 240, 255)
                canvas.drawRect(sx, sy, sx + size, sy + size, paint)
            }
        }
        return bmp
    }

    private fun drawTrackedText(canvas: Canvas, text: String, cx: Float, cy: Float, trackingPx: Float, paint: Paint) {
        if (trackingPx <= 0f) {
            paint.textAlign = Paint.Align.CENTER
            val fm = paint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(text, cx, baseline, paint)
            return
        }
        val widths = FloatArray(text.length) { i -> paint.measureText(text, i, i + 1) }
        val totalW = widths.sum() + trackingPx * (text.length - 1).coerceAtLeast(0)
        var x = cx - totalW * 0.5f
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) * 0.5f
        paint.textAlign = Paint.Align.LEFT
        for (i in text.indices) {
            canvas.drawText(text, i, i + 1, x, baseline, paint)
            x += widths[i] + trackingPx
        }
    }

    fun createCoverBitmap(bookType: BookType, label: String, typeface: Typeface?, maxSize: Int = 1024): Bitmap {
        val texSize = BookMath.computeCoverTextureSize(bookType, maxSize)
        val w = texSize.w
        val h = texSize.h
        val wf = w.toFloat()
        val hf = h.toFloat()
        val sc = maxSize / 1024f
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val spec = BookMath.BOOK_SPECS.getValue(bookType)
        val cHex = spec.coverColorHex
        val r = (cHex shr 16) and 0xFF
        val g = (cHex shr 8) and 0xFF
        val b = cHex and 0xFF

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.rgb(r, g, b))

        val rng = DeterministicRng(7001L + bookType.ordinal * 313L)
        paint.style = Paint.Style.FILL
        val grainCount = if (maxSize <= 256) 900 else 6500
        for (i in 0 until grainCount) {
            val px = rng.nextFloat() * wf
            val py = rng.nextFloat() * hf
            val light = rng.nextFloat() > 0.5f
            paint.color = if (light) Color.argb(8, 255, 255, 255) else Color.argb(12, 0, 0, 0)
            val radius = (0.8f + rng.nextFloat() * 2.0f) * sc
            canvas.drawCircle(px, py, radius, paint)
        }

        if (bookType == BookType.LEATHER) {
            paint.style = Paint.Style.STROKE
            paint.color = Color.argb(140, 222, 178, 102)
            paint.strokeWidth = 4f * sc
            val m1 = 46f * sc
            canvas.drawRect(m1, m1, wf - m1, hf - m1, paint)
            paint.color = Color.argb(64, 255, 232, 195)
            paint.strokeWidth = 2f * sc
            paint.pathEffect = DashPathEffect(floatArrayOf(10f * sc, 8f * sc), 0f)
            val m2 = 62f * sc
            canvas.drawRect(m2, m2, wf - m2, hf - m2, paint)
            paint.pathEffect = null
        } else if (bookType == BookType.SKETCHBOOK && maxSize > 256) {
            paint.style = Paint.Style.STROKE
            paint.color = Color.argb(7, 255, 255, 255)
            paint.strokeWidth = 1f
            for (x in 0 until w step 6) {
                canvas.drawLine(x.toFloat(), 0f, x.toFloat(), hf, paint)
            }
            for (y in 0 until h step 6) {
                canvas.drawLine(0f, y.toFloat(), wf, y.toFloat(), paint)
            }
        }

        val isSketch = bookType == BookType.SKETCHBOOK
        val centerX = wf * 0.5f
        val plateW = (wf * if (isSketch) 0.72f else 0.68f).roundToInt().toFloat()
        val plateH = (if (isSketch) 152f else 128f) * sc
        val plateX = centerX - plateW * 0.5f
        val plateY = if (isSketch) (hf * 0.30f).roundToInt().toFloat() else hf * 0.25f

        paint.style = Paint.Style.FILL
        paint.color = Color.argb(46, 0, 0, 0)
        canvas.drawRect(plateX, plateY, plateX + plateW, plateY + plateH, paint)

        paint.style = Paint.Style.STROKE
        paint.color = if (bookType == BookType.LEATHER) Color.argb(184, 224, 182, 110) else Color.argb(82, 255, 255, 255)
        paint.strokeWidth = (if (isSketch) 3.0f else 2.5f) * sc
        canvas.drawRect(plateX, plateY, plateX + plateW, plateY + plateH, paint)

        paint.style = Paint.Style.FILL
        paint.color = if (bookType == BookType.LEATHER) 0xFFE8C47A.toInt() else 0xFFF2ECE4.toInt()
        paint.typeface = Typeface.create(typeface ?: Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = (if (isSketch) 44f else 36f) * sc
        drawTrackedText(
            canvas,
            label.uppercase(),
            centerX,
            if (isSketch) plateY + plateH * 0.39f else plateY + 48f * sc,
            (if (isSketch) 2.6f else 2.0f) * sc,
            paint
        )

        paint.typeface = Typeface.create(typeface ?: Typeface.DEFAULT, Typeface.NORMAL)
        paint.textSize = (if (isSketch) 21f else 19f) * sc
        paint.color = if (bookType == BookType.LEATHER) Color.argb(199, 232, 196, 122) else Color.argb(173, 242, 236, 228)
        drawTrackedText(
            canvas,
            "EDISI STUDIO · 16 HALAMAN",
            centerX,
            if (isSketch) plateY + plateH * 0.72f else plateY + 90f * sc,
            (if (isSketch) 1.6f else 1.4f) * sc,
            paint
        )
        return bmp
    }

    fun createPaperEdgeBitmap(tone: PaperTone, isNightClean: Boolean = false): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        val bg = when {
            isNightClean -> 0xFFE7EAF0.toInt()
            tone == PaperTone.CREAM -> 0xFFDFD4BC.toInt()
            else -> 0xFFEBE9E1.toInt()
        }
        canvas.drawColor(bg)
        for (y in 0 until size step 3) {
            paint.color = if (y % 6 == 0) {
                if (isNightClean) Color.argb(26, 90, 100, 120) else Color.argb(36, 60, 45, 28)
            } else {
                Color.argb(56, 255, 255, 255)
            }
            canvas.drawRect(0f, y.toFloat(), size.toFloat(), y + 1f, paint)
        }
        return bmp
    }

    fun createFlashlightPoolBitmap(size: Int = 84): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val half = size * 0.5f
        val edgeStart = 0.94f
        val edgeEnd = 0.995f
        for (y in 0 until size) {
            val dy = (y + 0.5f - half) / half
            for (x in 0 until size) {
                val dx = (x + 0.5f - half) / half
                val r = hypot(dx, dy)
                val idx = y * size + x
                if (r >= edgeEnd) {
                    pixels[idx] = 0
                    continue
                }
                val alpha = if (r > edgeStart) 0.5f else 1.0f
                val a = (255f * alpha).roundToInt().coerceIn(0, 255)
                pixels[idx] = Color.argb(a, 255, 244, 218)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun getPaperGrainTile(paperType: PaperType, paperTone: PaperTone): Bitmap {
        val key = "${paperTone.id}|${if (paperType == PaperType.BLANK) "blank" else "std"}"
        grainTileCache[key]?.takeIf { !it.isRecycled }?.let { return it }
        val tSize = 256
        val bmp = Bitmap.createBitmap(tSize, tSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        val fiberAlpha = if (paperType == PaperType.BLANK) 0.068f else 0.045f
        paint.color = if (paperTone == PaperTone.CREAM) {
            Color.argb((fiberAlpha * 255).roundToInt(), 128, 98, 60)
        } else {
            Color.argb((fiberAlpha * 0.72f * 255).roundToInt(), 116, 118, 128)
        }
        val count = if (paperType == PaperType.BLANK) 520 else 280
        for (i in 0 until count) {
            val rx = ((i.toLong() * 73856093L) % tSize).let { if (it < 0) it + tSize else it }.toFloat()
            val ry = ((i.toLong() * 19349663L) % tSize).let { if (it < 0) it + tSize else it }.toFloat()
            canvas.drawRect(rx, ry, rx + 2f, ry + 1.5f, paint)
        }
        grainTileCache[key] = bmp
        return bmp
    }

    fun drawPaperBackground(
        canvas: Canvas,
        w: Int,
        h: Int,
        paperType: PaperType,
        paperTone: PaperTone,
        pageNumber: Int,
        isLeftPage: Boolean,
        topBound: Boolean = false,
        isNightClean: Boolean = false,
        typeface: Typeface? = null
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val cleanTone = if (isNightClean) PaperTone.WHITE else paperTone
        val baseColor = when {
            isNightClean -> 0xFFF3F5F8.toInt()
            paperTone == PaperTone.CREAM -> 0xFFF3EBD7.toInt()
            else -> 0xFFFAF8F2.toInt()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(baseColor)

        if (!isNightClean) {
            val tile = getPaperGrainTile(paperType, paperTone)
            paint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            canvas.drawRect(0f, 0f, wf, hf, paint)
            paint.shader = null

            val c0 = if (isLeftPage) Color.TRANSPARENT else Color.argb(51, 48, 34, 20)
            val c1 = if (isLeftPage) Color.argb(51, 48, 34, 20) else Color.TRANSPARENT
            paint.shader = if (topBound) {
                if (isLeftPage) LinearGradient(0f, hf * 0.84f, 0f, hf, c0, c1, Shader.TileMode.CLAMP)
                else LinearGradient(0f, 0f, 0f, hf * 0.16f, c0, c1, Shader.TileMode.CLAMP)
            } else {
                if (isLeftPage) LinearGradient(wf * 0.82f, 0f, wf, 0f, c0, c1, Shader.TileMode.CLAMP)
                else LinearGradient(0f, 0f, wf * 0.18f, 0f, c0, c1, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, wf, hf, paint)
            paint.shader = null
        }

        val lineInk = if (cleanTone == PaperTone.CREAM) {
            Color.argb(128, 74, 102, 138)
        } else {
            Color.argb(117, 72, 108, 158)
        }
        val marginInk = if (cleanTone == PaperTone.CREAM) {
            Color.argb(140, 182, 74, 68)
        } else {
            Color.argb(128, 194, 74, 68)
        }

        paint.style = Paint.Style.STROKE
        when (paperType) {
            PaperType.LINED -> {
                val topMargin = (hf * 0.095f).roundToInt()
                val rowH = (hf * 0.036f).roundToInt().coerceAtLeast(8)
                paint.color = lineInk
                paint.strokeWidth = 2.0f
                var y = topMargin
                val limit = (hf - hf * 0.055f)
                while (y < limit) {
                    canvas.drawLine(wf * 0.04f, y.toFloat(), wf * 0.96f, y.toFloat(), paint)
                    y += rowH
                }
                paint.color = marginInk
                paint.strokeWidth = 2.4f
                val mx = wf * 0.13f
                canvas.drawLine(mx, 0f, mx, hf, paint)
            }
            PaperType.GRID -> {
                val step = (wf / 24f).roundToInt().coerceAtLeast(8)
                paint.strokeWidth = 1.9f
                var x = step
                while (x < w) {
                    paint.color = if (x % (step * 4) == 0) {
                        Color.argb(173, 52, 82, 118)
                    } else {
                        Color.argb(107, 58, 88, 124)
                    }
                    canvas.drawLine(x.toFloat(), 0f, x.toFloat(), hf, paint)
                    x += step
                }
                var y = step
                while (y < h) {
                    paint.color = if (y % (step * 4) == 0) {
                        Color.argb(173, 52, 82, 118)
                    } else {
                        Color.argb(107, 58, 88, 124)
                    }
                    canvas.drawLine(0f, y.toFloat(), wf, y.toFloat(), paint)
                    y += step
                }
            }
            PaperType.DOT -> {
                paint.style = Paint.Style.FILL
                paint.color = if (cleanTone == PaperTone.CREAM) {
                    Color.argb(168, 78, 66, 54)
                } else {
                    Color.argb(153, 76, 86, 102)
                }
                val step = (wf / 22f).roundToInt().coerceAtLeast(8)
                val maxW = wf - step * 0.5f
                val maxH = hf - step * 0.5f
                var x = step.toFloat()
                while (x < maxW) {
                    var y = step.toFloat()
                    while (y < maxH) {
                        canvas.drawCircle(x, y, 2.7f, paint)
                        y += step
                    }
                    x += step
                }
            }
            PaperType.BLANK -> Unit
        }

        paint.style = Paint.Style.FILL
        paint.color = if (cleanTone == PaperTone.CREAM) {
            Color.argb(122, 95, 80, 62)
        } else {
            Color.argb(115, 90, 95, 105)
        }
        paint.typeface = Typeface.create(typeface ?: Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 22f
        paint.textAlign = if (isLeftPage) Paint.Align.LEFT else Paint.Align.RIGHT
        canvas.drawText(pageNumber.toString(), if (isLeftPage) 44f else wf - 44f, hf - 34f, paint)
    }

    fun getGraphiteStamp(colorArgb: Int, grade: PencilGrade): Bitmap {
        val key = (colorArgb.toLong() shl 4) or grade.ordinal.toLong()
        graphiteStampCache[key]?.takeIf { !it.isRecycled }?.let { return it }

        val size = 64
        val half = size * 0.5f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = Color.red(colorArgb)
        val g = Color.green(colorArgb)
        val b = Color.blue(colorArgb)
        val opaqueColor = Color.rgb(r, g, b)
        val transparentColor = Color.argb(0, r, g, b)

        paint.shader = RadialGradient(
            half, half, half * 0.9f,
            intArrayOf(opaqueColor, opaqueColor, transparentColor),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.alpha = (0.36f * 255).roundToInt()
        canvas.drawCircle(half, half, half * 0.9f, paint)
        paint.shader = null

        val speckCount = (44f * grade.grainDensity).roundToInt()
        val rng = DeterministicRng(1337L)
        for (i in 0 until speckCount) {
            val ang = rng.nextFloat() * PI.toFloat() * 2f
            val dist = rng.nextFloat().pow(0.62f) * half * 0.92f
            val gx = half + cos(ang) * dist
            val gy = half + sin(ang) * dist
            val radius = 1.1f + rng.nextFloat() * 3.2f
            val alpha = 0.28f + rng.nextFloat() * 0.58f
            paint.color = Color.argb((alpha * 255).roundToInt().coerceIn(0, 255), r, g, b)
            canvas.drawCircle(gx, gy, radius, paint)
        }
        graphiteStampCache[key] = bmp
        return bmp
    }

    fun getEraserStamp(): Bitmap {
        eraserStampCache?.takeIf { !it.isRecycled }?.let { return it }
        val size = 64
        val half = size * 0.5f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = RadialGradient(
            half, half, half,
            intArrayOf(Color.argb(255, 0, 0, 0), Color.argb(166, 0, 0, 0), Color.argb(0, 0, 0, 0)),
            floatArrayOf(0.14f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        eraserStampCache = bmp
        return bmp
    }
}
