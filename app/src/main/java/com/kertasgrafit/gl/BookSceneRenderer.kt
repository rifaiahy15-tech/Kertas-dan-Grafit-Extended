package com.kertasgrafit.gl

import android.content.Context
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.res.ResourcesCompat
import com.kertasgrafit.R
import com.kertasgrafit.audio.NativeSoundEngine
import com.kertasgrafit.engine.BookLibraryEntry
import com.kertasgrafit.engine.BookLibraryStore
import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.engine.BookMath.CameraBounds
import com.kertasgrafit.engine.BookMath.m
import com.kertasgrafit.engine.PageBuffer
import com.kertasgrafit.engine.Vec3
import com.kertasgrafit.model.AppUiState
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.CornerNavPositions
import com.kertasgrafit.model.PageMode
import com.kertasgrafit.model.PaperTone
import com.kertasgrafit.model.PaperType
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

class BookSceneRenderer(
    private val context: Context,
    private val soundEngine: NativeSoundEngine,
    private val onUiStateChanged: ((AppUiState) -> AppUiState) -> Unit,
    private val onToast: (String) -> Unit,
    private val onSceneReady: () -> Unit,
    private val onGpuTierDetected: (Boolean) -> Unit = {},
    private val onRequestRender: () -> Unit = {}
) : GLSurfaceView.Renderer, SceneTouchController.TouchHost {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val debouncedSaveRunnable = Runnable {
        if (cameraStateDirty) {
            updateSavedSnapshots()
            persistViewStateNow(sync = false)
        }
    }
    private val touchQueue = ConcurrentLinkedQueue<TouchPacket>()
    private val typeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull()
    }
    private val libraryStore by lazy {
        BookLibraryStore(typeface, File(context.filesDir, "book_pages"))
    }
    private val roomBuilder = RoomEnvironmentBuilder()
    private val lampBuilder = DeskLampAndPropsBuilder()
    private val handRig = HandToolRig()
    private val touchController = SceneTouchController(this)

    private var shadowShader: ShadowShader? = null
    private var beamShader: BeamShader? = null
    private var sceneShader: SceneShader? = null
    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowsAvailable = false
    private var shadersAttempted = false
    private var firstFramePresented = false
    private var sceneInitialized = false
    private var shadowSize = 1024
    private var isLowEndGpu = false

    override val roomRoot: GlNode get() = roomBuilder.root
    override val bookRoot = GlNode("book_root").apply { setPos(0f, 0.0185f, 0.05f) }
    private val shelfParts = HashMap<BookType, BookParts>()
    override var bookParts: BookParts? = null
        private set
    private var currentEntry: BookLibraryEntry? = null

    override var viewW = 1f
        private set
    override var viewH = 1f
        private set
    @Volatile private var displayViewW = 0f
    @Volatile private var displayViewH = 0f
    private val projMat = Mat4.identity()
    private val viewMat = Mat4.identity()
    private val viewProjMat = Mat4.identity()
    override val invViewProj = Mat4.identity()
    private val lightProjMat = Mat4.identity()
    private val lightViewMat = Mat4.identity()
    private val lightViewProjMat = Mat4.identity()

    private val keyLightDir = (Vec3(-5.2f, 10.5f, 3.8f) - Vec3(0f, 0.2f, 0f)).normalized()
    private val keyLightTarget = Vec3(0f, -1.5f, 3.0f)
    private val keyLightPos = keyLightTarget + keyLightDir * 34f
    private val rimLightDir = Vec3(4.5f, 4.0f, -3.5f).normalized()

    override var camPos = CameraBounds.DEFAULT_CAM_POS
    override var camTarget = CameraBounds.DEFAULT_CAM_TARGET
    private val camUp = Vec3(0f, 1f, 0f)
    override var baseTarget = CameraBounds.DEFAULT_CAM_TARGET
    override var baseDist = CameraBounds.DEFAULT_CAM_DIST
    override var cameraZoomedIn = false
        private set
    private var cameraTopDown = false
    private var baseFovDeg = CameraBounds.BASE_FOV
    private var camFovDeg = CameraBounds.BASE_FOV
    private var camAnimActive = false
    private var camAnimPos = camPos
    private var camAnimTarget = camTarget

    // Simulation state
    private var bookType = BookType.LEATHER
    override var pageMode = PageMode.DOUBLE
        private set
    override var spreadIndex = 0
        private set
    override var singlePageIndex = 0
        private set
    override var isOpen = true
        private set
    override var openFactor = 1f
        private set
    private var targetOpenFactor = 1f
    override var isFlipping = false
        private set
    private var flipDir = 1
    private var flipProgress = 0f
    private var flipFromSpread = 0
    private var flipToSpread = 0
    private var flipFromSingle = 0
    private var flipToSingle = 0

    override var tool = ToolType.PENCIL
        private set
    private var showHandPencil = true
    override var pencilGrade = PencilGrade.HB
        private set
    override var pencilColorArgb = 0xFF262422.toInt()
        private set
    override var brushSize = 4.5f
        private set
    private var lastEditedPageIdx = 1

    private var timeOfDay = TimeOfDay.DAY
    private var deskLampOn = false
    private var targetWindowOpen = 0f
    private var currentWindowOpen = 0f
    private var pageModifiedThisFrame = false
    private var lastFrameMs = 0L

    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    @Volatile private var hasSavedCamera = false
    @Volatile private var savedCamPos = CameraBounds.DEFAULT_CAM_POS
    @Volatile private var savedCamTarget = CameraBounds.DEFAULT_CAM_TARGET
    @Volatile private var savedCameraZoomedIn = false
    @Volatile private var savedCameraTopDown = false
    @Volatile private var savedBookType = BookType.LEATHER
    @Volatile private var savedPageMode = PageMode.DOUBLE
    @Volatile private var savedSpreadIndex = 0
    @Volatile private var savedSinglePageIndex = 0
    @Volatile private var savedIsOpen = true
    @Volatile private var savedLastEditedPageIdx = 1
    @Volatile private var savedTool = ToolType.PENCIL
    @Volatile private var savedShowHandPencil = true
    @Volatile private var savedPencilGrade = PencilGrade.HB
    @Volatile private var savedPencilColorArgb = 0xFF262422.toInt()
    @Volatile private var savedBrushSize = 4.5f
    @Volatile private var savedTimeOfDay = TimeOfDay.DAY
    @Volatile private var savedDeskLampOn = false
    @Volatile private var savedWindowOpen = false
    @Volatile private var savedPaperTypeId: String? = null
    @Volatile private var savedPaperToneId: String? = null
    @Volatile private var cameraStateDirty = false
    private var lastSaveMs = 0L

    private var lastCornerPos = CornerNavPositions()
    private val cameraFrustum = Frustum()
    private val shadowFrustum = Frustum()
    private var shadowDirty = true
    private var lastHandVisible = false
    private val opaqueItems = ArrayList<DrawableItem>(256)
    private val transparentItems = ArrayList<DrawableItem>(64)
    private val beamItems = ArrayList<DrawableItem>(8)
    private val shadowItems = ArrayList<DrawableItem>(256)
    private var dirtyFramesRemaining = 4
    private val tmpBgRgb = FloatArray(3)
    private val tmpFogRgb = FloatArray(3)
    private val tmpHemiSky = FloatArray(3)
    private val tmpHemiGnd = FloatArray(3)
    private val tmpKeyRgb = FloatArray(3)
    private val tmpRimRgb = FloatArray(3)
    private val tmpPoolRgb = FloatArray(3)
    private val tmpSpotRgb = FloatArray(3)
    private val tmpBaseRgb = FloatArray(3)
    private val tmpEmRgb = FloatArray(3)
    private val tmpBeamRgb = FloatArray(3)

    init {
        loadPersistedViewState()
    }

    private fun loadPersistedViewState() {
        val bookId = prefs.getString(KEY_BOOK_TYPE, null)
        if (bookId != null) {
            bookType = BookType.fromId(bookId)
        }
        val modeId = prefs.getString(KEY_PAGE_MODE, null)
        if (modeId != null) {
            pageMode = PageMode.entries.firstOrNull { it.id == modeId } ?: PageMode.DOUBLE
        }
        spreadIndex = prefs.getInt(KEY_SPREAD_INDEX, 0).coerceIn(0, BookMath.TOTAL_SPREADS - 1)
        singlePageIndex = prefs.getInt(KEY_SINGLE_PAGE_INDEX, 0).coerceIn(0, BookMath.TOTAL_PAGES - 1)
        isOpen = prefs.getBoolean(KEY_IS_OPEN, true)
        openFactor = if (isOpen) 1f else 0f
        targetOpenFactor = openFactor
        lastEditedPageIdx = prefs.getInt(KEY_LAST_EDITED_PAGE, 1).coerceIn(0, BookMath.TOTAL_PAGES - 1)

        prefs.getString(KEY_TOOL, null)?.let { id ->
            tool = ToolType.entries.firstOrNull { it.id == id } ?: ToolType.PENCIL
        }
        showHandPencil = prefs.getBoolean(KEY_SHOW_HAND_PENCIL, true)
        prefs.getString(KEY_PENCIL_GRADE, null)?.let { id ->
            pencilGrade = PencilGrade.fromId(id)
        }
        if (prefs.contains(KEY_PENCIL_COLOR_ARGB)) {
            pencilColorArgb = prefs.getInt(KEY_PENCIL_COLOR_ARGB, 0xFF262422.toInt())
        }
        brushSize = prefs.getFloat(KEY_BRUSH_SIZE, 4.5f).coerceIn(1f, 36f)

        prefs.getString(KEY_TIME_OF_DAY, null)?.let { id ->
            timeOfDay = TimeOfDay.entries.firstOrNull { it.id == id } ?: TimeOfDay.DAY
        }
        deskLampOn = prefs.getBoolean(KEY_DESK_LAMP_ON, false)
        val winOpen = prefs.getBoolean(KEY_WINDOW_OPEN, false)
        targetWindowOpen = if (winOpen) 1f else 0f
        currentWindowOpen = targetWindowOpen

        savedBookType = bookType
        savedPageMode = pageMode
        savedSpreadIndex = spreadIndex
        savedSinglePageIndex = singlePageIndex
        savedIsOpen = isOpen
        savedLastEditedPageIdx = lastEditedPageIdx
        savedTool = tool
        savedShowHandPencil = showHandPencil
        savedPencilGrade = pencilGrade
        savedPencilColorArgb = pencilColorArgb
        savedBrushSize = brushSize
        savedTimeOfDay = timeOfDay
        savedDeskLampOn = deskLampOn
        savedWindowOpen = winOpen
        savedPaperTypeId = prefs.getString("${KEY_PAPER_TYPE_PREFIX}${bookType.id}", null)
        savedPaperToneId = prefs.getString("${KEY_PAPER_TONE_PREFIX}${bookType.id}", null)

        if (prefs.getBoolean(KEY_HAS_SAVED_CAMERA, false)) {
            val px = prefs.getFloat(KEY_CAM_POS_X, CameraBounds.DEFAULT_CAM_POS.x)
            val py = prefs.getFloat(KEY_CAM_POS_Y, CameraBounds.DEFAULT_CAM_POS.y)
            val pz = prefs.getFloat(KEY_CAM_POS_Z, CameraBounds.DEFAULT_CAM_POS.z)
            val tx = prefs.getFloat(KEY_CAM_TARGET_X, CameraBounds.DEFAULT_CAM_TARGET.x)
            val ty = prefs.getFloat(KEY_CAM_TARGET_Y, CameraBounds.DEFAULT_CAM_TARGET.y)
            val tz = prefs.getFloat(KEY_CAM_TARGET_Z, CameraBounds.DEFAULT_CAM_TARGET.z)
            if (px.isFinite() && py.isFinite() && pz.isFinite() && tx.isFinite() && ty.isFinite() && tz.isFinite()) {
                val p = Vec3(px, py, pz)
                val t = Vec3(tx, ty, tz)
                if (p.distanceTo(t) > 0.05f) {
                    camPos = p
                    camTarget = t
                    savedCamPos = p
                    savedCamTarget = t
                    savedCameraZoomedIn = prefs.getBoolean(KEY_CAM_ZOOMED_IN, false)
                    cameraZoomedIn = savedCameraZoomedIn
                    val inferredTopDown = computePolarAngle(p, t) <= TOP_DOWN_POLAR_THRESHOLD
                    savedCameraTopDown = if (prefs.contains(KEY_CAM_TOP_DOWN)) {
                        prefs.getBoolean(KEY_CAM_TOP_DOWN, inferredTopDown)
                    } else {
                        inferredTopDown
                    }
                    cameraTopDown = savedCameraTopDown
                    hasSavedCamera = true
                }
            }
        }
    }

    private fun updateSavedSnapshots(posOverride: Vec3? = null, targetOverride: Vec3? = null) {
        savedBookType = bookType
        savedPageMode = pageMode
        savedSpreadIndex = spreadIndex
        savedSinglePageIndex = singlePageIndex
        savedIsOpen = isOpen
        savedLastEditedPageIdx = lastEditedPageIdx
        savedTool = tool
        savedShowHandPencil = showHandPencil
        savedPencilGrade = pencilGrade
        savedPencilColorArgb = pencilColorArgb
        savedBrushSize = brushSize
        savedTimeOfDay = timeOfDay
        savedDeskLampOn = deskLampOn
        savedWindowOpen = targetWindowOpen >= 0.5f
        currentEntry?.let { entry ->
            savedPaperTypeId = entry.paperType.id
            savedPaperToneId = entry.paperTone.id
        }
        val p = posOverride ?: if (camAnimActive) camAnimPos else camPos
        val t = targetOverride ?: if (camAnimActive) camAnimTarget else camTarget
        savedCamPos = p
        savedCamTarget = t
        savedCameraZoomedIn = cameraZoomedIn
        savedCameraTopDown = cameraTopDown
    }

    fun persistViewStateNow(posOverride: Vec3? = null, targetOverride: Vec3? = null, sync: Boolean = false) {
        if (posOverride != null || targetOverride != null) {
            updateSavedSnapshots(posOverride, targetOverride)
        }
        val bookKey = savedBookType.id
        val editor = prefs.edit()
            .putString(KEY_BOOK_TYPE, bookKey)
            .putString(KEY_PAGE_MODE, savedPageMode.id)
            .putInt(KEY_SPREAD_INDEX, savedSpreadIndex)
            .putInt(KEY_SINGLE_PAGE_INDEX, savedSinglePageIndex)
            .putBoolean(KEY_IS_OPEN, savedIsOpen)
            .putInt(KEY_LAST_EDITED_PAGE, savedLastEditedPageIdx)
            .putInt("${KEY_SPREAD_PREFIX}$bookKey", savedSpreadIndex)
            .putInt("${KEY_SINGLE_PREFIX}$bookKey", savedSinglePageIndex)
            .putString(KEY_TOOL, savedTool.id)
            .putBoolean(KEY_SHOW_HAND_PENCIL, savedShowHandPencil)
            .putString(KEY_PENCIL_GRADE, savedPencilGrade.id)
            .putInt(KEY_PENCIL_COLOR_ARGB, savedPencilColorArgb)
            .putFloat(KEY_BRUSH_SIZE, savedBrushSize)
            .putString(KEY_TIME_OF_DAY, savedTimeOfDay.id)
            .putBoolean(KEY_DESK_LAMP_ON, savedDeskLampOn)
            .putBoolean(KEY_WINDOW_OPEN, savedWindowOpen)
            .putBoolean(KEY_HAS_SAVED_CAMERA, hasSavedCamera)
        savedPaperTypeId?.let { editor.putString("${KEY_PAPER_TYPE_PREFIX}$bookKey", it) }
        savedPaperToneId?.let { editor.putString("${KEY_PAPER_TONE_PREFIX}$bookKey", it) }
        if (hasSavedCamera) {
            val p = savedCamPos
            val t = savedCamTarget
            editor
                .putFloat(KEY_CAM_POS_X, p.x)
                .putFloat(KEY_CAM_POS_Y, p.y)
                .putFloat(KEY_CAM_POS_Z, p.z)
                .putFloat(KEY_CAM_TARGET_X, t.x)
                .putFloat(KEY_CAM_TARGET_Y, t.y)
                .putFloat(KEY_CAM_TARGET_Z, t.z)
                .putBoolean(KEY_CAM_ZOOMED_IN, savedCameraZoomedIn)
                .putBoolean(KEY_CAM_TOP_DOWN, savedCameraTopDown)
        }
        if (sync) {
            editor.commit()
        } else {
            editor.apply()
        }
        cameraStateDirty = false
        lastSaveMs = SystemClock.uptimeMillis()
        mainHandler.removeCallbacks(debouncedSaveRunnable)
    }

    private fun markCameraStateDirty() {
        cameraStateDirty = true
        mainHandler.removeCallbacks(debouncedSaveRunnable)
        mainHandler.postDelayed(debouncedSaveRunnable, 600L)
    }

    fun markRenderDirty(frames: Int = 2) {
        if (frames > dirtyFramesRemaining) dirtyFramesRemaining = frames
    }

    fun persistDirtyPages(sync: Boolean = false) {
        libraryStore.persistDirtyPages(sync = sync)
    }

    fun setDisplaySize(w: Int, h: Int) {
        if (w > 0 && h > 0) {
            displayViewW = w.toFloat()
            displayViewH = h.toFloat()
        }
    }

    fun enqueueTouch(packet: TouchPacket) {
        touchQueue.offer(packet)
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        shadersAttempted = false
        firstFramePresented = false
        sceneInitialized = false
        shadowsAvailable = false
        shadowFbo = 0
        shadowTex = 0
        shadowShader = null
        beamShader = null
        sceneShader = null
        GlMesh.resetBindCache()
        shelfParts.clear()
        bookParts = null
        bookRoot.clearChildren()
        bookRoot.parts.clear()
        libraryStore.onGlContextLost()

        val rendererStr = runCatching { GLES30.glGetString(GLES30.GL_RENDERER)?.lowercase() ?: "" }.getOrDefault("")
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        isLowEndGpu = (am?.isLowRamDevice == true) || LOW_END_GPU_REGEX.containsMatchIn(rendererStr)
        shadowSize = if (isLowEndGpu) 1024 else 2048
        mainHandler.post { onGpuTierDetected(isLowEndGpu) }

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    private fun buildSceneContent() {
        shadersAttempted = true
        try {
            sceneShader = SceneShader()
            beamShader = BeamShader()
            shadowShader = ShadowShader()
            initShadowFbo()

            val shelfNodes = HashMap<BookType, GlNode>()
            for (bt in BookType.entries) {
                val holder = GlNode("shelf_book_${bt.id}")
                val parts = BookSceneBuilder.buildBookModelInto(holder, bt, typeface, isShelfClone = true)
                BookSceneBuilder.updateStackLayout(parts, 0, 0f, false, 0)
                shelfParts[bt] = parts
                shelfNodes[bt] = holder
            }

            roomBuilder.build(shelfNodes)
            lampBuilder.build(roomBuilder.outletPlugTipWorld)
            handRig.build()

            buildActiveBook(bookType, preserveCamera = hasSavedCamera, restoreReadingPos = true)
            lampBuilder.syncLighting(timeOfDay, deskLampOn)
            roomBuilder.setDayNightMode(timeOfDay)
            roomBuilder.setWallSwitchState(deskLampOn, timeOfDay == TimeOfDay.NIGHT)
            roomBuilder.setWindowOpenFactor(currentWindowOpen)
            handRig.setStyle(tool, showHandPencil, pencilColorArgb and 0xFFFFFF, brushSize, pencilGrade)

            updateWorldTree()
            fitShadowFrustum()
            shadowDirty = true

            lastFrameMs = SystemClock.uptimeMillis()
            sceneInitialized = true
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "Failed to build GL scene", t)
            mainHandler.post { onToast("Grafis 3D tidak didukung sepenuhnya") }
        } finally {
            mainHandler.post { onSceneReady() }
        }
    }

    private fun initShadowFbo() {
        shadowsAvailable = false
        val attempts = arrayOf(
            intArrayOf(GLES30.GL_DEPTH_COMPONENT24, GLES30.GL_UNSIGNED_INT),
            intArrayOf(GLES30.GL_DEPTH_COMPONENT16, GLES30.GL_UNSIGNED_SHORT)
        )
        for ((internalFmt, type) in attempts) {
            val fbos = IntArray(1)
            val texs = IntArray(1)
            GLES30.glGenFramebuffers(1, fbos, 0)
            GLES30.glGenTextures(1, texs, 0)
            val fbo = fbos[0]
            val tex = texs[0]
            if (fbo == 0 || tex == 0) {
                if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
                if (tex != 0) GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
                continue
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFmt, shadowSize, shadowSize, 0, GLES30.GL_DEPTH_COMPONENT, type, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_NONE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, tex, 0)
            GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
            GLES30.glReadBuffer(GLES30.GL_NONE)
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            if (status == GLES30.GL_FRAMEBUFFER_COMPLETE) {
                shadowFbo = fbo
                shadowTex = tex
                shadowsAvailable = true
                return
            }
            GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
        }
        android.util.Log.w(TAG, "Shadow FBO incomplete; running without shadow map")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = max(1, width).toFloat()
        viewH = max(1, height).toFloat()
        GLES30.glViewport(0, 0, max(1, width), max(1, height))
        if (sceneInitialized) {
            updateCameraBoundsOnly()
        }
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!firstFramePresented) {
            firstFramePresented = true
            GLES30.glClearColor(0.086f, 0.071f, 0.055f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            onRequestRender()
            return
        }
        if (!shadersAttempted && !sceneInitialized) {
            buildSceneContent()
        }
        if (!sceneInitialized) {
            GLES30.glClearColor(0.086f, 0.071f, 0.055f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            onRequestRender()
            return
        }
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 50L)) / 1000f
        lastFrameMs = now

        // Drain queued touches after updating matrices once
        updateViewProjMatrices()
        while (true) {
            val pkt = touchQueue.poll() ?: break
            touchController.handlePacket(pkt)
        }

        stepSimulations(dt)
        syncPageTextures()
        updateWorldTree()
        updateViewProjMatrices()
        updateCornerNavPositions()

        collectAllDrawables()
        renderShadowPass()
        renderMainPasses()

        if (dirtyFramesRemaining > 0) dirtyFramesRemaining--
        if (needsMoreFrames()) {
            onRequestRender()
        }
    }

    private fun needsMoreFrames(): Boolean {
        return !touchQueue.isEmpty() ||
            touchController.isInteracting() ||
            isFlipping ||
            camAnimActive ||
            abs(openFactor - targetOpenFactor) > 0.001f ||
            abs(currentWindowOpen - targetWindowOpen) > 0.001f ||
            shadowDirty ||
            pageModifiedThisFrame ||
            dirtyFramesRemaining > 0
    }

    private fun stepSimulations(dt: Float) {
        if (abs(openFactor - targetOpenFactor) > 0.001f) {
            openFactor = damp(openFactor, targetOpenFactor, 10f, dt)
            if (abs(openFactor - targetOpenFactor) < 0.002f) openFactor = targetOpenFactor
            bookParts?.let { BookSceneBuilder.updateStackLayout(it, spreadIndex, openFactor, pageMode == PageMode.SINGLE, singlePageIndex) }
            shadowDirty = true
        }

        if (abs(currentWindowOpen - targetWindowOpen) > 0.001f) {
            currentWindowOpen = damp(currentWindowOpen, targetWindowOpen, 8f, dt)
            if (abs(currentWindowOpen - targetWindowOpen) < 0.002f) currentWindowOpen = targetWindowOpen
            roomBuilder.setWindowOpenFactor(currentWindowOpen)
            shadowDirty = true
        }

        if (isFlipping) {
            val speed = dt / 0.56f
            flipProgress = if (flipDir > 0) (flipProgress + speed).coerceAtMost(1f) else (flipProgress - speed).coerceAtLeast(0f)
            bookParts?.let { BookSceneBuilder.deformFlippingPage(it, flipProgress, spreadIndex) }
            shadowDirty = true
            if ((flipDir > 0 && flipProgress >= 1f) || (flipDir < 0 && flipProgress <= 0f)) {
                finishFlip()
            }
        }

        if (camAnimActive) {
            camPos = Vec3(damp(camPos.x, camAnimPos.x, 9.5f, dt), damp(camPos.y, camAnimPos.y, 9.5f, dt), damp(camPos.z, camAnimPos.z, 9.5f, dt))
            camTarget = Vec3(damp(camTarget.x, camAnimTarget.x, 9.5f, dt), damp(camTarget.y, camAnimTarget.y, 9.5f, dt), damp(camTarget.z, camAnimTarget.z, 9.5f, dt))
            if (camPos.distanceTo(camAnimPos) < 0.015f && camTarget.distanceTo(camAnimTarget) < 0.015f) {
                camPos = camAnimPos; camTarget = camAnimTarget; camAnimActive = false
                updateSavedSnapshots()
                markCameraStateDirty()
            }
        }

        var curDist = camPos.distanceTo(camTarget)
        val polar = computePolarAngle(camPos, camTarget)
        val effectiveMax = BookMath.computeEffectiveStandingMaxDistance(polar, camTarget.y, baseDist)
        if (curDist > effectiveMax) {
            val dir = (camPos - camTarget).normalized()
            camPos = camTarget + dir * effectiveMax
            curDist = effectiveMax
        }
        if (!camAnimActive && curDist < baseDist - 0.22f) {
            cameraZoomedIn = true
        }
        if (cameraStateDirty) {
            val now = SystemClock.uptimeMillis()
            if (now - lastSaveMs >= 600L) {
                updateSavedSnapshots()
                persistViewStateNow()
            }
        }
        val fovBaseDist = max(baseDist, CameraBounds.DEFAULT_CAM_DIST)
        camFovDeg = BookMath.computeAdaptiveStandingFov(min(curDist, effectiveMax), fovBaseDist, effectiveMax)
        soundEngine.updateAmbientContext(targetWindowOpen >= 0.5f, timeOfDay)
    }

    private fun updateWorldTree() {
        roomBuilder.root.updateWorldMatrices()
        lampBuilder.propsRoot.updateWorldMatrices()
        lampBuilder.lampRoot.updateWorldMatrices()
        bookRoot.updateWorldMatrices()
        handRig.root.updateWorldMatrices()
        handRig.nibCursorNode.updateWorldMatrices()
    }

    private fun fitShadowFrustum() {
        Mat4.lookAt(lightViewMat, keyLightPos, keyLightTarget, Vec3(0f, 1f, 0f))
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        var found = false

        fun visit(node: GlNode) {
            if (!node.visible) return
            for (pIdx in 0 until node.parts.size) {
                val part = node.parts[pIdx]
                if (!part.worldBoundsValid) continue
                var casts = false
                for (mIdx in 0 until part.materials.size) {
                    val mat = part.materials[mIdx]
                    if (mat.castShadow && !mat.isAdditiveBeam && !mat.isTransparent) {
                        casts = true
                        break
                    }
                }
                if (!casts) continue
                found = true
                val xs = floatArrayOf(part.worldMinX, part.worldMaxX)
                val ys = floatArrayOf(part.worldMinY, part.worldMaxY)
                val zs = floatArrayOf(part.worldMinZ, part.worldMaxZ)
                for (cx in xs) {
                    for (cy in ys) {
                        for (cz in zs) {
                            val lv = Mat4.transformPoint(lightViewMat, Vec3(cx, cy, cz))
                            if (lv.x < minX) minX = lv.x; if (lv.x > maxX) maxX = lv.x
                            if (lv.y < minY) minY = lv.y; if (lv.y > maxY) maxY = lv.y
                            if (lv.z < minZ) minZ = lv.z; if (lv.z > maxZ) maxZ = lv.z
                        }
                    }
                }
            }
            for (cIdx in 0 until node.children.size) visit(node.children[cIdx])
        }

        visit(roomBuilder.root)
        visit(lampBuilder.propsRoot)
        visit(lampBuilder.lampRoot)
        visit(bookRoot)

        if (found) {
            val padXY = 1.4f
            val near = max(0.5f, -maxZ - 2.0f)
            val far = max(near + 10.0f, -minZ + 14.0f)
            Mat4.ortho(lightProjMat, minX - padXY, maxX + padXY, minY - padXY, maxY + padXY, near, far)
        } else {
            Mat4.ortho(lightProjMat, -22f, 22f, -22f, 22f, 2.0f, 68.0f)
        }
        Mat4.multiply(lightViewProjMat, lightProjMat, lightViewMat)
        shadowFrustum.setFromViewProj(lightViewProjMat)
    }

    private fun updateViewProjMatrices() {
        val aspect = max(0.35f, viewW / max(1f, viewH))
        Mat4.perspective(projMat, camFovDeg, aspect, 0.25f, 260f)
        Mat4.lookAt(viewMat, camPos, camTarget, camUp)
        Mat4.multiply(viewProjMat, projMat, viewMat)
        Mat4.invert(invViewProj, viewProjMat)
    }

    private fun collectAllDrawables() {
        cameraFrustum.setFromViewProj(viewProjMat)
        val handVis = handRig.root.visible
        if (handVis != lastHandVisible) {
            lastHandVisible = handVis
            shadowDirty = true
        }
        val needShadows = shadowDirty && shadowsAvailable && shadowFbo != 0
        opaqueItems.clear(); transparentItems.clear(); beamItems.clear()
        if (needShadows) shadowItems.clear()
        val sOut = if (needShadows) shadowItems else null
        val sFrustum = if (needShadows) shadowFrustum else null

        roomBuilder.root.collectDrawables(opaqueItems, transparentItems, beamItems, sOut, cameraFrustum, sFrustum)
        lampBuilder.propsRoot.collectDrawables(opaqueItems, transparentItems, beamItems, sOut, cameraFrustum, sFrustum)
        lampBuilder.lampRoot.collectDrawables(opaqueItems, transparentItems, beamItems, sOut, cameraFrustum, sFrustum)
        bookRoot.collectDrawables(opaqueItems, transparentItems, beamItems, sOut, cameraFrustum, sFrustum)
        handRig.root.collectDrawables(opaqueItems, transparentItems, beamItems, sOut, cameraFrustum, sFrustum)
        handRig.nibCursorNode.collectDrawables(opaqueItems, transparentItems, beamItems, sOut, cameraFrustum, sFrustum)
        opaqueItems.sortWith(OPAQUE_TEXTURE_COMPARATOR)
        transparentItems.sortBy { it.renderOrder }
        beamItems.sortBy { it.renderOrder }
    }

    private fun renderShadowPass() {
        if (!shadowDirty || !shadowsAvailable || shadowFbo == 0) return
        val ss = shadowShader ?: return
        shadowDirty = false
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glViewport(0, 0, shadowSize, shadowSize)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glColorMask(false, false, false, false)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(0.75f, 1.0f)

        GLES30.glUseProgram(ss.programId)
        GLES30.glUniformMatrix4fv(ss.uLightViewProj, 1, false, lightViewProjMat, 0)
        var lastCull = true
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        for (i in 0 until shadowItems.size) {
            val item = shadowItems[i]
            val wantCull = !item.material.doubleSided
            if (wantCull != lastCull) {
                if (wantCull) GLES30.glEnable(GLES30.GL_CULL_FACE) else GLES30.glDisable(GLES30.GL_CULL_FACE)
                lastCull = wantCull
            }
            GLES30.glUniformMatrix4fv(ss.uModel, 1, false, item.worldMatrix, 0)
            item.mesh.drawSubRange(item.range)
        }

        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun renderMainPasses() {
        val tod = BookMath.getTimeOfDayLightingConfig(timeOfDay)
        val flash = BookMath.getDeskLampFlashlightConfig(timeOfDay)
        writeHexToSrgb(tod.bgHex, tmpBgRgb)

        GLES30.glViewport(0, 0, max(1, viewW.toInt()), max(1, viewH.toInt()))
        GLES30.glClearColor(tmpBgRgb[0], tmpBgRgb[1], tmpBgRgb[2], 1f)
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val sc = sceneShader ?: return
        GLES30.glUseProgram(sc.programId)
        GLES30.glUniformMatrix4fv(sc.uViewProj, 1, false, viewProjMat, 0)
        GLES30.glUniformMatrix4fv(sc.uLightViewProj, 1, false, lightViewProjMat, 0)
        GLES30.glUniform3f(sc.uCamPos, camPos.x, camPos.y, camPos.z)

        GLES30.glUniform1f(sc.uExposure, tod.exposure)
        GLES30.glUniform1f(sc.uEnvIntensity, if (timeOfDay == TimeOfDay.NIGHT) 0.52f else 1.0f)
        writeHexToSrgb(tod.fogHex, tmpFogRgb)
        GLES30.glUniform3f(sc.uFogColor, tmpFogRgb[0], tmpFogRgb[1], tmpFogRgb[2])
        GLES30.glUniform1f(sc.uFogDensity, tod.fogDensity)

        writeHexToLinearRgb(tod.hemiSkyHex, tmpHemiSky)
        writeHexToLinearRgb(tod.hemiGroundHex, tmpHemiGnd)
        GLES30.glUniform3f(sc.uHemiSky, tmpHemiSky[0], tmpHemiSky[1], tmpHemiSky[2])
        GLES30.glUniform3f(sc.uHemiGround, tmpHemiGnd[0], tmpHemiGnd[1], tmpHemiGnd[2])
        GLES30.glUniform1f(sc.uHemiIntensity, tod.hemiIntensity)

        writeHexToLinearRgb(tod.keyHex, tmpKeyRgb)
        writeHexToLinearRgb(tod.rimHex, tmpRimRgb)
        GLES30.glUniform3f(sc.uKeyDir, keyLightDir.x, keyLightDir.y, keyLightDir.z)
        GLES30.glUniform3f(sc.uKeyColor, tmpKeyRgb[0], tmpKeyRgb[1], tmpKeyRgb[2])
        GLES30.glUniform1f(sc.uKeyIntensity, tod.keyIntensity)
        GLES30.glUniform3f(sc.uRimDir, rimLightDir.x, rimLightDir.y, rimLightDir.z)
        GLES30.glUniform3f(sc.uRimColor, tmpRimRgb[0], tmpRimRgb[1], tmpRimRgb[2])
        GLES30.glUniform1f(sc.uRimIntensity, tod.rimIntensity)

        writeHexToLinearRgb(tod.lampPoolHex, tmpPoolRgb)
        val bCenter = lampBuilder.lampFk.worldBulbCenter
        GLES30.glUniform3f(sc.uPointPos, bCenter.x, bCenter.y, bCenter.z)
        GLES30.glUniform3f(sc.uPointColor, tmpPoolRgb[0], tmpPoolRgb[1], tmpPoolRgb[2])
        GLES30.glUniform1f(sc.uPointIntensity, if (deskLampOn) flash.poolIntensity else 0f)
        GLES30.glUniform1f(sc.uPointDist, flash.poolDistance)

        val rig = lampBuilder.lampSpotRig
        writeHexToLinearRgb(flash.spotColorHex, tmpSpotRgb)
        val sDir = lampBuilder.lampFk.beamDir.normalized()
        GLES30.glUniform3f(sc.uSpotPos, rig.coneApexWorld.x, rig.coneApexWorld.y, rig.coneApexWorld.z)
        GLES30.glUniform3f(sc.uSpotDir, sDir.x, sDir.y, sDir.z)
        GLES30.glUniform3f(sc.uSpotColor, tmpSpotRgb[0], tmpSpotRgb[1], tmpSpotRgb[2])
        GLES30.glUniform1f(sc.uSpotIntensity, if (deskLampOn) flash.spotIntensity else 0f)
        GLES30.glUniform1f(sc.uSpotCosOuter, kotlin.math.cos(rig.spotAngleRad))
        GLES30.glUniform1f(sc.uSpotCosInner, kotlin.math.cos(rig.spotAngleRad * (1f - flash.spotPenumbra)))
        GLES30.glUniform1f(sc.uSpotCoreIntensity, if (deskLampOn) flash.coreIntensity else 0f)
        GLES30.glUniform1f(sc.uSpotCoreCosOuter, kotlin.math.cos(flash.coreAngleRad))
        GLES30.glUniform1f(sc.uSpotDist, rig.boundedSpotDistance)
        GLES30.glUniform1f(sc.uSpotDecay, flash.spotDecay)
        GLES30.glUniform1i(sc.uShadowsEnabled, if (shadowsAvailable && shadowTex != 0) 1 else 0)
        GLES30.glUniform1f(sc.uShadowTexel, 1f / shadowSize.toFloat())

        if (shadowsAvailable && shadowTex != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        }
        GLES30.glUniform1i(sc.uShadowMap, 1)
        GLES30.glUniform1i(sc.uTex, 0)

        var lastCullEnabled = true
        var lastDepthMask = true
        var lastBoundTex = -1
        var lastHasTex = -1
        var lastAdditive = false
        var lastUnlit = -1
        var lastDisableFog = -1
        var lastExcludeSpot = -1
        var lastReceiveShadow = -1
        var lastTexRot180 = -1
        var lastTexFlipU = -1
        var lastRoughness = -1f
        var lastMetalness = -1f
        var lastSpecular = -1f
        var lastAlpha = -1f
        var lastRepeatX = Float.NaN
        var lastRepeatY = Float.NaN
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        fun drawList(list: List<DrawableItem>, isTransparentPass: Boolean = false) {
            for (i in 0 until list.size) {
                val item = list[i]
                val m = item.material
                val wantCull = !m.doubleSided
                if (wantCull != lastCullEnabled) {
                    if (wantCull) GLES30.glEnable(GLES30.GL_CULL_FACE) else GLES30.glDisable(GLES30.GL_CULL_FACE)
                    lastCullEnabled = wantCull
                }
                if (isTransparentPass && m.isAdditive != lastAdditive) {
                    if (m.isAdditive) {
                        GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ZERO, GLES30.GL_ONE)
                    } else {
                        GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE)
                    }
                    lastAdditive = m.isAdditive
                }
                if (m.polygonOffset) {
                    GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
                    GLES30.glPolygonOffset(-1f, -1f)
                }
                if (m.depthWrite != lastDepthMask) {
                    GLES30.glDepthMask(m.depthWrite)
                    lastDepthMask = m.depthWrite
                }
                GLES30.glUniformMatrix4fv(sc.uModel, 1, false, item.worldMatrix, 0)
                GLES30.glUniformMatrix3fv(sc.uNormalMat, 1, false, item.normalMatrix, 0)

                if (m.unlit) writeHexToSrgb(m.baseColorHex, tmpBaseRgb) else writeHexToLinearRgb(m.baseColorHex, tmpBaseRgb)
                writeHexToLinearRgb(m.emissiveHex, tmpEmRgb)
                GLES30.glUniform3f(sc.uBaseColor, tmpBaseRgb[0], tmpBaseRgb[1], tmpBaseRgb[2])
                GLES30.glUniform3f(sc.uEmissive, tmpEmRgb[0] * m.emissiveIntensity, tmpEmRgb[1] * m.emissiveIntensity, tmpEmRgb[2] * m.emissiveIntensity)
                if (m.roughness != lastRoughness) { GLES30.glUniform1f(sc.uRoughness, m.roughness); lastRoughness = m.roughness }
                if (m.metalness != lastMetalness) { GLES30.glUniform1f(sc.uMetalness, m.metalness); lastMetalness = m.metalness }
                if (m.specularStrength != lastSpecular) { GLES30.glUniform1f(sc.uSpecular, m.specularStrength); lastSpecular = m.specularStrength }
                if (m.alpha != lastAlpha) { GLES30.glUniform1f(sc.uAlpha, m.alpha); lastAlpha = m.alpha }

                val unlitI = if (m.unlit) 1 else 0
                if (unlitI != lastUnlit) { GLES30.glUniform1i(sc.uUnlit, unlitI); lastUnlit = unlitI }
                val fogI = if (m.disableFog) 1 else 0
                if (fogI != lastDisableFog) { GLES30.glUniform1i(sc.uDisableFog, fogI); lastDisableFog = fogI }
                val exclI = if (m.excludeSpotLight) 1 else 0
                if (exclI != lastExcludeSpot) { GLES30.glUniform1i(sc.uExcludeSpotLight, exclI); lastExcludeSpot = exclI }
                val recI = if (m.receiveShadow) 1 else 0
                if (recI != lastReceiveShadow) { GLES30.glUniform1i(sc.uReceiveShadow, recI); lastReceiveShadow = recI }
                if (m.texRepeat.x != lastRepeatX || m.texRepeat.y != lastRepeatY) {
                    GLES30.glUniform2f(sc.uTexRepeat, m.texRepeat.x, m.texRepeat.y)
                    lastRepeatX = m.texRepeat.x; lastRepeatY = m.texRepeat.y
                }
                val r180I = if (m.texRot180) 1 else 0
                if (r180I != lastTexRot180) { GLES30.glUniform1i(sc.uTexRot180, r180I); lastTexRot180 = r180I }
                val flipUI = if (m.texFlipU) 1 else 0
                if (flipUI != lastTexFlipU) { GLES30.glUniform1i(sc.uTexFlipU, flipUI); lastTexFlipU = flipUI }

                val hasTex = if (m.textureId != 0) 1 else 0
                if (hasTex == 1 && m.textureId != lastBoundTex) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, m.textureId)
                    lastBoundTex = m.textureId
                }
                if (hasTex != lastHasTex) {
                    GLES30.glUniform1i(sc.uHasTex, hasTex)
                    lastHasTex = hasTex
                }
                item.mesh.drawSubRange(item.range)
                if (m.polygonOffset) {
                    GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
                }
            }
        }

        GLES30.glDisable(GLES30.GL_BLEND)
        drawList(opaqueItems, isTransparentPass = false)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE)
        drawList(transparentItems, isTransparentPass = true)

        if (beamItems.isNotEmpty()) {
            val bs = beamShader ?: return
            GLES30.glUseProgram(bs.programId)
            GLES30.glUniformMatrix4fv(bs.uViewProj, 1, false, viewProjMat, 0)
            GLES30.glUniform3f(bs.uCamPos, camPos.x, camPos.y, camPos.z)
            GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ZERO, GLES30.GL_ONE)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glDepthMask(false)
            for (i in 0 until beamItems.size) {
                val item = beamItems[i]
                val m = item.material
                writeHexToSrgb(m.baseColorHex, tmpBeamRgb)
                GLES30.glUniformMatrix4fv(bs.uModel, 1, false, item.worldMatrix, 0)
                GLES30.glUniformMatrix3fv(bs.uNormalMat, 1, false, item.normalMatrix, 0)
                GLES30.glUniform3f(bs.uColor, tmpBeamRgb[0], tmpBeamRgb[1], tmpBeamRgb[2])
                GLES30.glUniform1f(bs.uOpacity, m.beamOpacity)
                GLES30.glUniform1i(bs.uInnerMode, if (m.beamInnerMode) 1 else 0)
                item.mesh.drawSubRange(item.range)
            }
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun buildActiveBook(
        type: BookType,
        preserveCamera: Boolean = false,
        restoreReadingPos: Boolean = false
    ) {
        bookParts?.release()
        bookRoot.releaseMeshesRecursive()
        bookRoot.clearChildren()
        bookType = type
        val entry = libraryStore.ensureEntry(type, timeOfDay)
        currentEntry = entry
        prefs.getString("${KEY_PAPER_TYPE_PREFIX}${type.id}", null)?.let { id ->
            entry.paperType = PaperType.fromId(id)
        }
        prefs.getString("${KEY_PAPER_TONE_PREFIX}${type.id}", null)?.let { id ->
            entry.paperTone = PaperTone.fromId(id)
        }
        if (restoreReadingPos) {
            entry.spreadIndex = spreadIndex.coerceIn(0, BookMath.TOTAL_SPREADS - 1)
            entry.singlePageIndex = singlePageIndex.coerceIn(0, BookMath.TOTAL_PAGES - 1)
            openFactor = if (isOpen) 1f else 0f
            targetOpenFactor = openFactor
        } else {
            val sp = prefs.getInt("${KEY_SPREAD_PREFIX}${type.id}", entry.spreadIndex)
            val sg = prefs.getInt("${KEY_SINGLE_PREFIX}${type.id}", entry.singlePageIndex)
            entry.spreadIndex = sp.coerceIn(0, BookMath.TOTAL_SPREADS - 1)
            entry.singlePageIndex = sg.coerceIn(0, BookMath.TOTAL_PAGES - 1)
            spreadIndex = entry.spreadIndex
            singlePageIndex = entry.singlePageIndex
        }
        bookParts = BookSceneBuilder.buildBookModelInto(bookRoot, type, typeface, isShelfClone = false).also {
            BookSceneBuilder.updateStackLayout(it, spreadIndex, openFactor, pageMode == PageMode.SINGLE, singlePageIndex)
            BookSceneBuilder.updateEdgePaperTone(it, entry.paperTone, timeOfDay)
        }
        roomBuilder.setActiveBookType(type)
        shadowDirty = true
        syncPageTextures(force = true)
        if (preserveCamera) {
            updateCameraBoundsOnly()
            val p = savedCamPos
            val t = savedCamTarget
            camAnimActive = false
            cameraZoomedIn = savedCameraZoomedIn
            val curD = p.distanceTo(t)
            val polarRaw = computePolarAngle(p, t)
            val effectiveMax = BookMath.computeEffectiveStandingMaxDistance(polarRaw, baseTarget.y, baseDist)
            val boundedPos = if (curD > effectiveMax) {
                t + (p - t).normalized() * effectiveMax
            } else p
            val bounds = BookMath.computeBookPanBounds(
                pageMode, singlePageIndex, isOpen, bookType, baseTarget, baseDist,
                min(curD, effectiveMax), CameraBounds.MIN_DISTANCE, bookRoot.position.z,
                keepZoomBounds = cameraZoomedIn
            )
            val clamped = BookMath.clampCameraPanTarget(boundedPos, t, baseTarget.y, bounds)
            camTarget = clamped.target
            camPos = clamped.pos
        } else {
            updateCameraFraming(immediate = true)
        }
        updateSavedSnapshots()
        notifyUiState()
    }

    private fun syncPageTextures(force: Boolean = false) {
        val parts = bookParts ?: return
        val entry = currentEntry ?: return
        if (!force && !pageModifiedThisFrame && !isFlipping) return
        pageModifiedThisFrame = false
        val lIdx = spreadIndex * 2
        val rIdx = spreadIndex * 2 + 1
        parts.leftPageMat.textureId = entry.pages[lIdx].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
        parts.rightPageMat.textureId = entry.pages[rIdx].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
        if (isFlipping) {
            if (flipDir > 0) {
                parts.flipFrontMat.textureId = entry.pages[flipFromSpread * 2 + 1].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
                parts.flipBackMat.textureId = entry.pages[flipToSpread * 2].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
                parts.rightPageMat.textureId = entry.pages[flipToSpread * 2 + 1].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
            } else {
                parts.flipBackMat.textureId = entry.pages[flipFromSpread * 2].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
                parts.flipFrontMat.textureId = entry.pages[flipToSpread * 2 + 1].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
                parts.leftPageMat.textureId = entry.pages[flipToSpread * 2].ensureGlTexture(bookType, entry.paperType, entry.paperTone, timeOfDay)
            }
        }
    }

    fun setBookType(type: BookType) {
        if (type == bookType) return
        currentEntry?.pages?.forEach { it.releaseGlSurface() }
        isFlipping = false
        bookParts?.flipPivot?.visible = false
        buildActiveBook(type)
        hasSavedCamera = true
        persistViewStateNow()
    }

    fun setPaper(paper: PaperType, tone: PaperTone) {
        val entry = currentEntry ?: return
        entry.paperType = paper
        entry.paperTone = tone
        val visL = spreadIndex * 2
        val visR = visL + 1
        entry.pages.forEachIndexed { idx, pb ->
            if (idx == visL || idx == visR) {
                pb.renderBackground(bookType, paper, tone, timeOfDay)
            } else {
                pb.invalidateBackground()
            }
        }
        bookParts?.let { BookSceneBuilder.updateEdgePaperTone(it, tone, timeOfDay) }
        pageModifiedThisFrame = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        notifyUiState()
    }

    fun setPageMode(mode: PageMode) {
        if (pageMode == mode) return
        pageMode = mode
        if (mode == PageMode.SINGLE) {
            singlePageIndex = spreadIndex * 2
            currentEntry?.singlePageIndex = singlePageIndex
        }
        bookParts?.let { BookSceneBuilder.updateStackLayout(it, spreadIndex, openFactor, pageMode == PageMode.SINGLE, singlePageIndex) }
        updateCameraFraming(immediate = false)
        hasSavedCamera = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        notifyUiState()
    }

    fun flipPage(dir: Int) {
        if (!isOpen || isFlipping) return
        val nav = BookMath.resolvePageNavigation(pageMode, spreadIndex, singlePageIndex, dir) ?: return
        val entry = currentEntry ?: return
        val prevSingle = singlePageIndex
        entry.singlePageIndex = nav.nextSinglePage
        singlePageIndex = nav.nextSinglePage
        if (!nav.needsLeafFlip) {
            updateCameraFraming(immediate = false)
            hasSavedCamera = true
            dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
            updateSavedSnapshots()
            markCameraStateDirty()
            notifyUiState()
            return
        }
        isFlipping = true
        flipDir = dir
        flipFromSpread = spreadIndex
        flipToSpread = nav.nextSpread
        flipFromSingle = prevSingle
        flipToSingle = nav.nextSinglePage
        flipProgress = if (dir > 0) 0f else 1f
        bookParts?.let { parts ->
            parts.flipPivot.visible = true
            BookSceneBuilder.deformFlippingPage(parts, flipProgress, spreadIndex)
        }
        soundEngine.playPageFlip(bookType)
        syncPageTextures(force = true)
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        notifyUiState()
    }

    private fun finishFlip() {
        isFlipping = false
        bookParts?.flipPivot?.visible = false
        spreadIndex = flipToSpread
        currentEntry?.spreadIndex = spreadIndex
        bookParts?.let { BookSceneBuilder.updateStackLayout(it, spreadIndex, openFactor, pageMode == PageMode.SINGLE, singlePageIndex) }
        shadowDirty = true
        syncPageTextures(force = true)
        updateCameraFraming(immediate = false)
        hasSavedCamera = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        notifyUiState()
    }

    fun toggleBookOpen() {
        isOpen = !isOpen
        targetOpenFactor = if (isOpen) 1f else 0f
        soundEngine.playBookThud(!isOpen, bookType)
        handRig.updateAt(null, tool, false, camPos, camTarget, camUp)
        updateCameraFraming(immediate = false)
        hasSavedCamera = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        notifyUiState()
    }

    fun setTool(newTool: ToolType, notifyUi: Boolean = true) {
        tool = newTool
        handRig.setStyle(tool, showHandPencil, pencilColorArgb and 0xFFFFFF, brushSize, pencilGrade)
        if (tool == ToolType.CAMERA) handRig.updateAt(null, tool, false, camPos, camTarget, camUp)
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        if (notifyUi) notifyUiState()
    }

    fun setShowHandPencil(show: Boolean, notifyUi: Boolean = true) {
        showHandPencil = show
        handRig.setStyle(tool, showHandPencil, pencilColorArgb and 0xFFFFFF, brushSize, pencilGrade)
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        if (notifyUi) notifyUiState()
    }

    fun setPencilGrade(grade: PencilGrade, notifyUi: Boolean = true) {
        pencilGrade = grade
        handRig.setStyle(tool, showHandPencil, pencilColorArgb and 0xFFFFFF, brushSize, pencilGrade)
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        if (notifyUi) notifyUiState()
    }

    fun setPencilColor(argb: Int, notifyUi: Boolean = true) {
        pencilColorArgb = argb
        handRig.setStyle(tool, showHandPencil, pencilColorArgb and 0xFFFFFF, brushSize, pencilGrade)
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        if (notifyUi) notifyUiState()
    }

    fun setBrushSize(size: Float, notifyUi: Boolean = true) {
        brushSize = size
        handRig.setStyle(tool, showHandPencil, pencilColorArgb and 0xFFFFFF, brushSize, pencilGrade)
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        if (notifyUi) notifyUiState()
    }

    fun undo() {
        val entry = currentEntry ?: return
        val targetIdx = if (pageMode == PageMode.SINGLE) singlePageIndex else lastEditedPageIdx.coerceIn(spreadIndex * 2, spreadIndex * 2 + 1)
        val ok = entry.pages[targetIdx].undo() || entry.pages[spreadIndex * 2 + (if (targetIdx % 2 == 0) 1 else 0)].undo()
        if (ok) {
            pageModifiedThisFrame = true
            dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
            libraryStore.persistDirtyPages(sync = false)
            onToast("Goresan diurungkan")
        } else {
            onToast("Tidak ada yang dapat diurungkan")
        }
    }

    fun clearActivePage() {
        val entry = currentEntry ?: return
        val l = entry.pages[spreadIndex * 2]
        val r = entry.pages[spreadIndex * 2 + 1]
        val idx = BookMath.resolveSpreadPageToClear(
            pageMode, spreadIndex, singlePageIndex, lastEditedPageIdx,
            l.hasDrawnContent(), r.hasDrawnContent(), l.lastEditedAt, r.lastEditedAt
        )
        entry.pages[idx].clear()
        pageModifiedThisFrame = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        libraryStore.persistDirtyPages(sync = false)
        onToast("Halaman ${idx + 1} dibersihkan")
    }

    fun resetCamera() {
        cameraTopDown = false
        updateCameraFraming(immediate = false)
        hasSavedCamera = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
    }

    fun resetCameraTopDown() {
        cameraTopDown = true
        updateCameraFraming(immediate = false)
        hasSavedCamera = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
    }

    fun setTimeOfDay(mode: TimeOfDay) {
        if (timeOfDay == mode) return
        timeOfDay = mode
        if (mode == TimeOfDay.NIGHT && !deskLampOn) {
            deskLampOn = true
        }
        roomBuilder.setDayNightMode(mode)
        roomBuilder.setWallSwitchState(deskLampOn, mode == TimeOfDay.NIGHT)
        lampBuilder.syncLighting(mode, deskLampOn)
        val entry = currentEntry
        if (entry != null) {
            val visL = spreadIndex * 2
            val visR = visL + 1
            entry.pages.forEachIndexed { idx, pb ->
                if (idx == visL || idx == visR) {
                    pb.renderBackground(bookType, entry.paperType, entry.paperTone, mode)
                } else {
                    pb.invalidateBackground()
                }
            }
            bookParts?.let { BookSceneBuilder.updateEdgePaperTone(it, entry.paperTone, mode) }
        }
        pageModifiedThisFrame = true
        soundEngine.updateAmbientContext(targetWindowOpen >= 0.5f, timeOfDay)
        shadowDirty = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        notifyUiState()
    }

    fun toggleWindowOpen() {
        targetWindowOpen = if (targetWindowOpen < 0.5f) 1f else 0f
        val opened = targetWindowOpen >= 0.5f
        soundEngine.updateAmbientContext(opened, timeOfDay)
        soundEngine.playWindowSound(opened)
        shadowDirty = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        notifyUiState()
        onToast(if (opened) "Jendela dibuka" else "Jendela ditutup")
    }

    fun toggleDeskLamp() {
        deskLampOn = !deskLampOn
        lampBuilder.syncLighting(timeOfDay, deskLampOn)
        roomBuilder.setWallSwitchState(deskLampOn, timeOfDay == TimeOfDay.NIGHT)
        soundEngine.playLampClick()
        shadowDirty = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
        notifyUiState()
        onToast(if (deskLampOn) "Lampu meja dinyalakan" else "Lampu meja dimatikan")
    }

    private fun updateCameraBoundsOnly(): BookMath.CameraFraming? {
        if (bookParts == null) return null
        val aspect = max(0.35f, viewW / max(1f, viewH))
        val framing = BookMath.computeBookModeFraming(
            isOpen = isOpen,
            pageMode = pageMode,
            singlePageIndex = singlePageIndex,
            bookType = bookType,
            fovDeg = CameraBounds.BASE_FOV,
            aspect = aspect,
            bookRootZ = bookRoot.position.z
        )
        baseFovDeg = CameraBounds.BASE_FOV
        baseTarget = framing.target
        baseDist = framing.dist
        return framing
    }

    private fun topDownPosFor(target: Vec3, dist: Float): Vec3 =
        Vec3(target.x, target.y + dist, target.z + dist * 0.004f)

    private fun updateCameraFraming(immediate: Boolean) {
        val framing = updateCameraBoundsOnly() ?: return
        cameraZoomedIn = false
        val desiredPos = if (cameraTopDown) topDownPosFor(framing.target, framing.dist) else framing.pos
        if (immediate) {
            camPos = desiredPos; camTarget = framing.target; camFovDeg = CameraBounds.BASE_FOV; camAnimActive = false
        } else {
            camAnimPos = desiredPos; camAnimTarget = framing.target; camAnimActive = true
        }
    }

    private fun updateCornerNavPositions() {
        val parts = bookParts
        if (parts == null || !isOpen || openFactor < 0.85f) {
            if (lastCornerPos.valid) {
                lastCornerPos = CornerNavPositions(valid = false)
                onUiStateChanged { it.copy(cornerNav = lastCornerPos) }
            }
            return
        }
        val spec = parts.spec
        val topY = spec.coverThickness + spec.totalStackThickness * 0.55f
        val (prevWorld, nextWorld) = if (parts.topBound) {
            val leftZ = bookRoot.position.z + parts.spineGap * 0.5f + spec.pageH
            Pair(Vec3(-spec.pageW * 0.5f, topY, leftZ), Vec3(spec.pageW * 0.5f, topY, leftZ))
        } else {
            val lX = if (pageMode == PageMode.SINGLE && singlePageIndex % 2 == 1) parts.spineGap * 0.5f else -(spec.pageW + parts.spineGap * 0.5f)
            val rX = if (pageMode == PageMode.SINGLE && singlePageIndex % 2 == 0) -parts.spineGap * 0.5f else (spec.pageW + parts.spineGap * 0.5f)
            val bz = bookRoot.position.z + spec.pageH * 0.5f
            Pair(Vec3(lX, topY, bz), Vec3(rX, topY, bz))
        }
        val projW = if (displayViewW > 0f) displayViewW else viewW
        val projH = if (displayViewH > 0f) displayViewH else viewH
        fun project(w: Vec3): Pair<Float, Float>? {
            val x = viewProjMat[0] * w.x + viewProjMat[4] * w.y + viewProjMat[8] * w.z + viewProjMat[12]
            val y = viewProjMat[1] * w.x + viewProjMat[5] * w.y + viewProjMat[9] * w.z + viewProjMat[13]
            val pw = viewProjMat[3] * w.x + viewProjMat[7] * w.y + viewProjMat[11] * w.z + viewProjMat[15]
            if (pw <= 0.05f) return null
            return Pair((x / pw * 0.5f + 0.5f) * projW, (0.5f - y / pw * 0.5f) * projH)
        }
        val p = project(prevWorld)
        val n = project(nextWorld)
        val next = if (p != null && n != null) CornerNavPositions(p.first, p.second, n.first, n.second, true) else CornerNavPositions(valid = false)
        if (next.valid != lastCornerPos.valid || abs(next.prevX - lastCornerPos.prevX) > 3.5f || abs(next.prevY - lastCornerPos.prevY) > 3.5f || abs(next.nextX - lastCornerPos.nextX) > 3.5f) {
            lastCornerPos = next
            onUiStateChanged { it.copy(cornerNav = next) }
        }
    }

    private fun notifyUiState() {
        val entry = currentEntry
        onUiStateChanged {
            it.copy(
                bookType = bookType,
                paperType = entry?.paperType ?: it.paperType,
                paperTone = entry?.paperTone ?: it.paperTone,
                pageMode = pageMode,
                spreadIndex = spreadIndex,
                singlePageIndex = singlePageIndex,
                isOpen = isOpen,
                isFlipping = isFlipping,
                tool = tool,
                showHandPencil = showHandPencil,
                pencilGrade = pencilGrade,
                pencilColorArgb = pencilColorArgb,
                brushSize = brushSize,
                windowOpen = targetWindowOpen >= 0.5f,
                deskLampOn = deskLampOn,
                timeOfDay = timeOfDay
            )
        }
    }

    override fun activePageBuffer(isLeftSide: Boolean): PageBuffer? = currentEntry?.pages?.getOrNull(spreadIndex * 2 + if (isLeftSide) 0 else 1)
    override fun markPageEdited(pageIdx: Int) {
        lastEditedPageIdx = pageIdx
        savedLastEditedPageIdx = pageIdx
    }
    override fun onPencilTouchSound() {
        if (tool == ToolType.PENCIL) soundEngine.playPencilTouch(pencilGrade)
    }
    override fun onStrokeVelocity(v: Float) = soundEngine.setStrokeVelocity(tool, v, pencilGrade)
    override fun onStopStrokeSound() {
        soundEngine.stopStroke()
        libraryStore.persistDirtyPages(sync = false)
    }
    override fun onUpdateHandTool(worldPos: Vec3?, isWriting: Boolean) {
        handRig.updateAt(worldPos, tool, isWriting, camPos, camTarget, camUp)
        if (worldPos != null) shadowDirty = true
    }
    override fun onPageModified() { pageModifiedThisFrame = true }
    override fun onDoubleTapBookCheck(): Boolean = true

    override fun onRoomObjectTap(tag: String) {
        when (tag) {
            "window" -> toggleWindowOpen()
            "wall_switch" -> toggleDeskLamp()
            "book_cover" -> if (!isOpen) toggleBookOpen()
        }
    }

    override fun onApplyCameraPosTarget(newPos: Vec3, newTarget: Vec3) {
        camAnimActive = false
        var curD = newPos.distanceTo(newTarget)
        val polarRaw = computePolarAngle(newPos, newTarget)
        val effectiveMax = BookMath.computeEffectiveStandingMaxDistance(polarRaw, baseTarget.y, baseDist)
        val boundedPos = if (curD > effectiveMax) {
            curD = effectiveMax
            newTarget + (newPos - newTarget).normalized() * effectiveMax
        } else newPos
        if (curD < baseDist - 0.22f) {
            cameraZoomedIn = true
        }
        val bounds = BookMath.computeBookPanBounds(
            pageMode, singlePageIndex, isOpen, bookType, baseTarget, baseDist,
            curD, CameraBounds.MIN_DISTANCE, bookRoot.position.z,
            keepZoomBounds = cameraZoomedIn
        )
        val clamped = BookMath.clampCameraPanTarget(boundedPos, newTarget, baseTarget.y, bounds)
        camTarget = clamped.target
        camPos = clamped.pos
        hasSavedCamera = true
        updateSavedSnapshots(clamped.pos, clamped.target)
        markCameraStateDirty()
    }

    override fun onAnimateCameraTo(newPos: Vec3, newTarget: Vec3) {
        camAnimPos = newPos
        camAnimTarget = newTarget
        camAnimActive = true
        hasSavedCamera = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots(newPos, newTarget)
        markCameraStateDirty()
    }

    override fun onSetCameraZoomedIn(zoomed: Boolean) {
        cameraZoomedIn = zoomed
        savedCameraZoomedIn = zoomed
        markCameraStateDirty()
    }

    override fun onResetCamera() {
        updateCameraFraming(immediate = false)
        hasSavedCamera = true
        dirtyFramesRemaining = max(dirtyFramesRemaining, 2)
        updateSavedSnapshots()
        markCameraStateDirty()
    }

    fun onPauseCleanup() {
        mainHandler.removeCallbacks(debouncedSaveRunnable)
        currentEntry?.pages?.forEach { it.releaseGlSurface() }
        roomBuilder.release()
        lampBuilder.release()
        bookParts?.release()
        bookRoot.releaseMeshesRecursive()
        shelfParts.values.forEach { it.release() }
        handRig.release()
        shadowShader?.release(); shadowShader = null
        beamShader?.release(); beamShader = null
        sceneShader?.release(); sceneShader = null
        if (shadowFbo != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0); shadowFbo = 0 }
        if (shadowTex != 0) { GLES30.glDeleteTextures(1, intArrayOf(shadowTex), 0); shadowTex = 0 }
        GlMesh.resetBindCache()
    }

    companion object {
        private const val TAG = "BookSceneRenderer"
        private const val PREFS_NAME = "kertas_grafit_prefs"
        private const val KEY_HAS_SAVED_CAMERA = "has_saved_camera"
        private const val KEY_CAM_POS_X = "cam_pos_x"
        private const val KEY_CAM_POS_Y = "cam_pos_y"
        private const val KEY_CAM_POS_Z = "cam_pos_z"
        private const val KEY_CAM_TARGET_X = "cam_target_x"
        private const val KEY_CAM_TARGET_Y = "cam_target_y"
        private const val KEY_CAM_TARGET_Z = "cam_target_z"
        private const val KEY_CAM_ZOOMED_IN = "cam_zoomed_in"
        private const val KEY_CAM_TOP_DOWN = "cam_top_down"
        private const val TOP_DOWN_POLAR_THRESHOLD = 0.08f
        private const val KEY_BOOK_TYPE = "book_type"
        private const val KEY_PAGE_MODE = "page_mode"
        private const val KEY_SPREAD_INDEX = "spread_index"
        private const val KEY_SINGLE_PAGE_INDEX = "single_page_index"
        private const val KEY_IS_OPEN = "is_open"
        private const val KEY_LAST_EDITED_PAGE = "last_edited_page"
        private const val KEY_SPREAD_PREFIX = "spread_index_"
        private const val KEY_SINGLE_PREFIX = "single_page_index_"
        private const val KEY_PAPER_TYPE_PREFIX = "paper_type_"
        private const val KEY_PAPER_TONE_PREFIX = "paper_tone_"
        private const val KEY_TOOL = "tool"
        private const val KEY_SHOW_HAND_PENCIL = "show_hand_pencil"
        private const val KEY_PENCIL_GRADE = "pencil_grade"
        private const val KEY_PENCIL_COLOR_ARGB = "pencil_color_argb"
        private const val KEY_BRUSH_SIZE = "brush_size"
        private const val KEY_TIME_OF_DAY = "time_of_day"
        private const val KEY_DESK_LAMP_ON = "desk_lamp_on"
        private const val KEY_WINDOW_OPEN = "window_open"
        private val LOW_END_GPU_REGEX = Regex(
            "mali-g31|mali-g51|mali-g52|mali-g57|mali-g68|mali-t|adreno.*(3\\d\\d|4\\d\\d|5\\d\\d|61\\d|62\\d)|powervr|swiftshader|img"
        )
        private val OPAQUE_TEXTURE_COMPARATOR = Comparator<DrawableItem> { a, b ->
            val cmp = a.material.textureId.compareTo(b.material.textureId)
            if (cmp != 0) cmp else a.mesh.hashCode().compareTo(b.mesh.hashCode())
        }
    }
}
