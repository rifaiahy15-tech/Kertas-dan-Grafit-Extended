package com.kertasgrafit.gl

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.EGL14
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.MotionEvent
import com.kertasgrafit.audio.NativeSoundEngine
import com.kertasgrafit.model.AppUiState
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.PageMode
import com.kertasgrafit.model.PaperTone
import com.kertasgrafit.model.PaperType
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay

class GlBookSceneView(
    context: Context,
    soundEngine: NativeSoundEngine,
    onUiStateChanged: ((AppUiState) -> AppUiState) -> Unit,
    onToast: (String) -> Unit,
    onSceneReady: () -> Unit
) : GLSurfaceView(context) {

    @Volatile private var isLowEndGpu = false
    @Volatile private var fixedSurfaceW = 0
    @Volatile private var fixedSurfaceH = 0
    @Volatile private var touchScaleX = 1f
    @Volatile private var touchScaleY = 1f

    @Volatile private var overlayPaused = false

    val renderer: BookSceneRenderer = BookSceneRenderer(
        context = context.applicationContext,
        soundEngine = soundEngine,
        onUiStateChanged = onUiStateChanged,
        onToast = onToast,
        onSceneReady = onSceneReady,
        onGpuTierDetected = { lowEnd ->
            isLowEndGpu = lowEnd
            post { applyAdaptiveSurfaceSize(width, height) }
        },
        onRequestRender = {
            if (!overlayPaused) {
                requestRender()
            }
        }
    )

    init {
        holder.setFormat(PixelFormat.OPAQUE)
        setEGLContextClientVersion(3)
        setEGLConfigChooser(FallbackEglConfigChooser())
        setEGLContextFactory(SafeEglContextFactory())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            renderer.setDisplaySize(w, h)
            applyAdaptiveSurfaceSize(w, h)
        }
    }

    private fun applyAdaptiveSurfaceSize(viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) return
        renderer.setDisplaySize(viewW, viewH)
        if (!isLowEndGpu) {
            touchScaleX = 1f
            touchScaleY = 1f
            if (fixedSurfaceW != 0 || fixedSurfaceH != 0) {
                fixedSurfaceW = 0
                fixedSurfaceH = 0
                holder.setSizeFromLayout()
            }
            return
        }
        val shortSide = minOf(viewW, viewH)
        val targetShort = 720f
        if (shortSide <= targetShort.toInt()) {
            touchScaleX = 1f
            touchScaleY = 1f
            return
        }
        val scale = (targetShort / shortSide.toFloat()).coerceIn(0.55f, 1.0f)
        val targetW = ((viewW * scale).toInt() and 1.inv()).coerceAtLeast(360)
        val targetH = ((viewH * scale).toInt() and 1.inv()).coerceAtLeast(360)
        touchScaleX = targetW.toFloat() / viewW.toFloat()
        touchScaleY = targetH.toFloat() / viewH.toFloat()
        if (targetW != fixedSurfaceW || targetH != fixedSurfaceH) {
            fixedSurfaceW = targetW
            fixedSurfaceH = targetH
            holder.setFixedSize(targetW, targetH)
        }
    }

    private fun extractPointers(event: MotionEvent, excludeActionIndex: Int = -1): List<PointerInfo> {
        val count = event.pointerCount
        val sx = touchScaleX
        val sy = touchScaleY
        val list = ArrayList<PointerInfo>(count)
        for (i in 0 until count) {
            if (i == excludeActionIndex) continue
            list.add(PointerInfo(event.getPointerId(i), event.getX(i) * sx, event.getY(i) * sy, event.getPressure(i)))
        }
        return list
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val count = event.pointerCount
        if (count <= 0) return true
        val sx = touchScaleX
        val sy = touchScaleY
        val action = event.actionMasked
        val idx = event.actionIndex
        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (idx !in 0 until count) return true
                val ptrs = extractPointers(event)
                renderer.enqueueTouch(
                    TouchPacket.Down(
                        pointerId = event.getPointerId(idx),
                        x = event.getX(idx) * sx,
                        y = event.getY(idx) * sy,
                        pressure = event.getPressure(idx),
                        timeMs = event.eventTime,
                        allPointers = ptrs
                    )
                )
            }
            MotionEvent.ACTION_MOVE -> {
                val ptrs = extractPointers(event)
                val primaryId = event.getPointerId(0)
                val samples = ArrayList<TouchSample>(event.historySize + 1)
                for (h in 0 until event.historySize) {
                    samples.add(
                        TouchSample(
                            x = event.getHistoricalX(0, h) * sx,
                            y = event.getHistoricalY(0, h) * sy,
                            pressure = event.getHistoricalPressure(0, h),
                            timeMs = event.getHistoricalEventTime(h)
                        )
                    )
                }
                samples.add(
                    TouchSample(
                        x = event.getX(0) * sx,
                        y = event.getY(0) * sy,
                        pressure = event.getPressure(0),
                        timeMs = event.eventTime
                    )
                )
                renderer.enqueueTouch(TouchPacket.Move(primaryId, samples, ptrs))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (idx !in 0 until count) return true
                val remaining = extractPointers(event, excludeActionIndex = idx)
                renderer.enqueueTouch(
                    TouchPacket.Up(
                        pointerId = event.getPointerId(idx),
                        x = event.getX(idx) * sx,
                        y = event.getY(idx) * sy,
                        timeMs = event.eventTime,
                        allPointers = remaining
                    )
                )
            }
            MotionEvent.ACTION_CANCEL -> renderer.enqueueTouch(TouchPacket.Cancel)
        }
        if (!overlayPaused) requestRender()
        return true
    }

    override fun onResume() {
        super.onResume()
        if (!overlayPaused) {
            renderer.markRenderDirty(2)
            requestRender()
        }
    }

    fun setOverlayPaused(paused: Boolean) {
        overlayPaused = paused
        renderMode = RENDERMODE_WHEN_DIRTY
        if (!paused) {
            renderer.markRenderDirty(2)
            requestRender()
        }
    }

    private inline fun dispatchSceneEvent(crossinline block: () -> Unit) {
        queueEvent { block() }
        if (!overlayPaused) requestRender()
    }

    fun selectBook(type: BookType) = dispatchSceneEvent { renderer.setBookType(type) }
    fun selectPaper(paper: PaperType, tone: PaperTone) = dispatchSceneEvent { renderer.setPaper(paper, tone) }
    fun selectPageMode(mode: PageMode) = dispatchSceneEvent { renderer.setPageMode(mode) }
    fun flipPage(dir: Int) = dispatchSceneEvent { renderer.flipPage(dir) }
    fun toggleBookOpen() = dispatchSceneEvent { renderer.toggleBookOpen() }
    fun setTool(tool: ToolType, notifyUi: Boolean = true) = dispatchSceneEvent { renderer.setTool(tool, notifyUi) }
    fun setShowHandPencil(show: Boolean, notifyUi: Boolean = true) = dispatchSceneEvent { renderer.setShowHandPencil(show, notifyUi) }
    fun setPencilGrade(grade: PencilGrade, notifyUi: Boolean = true) = dispatchSceneEvent { renderer.setPencilGrade(grade, notifyUi) }
    fun setPencilColor(argb: Int, notifyUi: Boolean = true) = dispatchSceneEvent { renderer.setPencilColor(argb, notifyUi) }
    fun setBrushSize(size: Float, notifyUi: Boolean = true) = dispatchSceneEvent { renderer.setBrushSize(size, notifyUi) }
    fun undo() = dispatchSceneEvent { renderer.undo() }
    fun clearActivePage() = dispatchSceneEvent { renderer.clearActivePage() }
    fun resetCamera() = dispatchSceneEvent { renderer.resetCamera() }
    fun resetCameraTopDown() = dispatchSceneEvent { renderer.resetCameraTopDown() }
    fun setTimeOfDay(mode: TimeOfDay) = dispatchSceneEvent { renderer.setTimeOfDay(mode) }
    fun toggleWindowOpen() = dispatchSceneEvent { renderer.toggleWindowOpen() }
    fun toggleDeskLamp() = dispatchSceneEvent { renderer.toggleDeskLamp() }

    fun saveViewState(sync: Boolean = false) {
        renderer.persistViewStateNow(sync = sync)
        renderer.persistDirtyPages(sync = sync)
    }

    fun releaseResources() {
        renderer.persistViewStateNow(sync = false)
        renderer.persistDirtyPages(sync = false)
        queueEvent { renderer.onPauseCleanup() }
    }

    private class SafeEglContextFactory : EGLContextFactory {
        override fun createContext(egl: EGL10, display: EGLDisplay, eglConfig: EGLConfig): EGLContext {
            val attribEs3 = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL10.EGL_NONE)
            val ctx3 = egl.eglCreateContext(display, eglConfig, EGL10.EGL_NO_CONTEXT, attribEs3)
            if (ctx3 != null && ctx3 != EGL10.EGL_NO_CONTEXT) {
                return ctx3
            }
            Log.w(TAG, "EGL ES3 context failed (err=${egl.eglGetError()}), falling back to ES2")
            val attribEs2 = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL10.EGL_NONE)
            return egl.eglCreateContext(display, eglConfig, EGL10.EGL_NO_CONTEXT, attribEs2)
        }

        override fun destroyContext(egl: EGL10, display: EGLDisplay, context: EGLContext) {
            egl.eglDestroyContext(display, context)
        }
    }

    private class FallbackEglConfigChooser : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            val numConfigs = IntArray(1)
            val spec = intArrayOf(
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                EGL10.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL10.EGL_NONE
            )
            if (!egl.eglChooseConfig(display, spec, null, 0, numConfigs) || numConfigs[0] <= 0) {
                val anySpec = intArrayOf(EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT, EGL10.EGL_NONE)
                egl.eglChooseConfig(display, anySpec, null, 0, numConfigs)
                val count = numConfigs[0]
                require(count > 0) { "No EGL configs available" }
                val all = arrayOfNulls<EGLConfig>(count)
                egl.eglChooseConfig(display, anySpec, all, count, numConfigs)
                return all.firstNotNullOf { it }
            }
            val count = numConfigs[0]
            val configs = arrayOfNulls<EGLConfig>(count)
            egl.eglChooseConfig(display, spec, configs, count, numConfigs)

            fun attr(cfg: EGLConfig, a: Int): Int {
                val v = IntArray(1)
                return if (egl.eglGetConfigAttrib(display, cfg, a, v)) v[0] else 0
            }

            fun pick(minR: Int, minG: Int, minB: Int, minA: Int, minDepth: Int): EGLConfig? {
                return configs.filterNotNull().firstOrNull { c ->
                    attr(c, EGL10.EGL_RED_SIZE) >= minR &&
                        attr(c, EGL10.EGL_GREEN_SIZE) >= minG &&
                        attr(c, EGL10.EGL_BLUE_SIZE) >= minB &&
                        attr(c, EGL10.EGL_ALPHA_SIZE) >= minA &&
                        attr(c, EGL10.EGL_DEPTH_SIZE) >= minDepth
                }
            }

            return pick(8, 8, 8, 0, 24)
                ?: pick(8, 8, 8, 8, 24)
                ?: pick(8, 8, 8, 0, 16)
                ?: pick(8, 8, 8, 8, 16)
                ?: pick(5, 6, 5, 0, 16)
                ?: pick(0, 0, 0, 0, 16)
                ?: configs.firstNotNullOf { it }
        }
    }

    companion object {
        private const val TAG = "GlBookSceneView"
    }
}
