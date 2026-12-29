package com.kertasgrafit.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kertasgrafit.audio.NativeSoundEngine
import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.gl.GlBookSceneView
import com.kertasgrafit.model.AppUiState
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.PageMode
import com.kertasgrafit.model.PaperTone
import com.kertasgrafit.model.PaperType
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.PencilSwatch
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("kertas_grafit_prefs", Context.MODE_PRIVATE)
    val soundEngine = NativeSoundEngine(application)

    private val _uiState = MutableStateFlow(
        AppUiState(
            muted = prefs.getBoolean(KEY_MUTED, false),
            ambientEnabled = prefs.getBoolean(KEY_AMBIENT_ENABLED, false),
            zenMode = prefs.getBoolean(KEY_ZEN_MODE, false)
        )
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val _sceneReady = MutableStateFlow(false)
    val sceneReady: StateFlow<Boolean> = _sceneReady.asStateFlow()

    private var sceneView: GlBookSceneView? = null
    private var toastJob: Job? = null
    private var toastSeq = 0L

    init {
        if (_uiState.value.muted) soundEngine.toggleMute()
        if (_uiState.value.ambientEnabled) soundEngine.setAmbientEnabled(true)
    }

    private fun persistHudPrefs(sync: Boolean = false) {
        val st = _uiState.value
        val editor = prefs.edit()
            .putBoolean(KEY_MUTED, st.muted)
            .putBoolean(KEY_AMBIENT_ENABLED, st.ambientEnabled)
            .putBoolean(KEY_ZEN_MODE, st.zenMode)
        if (sync) editor.commit() else editor.apply()
    }

    fun attachSceneView(view: GlBookSceneView) {
        sceneView = view
    }

    fun detachSceneView(view: GlBookSceneView) {
        if (sceneView === view) sceneView = null
    }

    fun updateStateFromRenderer(transform: (AppUiState) -> AppUiState) {
        _uiState.update(transform)
    }

    fun markSceneReady() {
        _sceneReady.value = true
        soundEngine.ensureInit()
    }

    fun onResume() {
        soundEngine.onResume()
        sceneView?.onResume()
    }

    fun onPause() {
        soundEngine.onPause()
        sceneView?.onPause()
        sceneView?.saveViewState(sync = false)
        persistHudPrefs(sync = false)
    }

    fun onStop() {
        // Already flushed asynchronously in onPause(); avoid duplicate work during Recents transition.
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        val id = ++toastSeq
        _uiState.update { it.copy(toastMessage = message, toastId = id) }
        toastJob = viewModelScope.launch {
            delay(2100L)
            _uiState.update { st ->
                if (st.toastId == id) st.copy(toastMessage = null) else st
            }
        }
    }

    fun openBookPicker() {
        sceneView?.setOverlayPaused(true)
        _uiState.update { it.copy(showBookPicker = true, showToolPopover = false, showCamPopover = false) }
    }

    fun closeBookPicker() {
        sceneView?.setOverlayPaused(false)
        _uiState.update { it.copy(showBookPicker = false) }
    }

    fun selectBook(bookId: String) {
        val type = BookType.fromId(bookId)
        val spec = BookMath.BOOK_SPECS.getValue(type)
        sceneView?.selectBook(type)
        _uiState.update { it.copy(bookType = type) }
        showToast("Buku: ${spec.label}")
    }

    fun selectPaper(paperId: String) {
        val paper = PaperType.fromId(paperId)
        val tone = _uiState.value.paperTone
        sceneView?.selectPaper(paper, tone)
        _uiState.update { it.copy(paperType = paper) }
        showToast("Pola kertas: ${paper.label}")
    }

    fun selectTone(toneId: String) {
        val tone = PaperTone.fromId(toneId)
        val paper = _uiState.value.paperType
        sceneView?.selectPaper(paper, tone)
        _uiState.update { it.copy(paperTone = tone) }
        showToast("Warna kertas: ${tone.label}")
    }

    fun setTool(tool: ToolType) {
        sceneView?.setTool(tool, notifyUi = false)
        _uiState.update {
            it.copy(
                tool = tool,
                showCamPopover = false,
                showToolPopover = if (tool == ToolType.CAMERA) false else it.showToolPopover
            )
        }
    }

    fun toggleToolPopover() {
        _uiState.update { it.copy(showToolPopover = !it.showToolPopover, showCamPopover = false) }
    }

    fun toggleCamPopover() {
        _uiState.update { it.copy(showCamPopover = !it.showCamPopover, showToolPopover = false) }
    }

    fun dismissPopovers() {
        _uiState.update { it.copy(showToolPopover = false, showCamPopover = false) }
    }

    fun toggleHandPencil() {
        val next = !_uiState.value.showHandPencil
        sceneView?.setShowHandPencil(next, notifyUi = false)
        _uiState.update { it.copy(showHandPencil = next) }
        showToast(if (next) "Pensil 3D ditampilkan" else "Pensil 3D disembunyikan")
    }

    fun setPencilGrade(grade: PencilGrade) {
        sceneView?.setPencilGrade(grade, notifyUi = false)
        _uiState.update { it.copy(pencilGrade = grade) }
    }

    fun setPencilSwatch(swatch: PencilSwatch) {
        sceneView?.setPencilColor(swatch.argb, notifyUi = false)
        _uiState.update { it.copy(pencilColorHex = swatch.hex, pencilColorArgb = swatch.argb) }
    }

    fun setBrushSizeLive(size: Float) {
        sceneView?.setBrushSize(size, notifyUi = false)
    }

    fun commitBrushSize(size: Float) {
        sceneView?.setBrushSize(size, notifyUi = false)
        _uiState.update { it.copy(brushSize = size) }
    }

    fun setBrushSize(size: Float) {
        commitBrushSize(size)
    }

    fun togglePageMode() {
        val next = if (_uiState.value.pageMode == PageMode.DOUBLE) PageMode.SINGLE else PageMode.DOUBLE
        sceneView?.selectPageMode(next)
        _uiState.update { it.copy(pageMode = next, showToolPopover = false, showCamPopover = false) }
        showToast(if (next == PageMode.SINGLE) "Tampilan 1 halaman" else "Tampilan 2 halaman")
    }

    fun flipPage(dir: Int) {
        dismissPopovers()
        sceneView?.flipPage(dir)
    }

    fun toggleBookOpen() {
        dismissPopovers()
        sceneView?.toggleBookOpen()
    }

    fun undo() {
        dismissPopovers()
        sceneView?.undo()
    }

    fun clearActivePage() {
        dismissPopovers()
        sceneView?.clearActivePage()
    }

    fun toggleMute() {
        val muted = soundEngine.toggleMute()
        _uiState.update { it.copy(muted = muted) }
        persistHudPrefs()
        showToast(if (muted) "Suara efek dimatikan" else "Suara efek aktif")
    }

    fun toggleZenMode() {
        val next = !_uiState.value.zenMode
        _uiState.update { it.copy(zenMode = next, showToolPopover = false, showCamPopover = false) }
        persistHudPrefs()
        if (next) showToast("Mode Fokus aktif")
    }

    fun setTimeOfDay(mode: TimeOfDay) {
        val cur = _uiState.value
        sceneView?.setTimeOfDay(mode)
        if (mode == TimeOfDay.NIGHT && !cur.deskLampOn) {
            sceneView?.toggleDeskLamp()
        }
        _uiState.update { it.copy(timeOfDay = mode, showCamPopover = false) }
        showToast(if (mode == TimeOfDay.NIGHT) "Suasana Malam Hari" else "Suasana Siang Hari")
    }

    fun resetCamera() {
        sceneView?.resetCamera()
        _uiState.update { it.copy(showCamPopover = false) }
        showToast("Kamera direset")
    }

    fun resetCameraTopDown() {
        sceneView?.resetCameraTopDown()
        _uiState.update { it.copy(showCamPopover = false) }
        showToast("Kamera tegak lurus")
    }

    fun toggleWindowOpen() {
        sceneView?.toggleWindowOpen()
        _uiState.update { it.copy(showCamPopover = false) }
    }

    fun toggleAmbient() {
        val cur = _uiState.value
        val next = !cur.ambientEnabled
        soundEngine.setAmbientEnabled(next)
        soundEngine.updateAmbientContext(cur.windowOpen, cur.timeOfDay)
        _uiState.update { it.copy(ambientEnabled = next, showCamPopover = false) }
        persistHudPrefs()
        showToast(if (next) "Suara alam aktif" else "Suara alam dimatikan")
    }

    fun toggleDeskLamp() {
        sceneView?.toggleDeskLamp()
        _uiState.update { it.copy(showCamPopover = false) }
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }

    companion object {
        private const val KEY_MUTED = "hud_muted"
        private const val KEY_AMBIENT_ENABLED = "hud_ambient_enabled"
        private const val KEY_ZEN_MODE = "hud_zen_mode"
    }
}
