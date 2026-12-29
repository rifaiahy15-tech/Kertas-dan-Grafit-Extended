package com.kertasgrafit.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.SystemClock
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.PaperTone
import com.kertasgrafit.model.PaperType
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import android.graphics.BitmapFactory
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class StrokeSegment(
    val x0: Float,
    val y0: Float,
    val cx: Float,
    val cy: Float,
    val x1: Float,
    val y1: Float,
    val velocity: Float,
    val pressure: Float
)

private sealed interface UndoEntry {
    data object Empty : UndoEntry
    data class Patch(val x: Int, val y: Int, val w: Int, val h: Int, val bitmap: Bitmap) : UndoEntry
    data class Full(val bitmap: Bitmap) : UndoEntry
}

class PageBuffer(
    val pageIndex: Int,
    val w: Int,
    val h: Int,
    private val typeface: Typeface? = null
) {
    val isLeft: Boolean = pageIndex % 2 == 0

    private var compBitmap: Bitmap? = null
    private var compCanvas: Canvas? = null
    private var bgBitmap: Bitmap? = null
    private var bgCanvas: Canvas? = null
    private var drawBitmap: Bitmap? = null
    private var drawCanvas: Canvas? = null
    private var backupBitmap: Bitmap? = null
    private var backupCanvas: Canvas? = null
    private var backupSynced: Boolean = false

    private var bgKey: String = ""
    private val undoStack = ArrayDeque<UndoEntry>(24)
    var lastEditedAt: Long = 0L
        private set
    var hasContent: Boolean = false
        private set
    @Volatile var diskDirty: Boolean = false
        private set

    fun clearDiskDirty() {
        diskDirty = false
    }

    fun markDiskDirty() {
        diskDirty = true
    }

    fun copyDrawBitmapForSave(): Bitmap? {
        val bmp = drawBitmap ?: return null
        if (!hasContent) return null
        return bmp.copy(Bitmap.Config.ARGB_8888, false)
    }

    fun loadDrawBitmap(src: Bitmap) {
        ensureDrawLayer()
        val dc = drawCanvas ?: return
        dc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), clearPaint)
        dc.drawBitmap(src, 0f, 0f, copyPaint)
        backupSynced = false
        hasContent = true
        diskDirty = false
        composite()
    }

    private var dirtyBox: BookMath.DirtyRect? = null
    private var strokeDirtyBox: BookMath.DirtyRect? = null
    private var undoPending: Boolean = false
    private var textureDirty: Boolean = false
    private var glTextureNeedsFullUpload: Boolean = false
    var glTextureId: Int = 0
        private set

    private val copyPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
    private val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private val strokePath = Path()
    private val srcRect = Rect()
    private val dstRectF = RectF()
    private val dstRect = Rect()

    fun hasDrawnContent(): Boolean {
        val bmp = drawBitmap ?: return false
        if (!hasContent) return false
        val row = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if ((row[x] ushr 24) > 10) return true
            }
        }
        return false
    }

    fun ensureSurface(
        bookType: BookType,
        paperType: PaperType,
        paperTone: PaperTone,
        timeOfDay: TimeOfDay
    ) {
        if (compBitmap == null) {
            compBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            compCanvas = Canvas(compBitmap!!)
            bgBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bgCanvas = Canvas(bgBitmap!!)
            glTextureNeedsFullUpload = true
        }
        val topBound = BookMath.isTopBoundBook(bookType)
        val nightClean = timeOfDay == TimeOfDay.NIGHT
        val targetBgKey = "${paperType.id}|${paperTone.id}|${if (topBound) "tb" else "sb"}|${if (nightClean) "nc" else "dy"}"
        if (bgKey != targetBgKey) {
            ProceduralTextures.drawPaperBackground(
                bgCanvas!!, w, h, paperType, paperTone,
                pageIndex + 1, isLeft, topBound, nightClean, typeface
            )
            bgKey = targetBgKey
            composite()
        }
    }

    fun ensureGlTexture(
        bookType: BookType,
        paperType: PaperType,
        paperTone: PaperTone,
        timeOfDay: TimeOfDay
    ): Int {
        ensureSurface(bookType, paperType, paperTone, timeOfDay)
        if (glTextureId == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            glTextureId = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTextureId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            glTextureNeedsFullUpload = true
        }
        flushGlTexture()
        return glTextureId
    }

    fun flushGlTexture() {
        val comp = compBitmap ?: return
        val cc = compCanvas ?: return
        val bg = bgBitmap ?: return
        if (!textureDirty && !glTextureNeedsFullUpload) return

        val box = dirtyBox
        if (box != null) {
            val sw = box.maxX - box.minX
            val sh = box.maxY - box.minY
            if (sw > 0 && sh > 0) {
                srcRect.set(box.minX, box.minY, box.maxX, box.maxY)
                cc.drawBitmap(bg, srcRect, srcRect, copyPaint)
                drawBitmap?.let { cc.drawBitmap(it, srcRect, srcRect, null) }

                if (glTextureId != 0 && !glTextureNeedsFullUpload && sw < w * 0.72f && sh < h * 0.72f) {
                    val patch = Bitmap.createBitmap(comp, box.minX, box.minY, sw, sh)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTextureId)
                    GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, box.minX, box.minY, patch)
                    patch.recycle()
                    dirtyBox = null
                    textureDirty = false
                    return
                }
            }
            dirtyBox = null
        }

        if (glTextureId != 0) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTextureId)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, comp, 0)
            glTextureNeedsFullUpload = false
        }
        textureDirty = false
    }

    fun onGlContextLost() {
        glTextureId = 0
        glTextureNeedsFullUpload = true
        textureDirty = true
    }

    fun releaseGlSurface() {
        if (glTextureId != 0) {
            val ids = intArrayOf(glTextureId)
            GLES30.glDeleteTextures(1, ids, 0)
            glTextureId = 0
        }
        compBitmap?.recycle()
        compBitmap = null
        compCanvas = null
        bgBitmap?.recycle()
        bgBitmap = null
        bgCanvas = null
        bgKey = ""
        dirtyBox = null
        textureDirty = false
        glTextureNeedsFullUpload = false
    }

    fun renderBackground(
        bookType: BookType,
        paperType: PaperType,
        paperTone: PaperTone,
        timeOfDay: TimeOfDay
    ) {
        if (compBitmap == null || bgCanvas == null) return
        val topBound = BookMath.isTopBoundBook(bookType)
        val nightClean = timeOfDay == TimeOfDay.NIGHT
        ProceduralTextures.drawPaperBackground(
            bgCanvas!!, w, h, paperType, paperTone,
            pageIndex + 1, isLeft, topBound, nightClean, typeface
        )
        bgKey = "${paperType.id}|${paperTone.id}|${if (topBound) "tb" else "sb"}|${if (nightClean) "nc" else "dy"}"
        composite()
    }

    fun invalidateBackground() {
        bgKey = ""
    }

    private fun ensureDrawLayer() {
        if (drawBitmap == null) {
            drawBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            drawCanvas = Canvas(drawBitmap!!)
        }
    }

    private fun ensureBackupLayer() {
        ensureDrawLayer()
        if (backupBitmap == null) {
            backupBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            backupCanvas = Canvas(backupBitmap!!)
            backupSynced = false
        }
        if (!backupSynced) {
            backupCanvas!!.drawBitmap(drawBitmap!!, 0f, 0f, copyPaint)
            backupSynced = true
        }
    }

    fun prewarmUndo() {
        ensureDrawLayer()
        if (hasContent && !backupSynced) {
            ensureBackupLayer()
        }
    }

    fun composite() {
        val cc = compCanvas ?: return
        val bg = bgBitmap ?: return
        cc.drawBitmap(bg, 0f, 0f, copyPaint)
        drawBitmap?.let { cc.drawBitmap(it, 0f, 0f, null) }
        dirtyBox = null
        glTextureNeedsFullUpload = true
        textureDirty = true
    }

    private fun markDirtyRect(x0: Float, y0: Float, x1: Float, y1: Float, pad: Float) {
        val next = BookMath.mergeDirtyRect(dirtyBox, x0, y0, x1, y1, pad, w, h)
        if (next == dirtyBox) return
        dirtyBox = next
        if (undoPending) {
            strokeDirtyBox = BookMath.mergeDirtyRect(strokeDirtyBox, x0, y0, x1, y1, pad, w, h)
        }
        diskDirty = true
        textureDirty = true
    }

    fun pushUndo() {
        ensureDrawLayer()
        if (!hasContent) {
            pushUndoEntry(UndoEntry.Empty)
            undoPending = false
            strokeDirtyBox = null
            lastEditedAt = SystemClock.uptimeMillis()
            return
        }
        ensureBackupLayer()
        undoPending = true
        strokeDirtyBox = null
        lastEditedAt = SystemClock.uptimeMillis()
    }

    fun commitUndo() {
        if (!undoPending) return
        undoPending = false
        val box = strokeDirtyBox
        strokeDirtyBox = null
        val bkp = backupBitmap ?: return
        val drw = drawBitmap ?: return
        if (box == null) return
        val pw = box.maxX - box.minX
        val ph = box.maxY - box.minY
        if (pw <= 0 || ph <= 0) return

        val patch = Bitmap.createBitmap(bkp, box.minX, box.minY, pw, ph)
        pushUndoEntry(UndoEntry.Patch(box.minX, box.minY, pw, ph, patch))
        srcRect.set(box.minX, box.minY, box.maxX, box.maxY)
        backupCanvas!!.drawBitmap(drw, srcRect, srcRect, copyPaint)
        diskDirty = true
    }

    private fun pushFullUndoSnapshot() {
        ensureDrawLayer()
        val snap = drawBitmap!!.copy(Bitmap.Config.ARGB_8888, false)
        pushUndoEntry(UndoEntry.Full(snap))
        lastEditedAt = SystemClock.uptimeMillis()
    }

    private fun pushUndoEntry(entry: UndoEntry) {
        undoStack.addLast(entry)
        while (undoStack.size > 24) {
            when (val dropped = undoStack.removeFirst()) {
                is UndoEntry.Patch -> dropped.bitmap.recycle()
                is UndoEntry.Full -> dropped.bitmap.recycle()
                UndoEntry.Empty -> Unit
            }
        }
    }

    fun clearUndoHistory() {
        while (undoStack.isNotEmpty()) {
            when (val dropped = undoStack.removeFirst()) {
                is UndoEntry.Patch -> dropped.bitmap.recycle()
                is UndoEntry.Full -> dropped.bitmap.recycle()
                UndoEntry.Empty -> Unit
            }
        }
    }

    fun undo(): Boolean {
        val dc = drawCanvas ?: return false
        if (undoPending) {
            undoPending = false
            val box = strokeDirtyBox
            strokeDirtyBox = null
            if (box != null && backupBitmap != null) {
                srcRect.set(box.minX, box.minY, box.maxX, box.maxY)
                dc.drawBitmap(backupBitmap!!, srcRect, srcRect, copyPaint)
                markDirtyRect(box.minX.toFloat(), box.minY.toFloat(), box.maxX.toFloat(), box.maxY.toFloat(), 1f)
            }
            lastEditedAt = SystemClock.uptimeMillis()
            return true
        }
        if (undoStack.isEmpty()) return false
        when (val entry = undoStack.removeLast()) {
            UndoEntry.Empty -> {
                dc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), clearPaint)
                backupCanvas?.drawRect(0f, 0f, w.toFloat(), h.toFloat(), clearPaint)
                hasContent = false
                composite()
            }
            is UndoEntry.Full -> {
                dc.drawBitmap(entry.bitmap, 0f, 0f, copyPaint)
                backupCanvas?.let {
                    it.drawBitmap(entry.bitmap, 0f, 0f, copyPaint)
                    backupSynced = true
                }
                entry.bitmap.recycle()
                hasContent = true
                composite()
            }
            is UndoEntry.Patch -> {
                dstRect.set(entry.x, entry.y, entry.x + entry.w, entry.y + entry.h)
                dc.drawBitmap(entry.bitmap, null, dstRect, copyPaint)
                backupCanvas?.let {
                    it.drawBitmap(entry.bitmap, null, dstRect, copyPaint)
                    backupSynced = true
                }
                entry.bitmap.recycle()
                hasContent = true
                markDirtyRect(entry.x.toFloat(), entry.y.toFloat(), (entry.x + entry.w).toFloat(), (entry.y + entry.h).toFloat(), 1f)
            }
        }
        diskDirty = true
        lastEditedAt = SystemClock.uptimeMillis()
        return true
    }

    fun clear() {
        val dc = drawCanvas ?: return
        undoPending = false
        strokeDirtyBox = null
        pushFullUndoSnapshot()
        dc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), clearPaint)
        backupCanvas?.let {
            it.drawRect(0f, 0f, w.toFloat(), h.toFloat(), clearPaint)
            backupSynced = true
        }
        hasContent = false
        diskDirty = true
        composite()
    }

    fun drawGraphiteSegment(
        x0: Float, y0: Float, x1: Float, y1: Float,
        colorArgb: Int, baseSize: Float, grade: PencilGrade, velocity: Float, pressure: Float
    ) {
        ensureDrawLayer()
        val dc = drawCanvas!!
        val dyn = BookMath.computeStrokeDynamics(baseSize, grade, velocity, pressure)
        val drawR = max(1.5f, dyn.radius * 1.38f)
        val tooth = 0.84f + 0.16f * sin(x1 * 0.38f) * cos(y1 * 0.38f)

        strokePaint.color = colorArgb
        strokePaint.strokeWidth = max(1.15f, dyn.radius * 1.85f)
        strokePaint.alpha = (min(0.88f, dyn.opacity * 0.54f * tooth) * 255f).roundToInt().coerceIn(0, 255)
        dc.drawLine(x0, y0, x1, y1, strokePaint)

        val stamp = ProceduralTextures.getGraphiteStamp(colorArgb, grade)
        val dx = x1 - x0
        val dy = y1 - y0
        val dist = hypot(dx, dy)
        val stepSize = max(5.8f, dyn.radius * 2.5f)
        val steps = min(12, max(1, ceil(dist / stepSize).toInt()))
        stampPaint.alpha = (min(0.65f, dyn.opacity * 0.48f * tooth) * 255f).roundToInt().coerceIn(0, 255)
        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val px = x0 + dx * t
            val py = y0 + dy * t
            dstRectF.set(px - drawR, py - drawR, px + drawR, py + drawR)
            dc.drawBitmap(stamp, null, dstRectF, stampPaint)
        }
        hasContent = true
        markDirtyRect(x0, y0, x1, y1, drawR + 3f)
    }

    fun drawGraphiteBatch(
        segments: List<StrokeSegment>,
        colorArgb: Int,
        baseSize: Float,
        grade: PencilGrade
    ) {
        if (segments.isEmpty()) return
        ensureDrawLayer()
        val dc = drawCanvas!!
        val last = segments.last()
        val dyn = BookMath.computeStrokeDynamics(baseSize, grade, last.velocity, last.pressure)
        val drawR = max(1.5f, dyn.radius * 1.38f)
        val tooth = 0.85f + 0.15f * sin(last.x1 * 0.38f) * cos(last.y1 * 0.38f)

        strokePaint.color = colorArgb
        strokePaint.strokeWidth = max(1.15f, dyn.radius * 1.85f)
        strokePaint.alpha = (min(0.88f, dyn.opacity * 0.54f * tooth) * 255f).roundToInt().coerceIn(0, 255)
        strokePath.reset()
        strokePath.moveTo(segments[0].x0, segments[0].y0)
        for (i in segments.indices) {
            val seg = segments[i]
            strokePath.quadTo(seg.cx, seg.cy, seg.x1, seg.y1)
        }
        dc.drawPath(strokePath, strokePaint)

        val stamp = ProceduralTextures.getGraphiteStamp(colorArgb, grade)
        val stepSize = max(5.8f, dyn.radius * 2.5f)
        stampPaint.alpha = (min(0.65f, dyn.opacity * 0.46f * tooth) * 255f).roundToInt().coerceIn(0, 255)

        var minX = segments[0].x0
        var minY = segments[0].y0
        var maxX = minX
        var maxY = minY
        var stampsLeft = 14
        for (i in segments.indices) {
            val seg = segments[i]
            minX = min(minX, min(seg.cx, seg.x1))
            maxX = max(maxX, max(seg.cx, seg.x1))
            minY = min(minY, min(seg.cy, seg.y1))
            maxY = max(maxY, max(seg.cy, seg.y1))
            if (stampsLeft <= 0) continue
            val approxLen = hypot(seg.cx - seg.x0, seg.cy - seg.y0) + hypot(seg.x1 - seg.cx, seg.y1 - seg.cy)
            val steps = min(stampsLeft, max(1, ceil(approxLen / stepSize).toInt()))
            for (s in 1..steps) {
                val t = s.toFloat() / steps
                val omt = 1f - t
                val px = omt * omt * seg.x0 + 2f * omt * t * seg.cx + t * t * seg.x1
                val py = omt * omt * seg.y0 + 2f * omt * t * seg.cy + t * t * seg.y1
                dstRectF.set(px - drawR, py - drawR, px + drawR, py + drawR)
                dc.drawBitmap(stamp, null, dstRectF, stampPaint)
            }
            stampsLeft -= steps
        }
        hasContent = true
        markDirtyRect(minX, minY, maxX, maxY, drawR + 3f)
    }

    fun eraseSegment(x0: Float, y0: Float, x1: Float, y1: Float, baseSize: Float, velocity: Float) {
        if (drawBitmap == null) return
        val dc = drawCanvas ?: return
        val stamp = ProceduralTextures.getEraserStamp()
        val dx = x1 - x0
        val dy = y1 - y0
        val dist = hypot(dx, dy)
        val radius = max(6f, baseSize * 2.4f)
        val stepSize = max(2.8f, radius * 0.4f)
        val steps = min(18, max(1, ceil(dist / stepSize).toInt()))
        val speedFactor = min(1f, velocity / 2.0f)
        val passAlpha = 0.16f + speedFactor * 0.16f
        erasePaint.alpha = (passAlpha * 255f).roundToInt().coerceIn(0, 255)
        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val px = x0 + dx * t
            val py = y0 + dy * t
            dstRectF.set(px - radius, py - radius, px + radius, py + radius)
            dc.drawBitmap(stamp, null, dstRectF, erasePaint)
        }
        markDirtyRect(x0, y0, x1, y1, radius + 3f)
    }
}

class BookLibraryEntry(
    val bookType: BookType,
    val pages: Array<PageBuffer>,
    var spreadIndex: Int = 0,
    var singlePageIndex: Int = 0,
    var paperType: PaperType,
    var paperTone: PaperTone
)

class BookLibraryStore(
    private val typeface: Typeface? = null,
    private val storageDir: File? = null
) {
    private val entries = HashMap<BookType, BookLibraryEntry>()
    private val saveExecutor = Executors.newSingleThreadExecutor()

    fun onGlContextLost() {
        entries.values.forEach { entry ->
            entry.pages.forEach { it.onGlContextLost() }
        }
    }

    fun ensureEntry(bookType: BookType, timeOfDay: TimeOfDay): BookLibraryEntry {
        entries[bookType]?.let { return it }
        val spec = BookMath.BOOK_SPECS.getValue(bookType)
        val pages = Array(BookMath.TOTAL_PAGES) { idx ->
            PageBuffer(idx, spec.canvasW, spec.canvasH, typeface)
        }
        val entry = BookLibraryEntry(
            bookType = bookType,
            pages = pages,
            spreadIndex = 0,
            singlePageIndex = 0,
            paperType = spec.defaultPaper,
            paperTone = spec.defaultTone
        )
        val bookDir = storageDir?.let { File(it, bookType.id) }
        val seededMarker = bookDir?.let { File(it, ".seeded") }
        val alreadySeeded = seededMarker?.exists() == true

        if (bookDir != null && bookDir.exists()) {
            for (i in pages.indices) {
                val file = File(bookDir, "page_$i.png")
                if (file.exists()) {
                    val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                    if (bmp != null) {
                        val fit = if (bmp.width == spec.canvasW && bmp.height == spec.canvasH) {
                            bmp
                        } else {
                            Bitmap.createScaledBitmap(bmp, spec.canvasW, spec.canvasH, true).also {
                                bmp.recycle()
                            }
                        }
                        pages[i].loadDrawBitmap(fit)
                        fit.recycle()
                    }
                }
            }
        }

        if (bookType == BookType.LEATHER && !alreadySeeded) {
            seedStarterPagesForLeather(entry, timeOfDay)
            if (bookDir != null) {
                runCatching {
                    bookDir.mkdirs()
                    seededMarker?.createNewFile()
                }
                pages[0].markDiskDirty()
                pages[1].markDiskDirty()
            }
        }
        entries[bookType] = entry
        if (bookType == BookType.LEATHER && !alreadySeeded && bookDir != null) {
            persistDirtyPages(sync = false)
        }
        return entry
    }

    fun persistDirtyPages(sync: Boolean = false) {
        val dirRoot = storageDir ?: return
        val tasks = ArrayList<Triple<File, File, Bitmap?>>()
        for ((bt, entry) in entries) {
            val bookDir = File(dirRoot, bt.id)
            for (page in entry.pages) {
                if (!page.diskDirty) continue
                val target = File(bookDir, "page_${page.pageIndex}.png")
                val snap = runCatching { page.copyDrawBitmapForSave() }.getOrNull()
                page.clearDiskDirty()
                tasks.add(Triple(bookDir, target, snap))
            }
        }
        if (tasks.isEmpty()) return

        val writeBlock = {
            for ((bookDir, target, bmp) in tasks) {
                runCatching {
                    if (bmp == null) {
                        if (target.exists()) target.delete()
                    } else {
                        bookDir.mkdirs()
                        val tmp = File(bookDir, "${target.name}.tmp")
                        FileOutputStream(tmp).use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                            out.flush()
                        }
                        if (!tmp.renameTo(target)) {
                            tmp.copyTo(target, overwrite = true)
                            tmp.delete()
                        }
                    }
                }
                bmp?.recycle()
            }
        }

        if (sync) {
            writeBlock()
        } else {
            saveExecutor.execute(writeBlock)
        }
    }

    private fun seedStarterPagesForLeather(entry: BookLibraryEntry, timeOfDay: TimeOfDay) {
        val p1 = entry.pages[0]
        val p2 = entry.pages[1]
        p1.ensureSurface(entry.bookType, entry.paperType, entry.paperTone, timeOfDay)
        p2.ensureSurface(entry.bookType, entry.paperType, entry.paperTone, timeOfDay)

        fun drawCurve(pb: PageBuffer, pts: List<Pair<Float, Float>>, size: Float = 3.2f, grade: PencilGrade = PencilGrade.G_2B, colorArgb: Int = 0xFF262422.toInt()) {
            for (i in 1 until pts.size) {
                pb.drawGraphiteSegment(pts[i - 1].first, pts[i - 1].second, pts[i].first, pts[i].second, colorArgb, size, grade, 0.35f, 0.65f)
            }
        }

        val w1 = p1.w.toFloat()
        val h1 = p1.h.toFloat()
        drawCurve(p1, listOf(w1 * 0.2f to h1 * 0.18f, w1 * 0.8f to h1 * 0.18f, w1 * 0.8f to h1 * 0.44f, w1 * 0.2f to h1 * 0.44f, w1 * 0.2f to h1 * 0.18f), 2.8f, PencilGrade.HB)
        drawCurve(p1, listOf(w1 * 0.22f to h1 * 0.42f, w1 * 0.38f to h1 * 0.26f, w1 * 0.52f to h1 * 0.36f, w1 * 0.66f to h1 * 0.22f, w1 * 0.78f to h1 * 0.42f), 3.6f, PencilGrade.G_2B)
        val sunPts = ArrayList<Pair<Float, Float>>()
        var a = 0f
        while (a <= (PI * 2.0).toFloat() + 0.2f) {
            sunPts.add((w1 * 0.68f + cos(a) * 28f) to (h1 * 0.25f + sin(a) * 28f))
            a += 0.28f
        }
        drawCurve(p1, sunPts, 2.5f, PencilGrade.HB)

        for (line in 0 until 3) {
            val baseY = h1 * (0.52f + line * 0.036f)
            val pts = ArrayList<Pair<Float, Float>>()
            var x = w1 * 0.18f
            while (x <= w1 * 0.78f) {
                val wave = sin(x * 0.09f + line * 1.4f) * 6f + cos(x * 0.21f) * 3.5f
                pts.add(x to (baseY + wave))
                x += 12f
            }
            drawCurve(p1, pts, 2.6f, PencilGrade.HB)
        }

        val w2 = p2.w.toFloat()
        val h2 = p2.h.toFloat()
        val green = 0xFF15803D.toInt()
        drawCurve(p2, listOf(w2 * 0.48f to h2 * 0.64f, w2 * 0.49f to h2 * 0.44f, w2 * 0.51f to h2 * 0.26f), 3.4f, PencilGrade.G_2B, green)
        drawCurve(p2, listOf(w2 * 0.49f to h2 * 0.46f, w2 * 0.34f to h2 * 0.40f, w2 * 0.29f to h2 * 0.31f, w2 * 0.42f to h2 * 0.34f, w2 * 0.49f to h2 * 0.46f), 2.9f, PencilGrade.G_2B, green)
        drawCurve(p2, listOf(w2 * 0.50f to h2 * 0.38f, w2 * 0.65f to h2 * 0.33f, w2 * 0.70f to h2 * 0.23f, w2 * 0.56f to h2 * 0.27f, w2 * 0.50f to h2 * 0.38f), 2.9f, PencilGrade.G_2B, green)
        p1.clearUndoHistory()
        p2.clearUndoHistory()
    }
}
