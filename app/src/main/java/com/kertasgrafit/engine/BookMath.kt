package com.kertasgrafit.engine

import com.kertasgrafit.model.BookSpec
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.PageMode
import com.kertasgrafit.model.PaperTone
import com.kertasgrafit.model.PaperType
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class Vec2(val x: Float, val y: Float)

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun distanceTo(o: Vec3): Float = (this - o).length()
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }
    fun lerp(o: Vec3, t: Float) = Vec3(
        x + (o.x - x) * t,
        y + (o.y - y) * t,
        z + (o.z - z) * t
    )
}

object BookMath {
    const val TOTAL_SPREADS = 8
    const val TOTAL_PAGES = TOTAL_SPREADS * 2
    const val LEATHER_JOURNAL_REAL_HEIGHT_M = 0.297f

    val BOOK_SPECS: Map<BookType, BookSpec> = mapOf(
        BookType.SPIRAL to BookSpec(
            type = BookType.SPIRAL,
            label = "Buku Tulis Spiral",
            pageW = 1.95f,
            pageH = 2.65f,
            coverMarginX = 0.06f,
            coverMarginY = 0.06f,
            coverThickness = 0.03f,
            totalStackThickness = 0.16f,
            canvasW = 832,
            canvasH = 1130,
            coverColorHex = 0x3b4958,
            spineColorHex = 0x262f3a,
            accentColorHex = 0xc8ccd0,
            defaultPaper = PaperType.GRID,
            defaultTone = PaperTone.WHITE
        ),
        BookType.LEATHER to BookSpec(
            type = BookType.LEATHER,
            label = "Jurnal Kulit",
            pageW = 1.85f,
            pageH = 2.55f,
            coverMarginX = 0.08f,
            coverMarginY = 0.08f,
            coverThickness = 0.045f,
            totalStackThickness = 0.22f,
            canvasW = 832,
            canvasH = 1148,
            coverColorHex = 0x5c2b22,
            spineColorHex = 0x451f18,
            accentColorHex = 0xcfa45d,
            defaultPaper = PaperType.LINED,
            defaultTone = PaperTone.CREAM
        ),
        BookType.SKETCHBOOK to BookSpec(
            type = BookType.SKETCHBOOK,
            label = "Buku Sketsa",
            pageW = 1.76f,
            pageH = 2.65f,
            coverMarginX = 0.07f,
            coverMarginY = 0.07f,
            coverThickness = 0.04f,
            totalStackThickness = 0.18f,
            canvasW = 760,
            canvasH = 1144,
            coverColorHex = 0x2b2d30,
            spineColorHex = 0x1e2022,
            accentColorHex = 0xc8ccd0,
            defaultPaper = PaperType.BLANK,
            defaultTone = PaperTone.WHITE
        ),
        BookType.POCKET to BookSpec(
            type = BookType.POCKET,
            label = "Catatan Saku",
            pageW = 1.48f,
            pageH = 2.12f,
            coverMarginX = 0.05f,
            coverMarginY = 0.05f,
            coverThickness = 0.03f,
            totalStackThickness = 0.14f,
            canvasW = 720,
            canvasH = 1032,
            coverColorHex = 0x3d4f3f,
            spineColorHex = 0x2c3a2e,
            accentColorHex = 0xd9a05b,
            defaultPaper = PaperType.DOT,
            defaultTone = PaperTone.CREAM
        )
    )

    val UNITS_PER_METER: Float = BOOK_SPECS.getValue(BookType.LEATHER).pageH / LEATHER_JOURNAL_REAL_HEIGHT_M
    fun m(meters: Float): Float = meters * UNITS_PER_METER

    object CameraBounds {
        const val MIN_DISTANCE = 1.35f
        const val MAX_DISTANCE = 13.5f
        const val MAX_STANDING_HEIGHT_M = 1.75f
        const val MIN_POLAR_ANGLE = 0.03f
        val MAX_POLAR_ANGLE = (89.1f * PI.toFloat() / 180f)
        const val PAN_MARGIN = 0.92f
        const val BASE_FOV = 36f
        const val MAX_WIDE_FOV = 52f
        const val MAX_PORTRAIT_FOV = 60f
        val DEFAULT_CAM_POS = Vec3(0f, 5.65f, 2.85f)
        val DEFAULT_CAM_TARGET = Vec3(0f, 0.12f, -0.16f)
        val DEFAULT_CAM_DIST: Float = DEFAULT_CAM_POS.distanceTo(DEFAULT_CAM_TARGET)
    }

    object RoomDims {
        val floorY = m(-0.75f)
        val ceilingY = m(1.9f)
        val leftWallX = m(-1.65f)
        val rightWallX = m(1.65f)
        val frontWallZ = m(-0.35f)
        val rearWallZ = m(2.65f)
        val deskW = m(1.2f)
        val deskD = m(0.6f)
        val deskThickness = m(0.028f)
        val winHalfW = m(0.5f)
        const val winMinY = 0f
        val winMaxY = m(1.3f)
        val ventMinY = m(1.37f)
        val ventMaxY = m(1.73f)
        val ventHeight = m(0.36f)
        const val ventSlatCount = 4
    }

    data class StrokeDynamics(val radius: Float, val opacity: Float)

    fun computeStrokeDynamics(
        baseSize: Float,
        grade: PencilGrade,
        velocityPxPerMs: Float,
        pressure: Float = 0.55f
    ): StrokeDynamics {
        val clampedVel = velocityPxPerMs.coerceIn(0f, 3.5f)
        val speedNorm = clampedVel / 3.5f
        val clampedPressure = if (pressure > 0f) pressure.coerceIn(0.15f, 1.0f) else 0.55f
        val pressureScale = 0.65f + clampedPressure * 0.7f
        val velocityWidthScale = 1.08f - speedNorm * 0.28f
        val velocityAlphaScale = 1.1f - speedNorm * 0.38f
        val radius = max(0.6f, baseSize * grade.widthMultiplier * pressureScale * velocityWidthScale * 0.5f)
        val opacity = (grade.opacity * pressureScale * velocityAlphaScale).coerceIn(0.08f, 0.98f)
        return StrokeDynamics(radius, opacity)
    }

    data class PageFlipDeformation(val angle: Float, val archY: Float)

    fun computePageFlipDeformation(u: Float, v: Float, progress: Float): PageFlipDeformation {
        val p = progress.coerceIn(0f, 1f)
        val eased = if (p < 0.5f) 2f * p * p else 1f - (-2f * p + 2f).pow(2) / 2f
        val angle = eased * PI.toFloat()
        val midCurve = sin(p * PI.toFloat())
        val archAlongX = sin(u * PI.toFloat())
        val cornerCurl = u * u * (1f - v) * 0.06f
        val archY = midCurve * (archAlongX * 0.2f + cornerCurl)
        return PageFlipDeformation(angle, archY)
    }

    data class StackThicknesses(val leftThickness: Float, val rightThickness: Float)

    fun computeStackThicknesses(spreadIndex: Int, totalSpreads: Int, totalThickness: Float): StackThicknesses {
        val clamped = spreadIndex.coerceIn(0, totalSpreads - 1)
        val ratio = if (totalSpreads <= 1) 0.5f else (clamped + 0.5f) / totalSpreads.toFloat()
        val minThickness = max(0.012f, totalThickness * 0.08f)
        val usable = max(0.01f, totalThickness - minThickness * 2f)
        return StackThicknesses(
            leftThickness = minThickness + usable * ratio,
            rightThickness = minThickness + usable * (1f - ratio)
        )
    }

    fun canWriteToBook(isOpen: Boolean, openFactor: Float, isFlipping: Boolean, tool: ToolType): Boolean {
        return isOpen && openFactor >= 0.96f && !isFlipping && tool != ToolType.CAMERA
    }

    data class PageNavigationResult(val nextSpread: Int, val nextSinglePage: Int, val needsLeafFlip: Boolean)

    fun resolvePageNavigation(
        pageMode: PageMode,
        spreadIndex: Int,
        singlePageIndex: Int,
        dir: Int,
        totalSpreads: Int = TOTAL_SPREADS
    ): PageNavigationResult? {
        val totalPages = totalSpreads * 2
        if (pageMode == PageMode.SINGLE) {
            val nextSingle = singlePageIndex + dir
            if (nextSingle < 0 || nextSingle >= totalPages) return null
            val nextSpread = nextSingle / 2
            return PageNavigationResult(nextSpread, nextSingle, nextSpread != spreadIndex)
        }
        val nextSpread = spreadIndex + dir
        if (nextSpread < 0 || nextSpread >= totalSpreads) return null
        return PageNavigationResult(nextSpread, nextSpread * 2, true)
    }

    fun resolveSpreadPageToClear(
        pageMode: PageMode,
        spreadIndex: Int,
        singlePageIndex: Int,
        lastActivePageIdx: Int,
        leftHasContent: Boolean,
        rightHasContent: Boolean,
        leftLastEditedAt: Long = 0L,
        rightLastEditedAt: Long = 0L
    ): Int {
        if (pageMode == PageMode.SINGLE) return singlePageIndex
        val leftIdx = spreadIndex * 2
        val rightIdx = spreadIndex * 2 + 1
        if (leftHasContent && !rightHasContent) return leftIdx
        if (rightHasContent && !leftHasContent) return rightIdx
        if (lastActivePageIdx == leftIdx && leftHasContent) return leftIdx
        if (lastActivePageIdx == rightIdx && rightHasContent) return rightIdx
        if (leftLastEditedAt > rightLastEditedAt) return leftIdx
        if (rightLastEditedAt > leftLastEditedAt) return rightIdx
        if (lastActivePageIdx == leftIdx) return leftIdx
        if (lastActivePageIdx == rightIdx) return rightIdx
        return rightIdx
    }

    fun isTopBoundBook(bookType: BookType): Boolean = bookType == BookType.SKETCHBOOK

    fun computeSinglePageCenterX(singlePageIndex: Int, pageW: Float, spineGap: Float): Float {
        val isLeft = singlePageIndex % 2 == 0
        val offset = pageW * 0.5f + spineGap * 0.5f
        return if (isLeft) -offset else offset
    }

    fun computeClosedBookCenterX(bookType: BookType): Float {
        if (isTopBoundBook(bookType)) return 0f
        val spec = BOOK_SPECS.getValue(bookType)
        val spineGap = if (bookType == BookType.SPIRAL) 0.09f else 0.04f
        val coverW = spec.pageW + spec.coverMarginX
        val spineOverhang = when (bookType) {
            BookType.SPIRAL -> 0.09f
            BookType.LEATHER -> 0.12f
            else -> 0.065f
        }
        val leftEdge = spineGap * 0.5f - spineOverhang
        val rightEdge = spineGap * 0.5f + coverW
        return (leftEdge + rightEdge) * 0.5f
    }

    data class CameraFraming(val pos: Vec3, val target: Vec3, val dist: Float)

    fun computeClosedBookFraming(
        bookType: BookType,
        fovDeg: Float,
        aspect: Float,
        bookRootZ: Float = 0.05f
    ): CameraFraming {
        val spec = BOOK_SPECS.getValue(bookType)
        val topBound = isTopBoundBook(bookType)
        val spineGap = if (bookType == BookType.SPIRAL || topBound) 0.09f else 0.04f
        val coverW = if (topBound) spec.pageW + spec.coverMarginX * 2f else spec.pageW + spec.coverMarginX
        val coverH = if (topBound) spec.pageH + spec.coverMarginY else spec.pageH + spec.coverMarginY * 2f
        val centerX = computeClosedBookCenterX(bookType)
        val closedHeight = spec.coverThickness * 2f + spec.totalStackThickness + 0.006f
        val centerY = closedHeight * 0.5f + 0.02f
        val closedMidZ = if (topBound) bookRootZ + spineGap * 0.5f + coverH * 0.5f else bookRootZ
        val centerZ = closedMidZ - coverH * (if (topBound) 0.14f else 0.12f)
        val tanHalfV = tan((fovDeg * 0.5f * PI.toFloat()) / 180f)
        val safeAspect = max(0.35f, aspect)
        val distV = (coverH * if (topBound) 0.84f else 0.78f) / tanHalfV
        val distH = (coverW * 0.78f) / (tanHalfV * safeAspect)
        val dist = max(distV, max(distH, 3.8f))
        val target = Vec3(centerX, centerY, centerZ)
        val pos = Vec3(centerX, centerY + dist * 0.88f, centerZ + dist * 0.44f)
        return CameraFraming(pos, target, pos.distanceTo(target))
    }

    /**
     * Exact port of GitHub getCurrentModeFraming() (index.html lines 5086-5128).
     */
    fun computeBookModeFraming(
        isOpen: Boolean,
        pageMode: PageMode,
        singlePageIndex: Int,
        bookType: BookType,
        fovDeg: Float,
        aspect: Float,
        bookRootZ: Float = 0.05f
    ): CameraFraming {
        if (!isOpen) {
            return computeClosedBookFraming(bookType, fovDeg, aspect, bookRootZ)
        }
        val spec = BOOK_SPECS.getValue(bookType)
        val topBound = isTopBoundBook(bookType)
        val spineGap = if (bookType == BookType.SPIRAL || topBound) 0.09f else 0.04f
        val safeAspect = max(0.35f, aspect)
        val tanHalfV = tan((fovDeg * 0.5f * PI.toFloat()) / 180f)

        return if (topBound && pageMode == PageMode.SINGLE) {
            val isTop = (singlePageIndex % 2) == 0
            val pageMidZ = bookRootZ + if (isTop) -(spec.pageH * 0.5f + spineGap * 0.5f) else (spec.pageH * 0.5f + spineGap * 0.5f)
            val distV = (spec.pageH * 0.80f) / tanHalfV
            val distH = (spec.pageW * 0.72f) / (tanHalfV * safeAspect)
            val dist = max(distV, max(distH, 4.2f))
            val tz = pageMidZ - spec.pageH * 0.08f
            val target = Vec3(0f, 0.14f, tz)
            val pos = Vec3(0f, dist * 0.88f, tz + dist * 0.44f)
            CameraFraming(pos, target, pos.distanceTo(target))
        } else if (pageMode == PageMode.SINGLE) {
            val cx = computeSinglePageCenterX(singlePageIndex, spec.pageW, spineGap)
            val distV = (spec.pageH * 0.65f) / tanHalfV
            val distH = (spec.pageW * 0.60f) / (tanHalfV * safeAspect)
            val dist = max(distV, max(distH, 3.6f))
            val tz = -0.14f
            val target = Vec3(cx, 0.14f, tz)
            val pos = Vec3(cx, dist * 0.88f, tz + dist * 0.44f)
            CameraFraming(pos, target, pos.distanceTo(target))
        } else {
            CameraFraming(
                CameraBounds.DEFAULT_CAM_POS,
                CameraBounds.DEFAULT_CAM_TARGET,
                CameraBounds.DEFAULT_CAM_DIST
            )
        }
    }

    data class CameraGesturePermissions(
        val allowPan: Boolean,
        val allowZoom: Boolean,
        val allowRotate: Boolean
    )

    fun getCameraGesturePermissions(cameraZoomedIn: Boolean): CameraGesturePermissions =
        CameraGesturePermissions(
            allowPan = cameraZoomedIn,
            allowZoom = cameraZoomedIn,
            allowRotate = true
        )

    data class CoverTextureSize(val w: Int, val h: Int, val coverW: Float, val coverH: Float)

    fun computeCoverTextureSize(bookType: BookType, maxDim: Int = 1024): CoverTextureSize {
        val spec = BOOK_SPECS.getValue(bookType)
        val topBound = isTopBoundBook(bookType)
        val coverW = if (topBound) spec.pageW + spec.coverMarginX * 2f else spec.pageW + spec.coverMarginX
        val coverH = if (topBound) spec.pageH + spec.coverMarginY else spec.pageH + spec.coverMarginY * 2f
        val aspect = coverW / coverH
        val w = if (aspect >= 1f) maxDim else (maxDim * aspect).roundToInt()
        val h = if (aspect >= 1f) (maxDim / aspect).roundToInt() else maxDim
        return CoverTextureSize(w, h, coverW, coverH)
    }

    data class PanBounds(val minX: Float, val maxX: Float, val minZ: Float, val maxZ: Float, val zoomFraction: Float)

    fun computeBookPanBounds(
        pageMode: PageMode,
        singlePageIndex: Int,
        isOpen: Boolean,
        bookType: BookType,
        baseTarget: Vec3,
        baseDist: Float,
        currentDist: Float,
        minDist: Float,
        bookRootZ: Float = 0.05f,
        keepZoomBounds: Boolean = false
    ): PanBounds {
        val spec = BOOK_SPECS.getValue(bookType)
        val topBound = isTopBoundBook(bookType)
        val spineGap = if (bookType == BookType.SPIRAL || topBound) 0.09f else 0.04f
        val openHalfW = spec.pageW + spec.coverMarginX + spineGap * 0.5f
        val openHalfH = spec.pageH * 0.5f + spec.coverMarginY
        val margin = 0.92f
        val fullMinX: Float
        val fullMaxX: Float
        var fullMinZ = bookRootZ - openHalfH - margin
        var fullMaxZ = bookRootZ + openHalfH + margin

        if (topBound) {
            val coverW = spec.pageW + spec.coverMarginX * 2f
            val coverH = spec.pageH + spec.coverMarginY
            fullMinX = -coverW * 0.5f - margin
            fullMaxX = coverW * 0.5f + margin
            if (!isOpen) {
                fullMinZ = bookRootZ - 0.18f - margin
                fullMaxZ = bookRootZ + spineGap * 0.5f + coverH + margin
            } else if (pageMode == PageMode.SINGLE) {
                val isTop = singlePageIndex % 2 == 0
                val cz = bookRootZ + if (isTop) -(spec.pageH * 0.5f + spineGap * 0.5f) else (spec.pageH * 0.5f + spineGap * 0.5f)
                fullMinZ = cz - spec.pageH * 0.56f - margin
                fullMaxZ = cz + spec.pageH * 0.56f + margin
            } else {
                fullMinZ = bookRootZ - (spec.pageH + spec.coverMarginY + spineGap * 0.5f) - margin
                fullMaxZ = bookRootZ + (spec.pageH + spec.coverMarginY + spineGap * 0.5f) + margin
            }
        } else if (!isOpen) {
            val cx = computeClosedBookCenterX(bookType)
            val coverHalfW = (spec.pageW + spec.coverMarginX) * 0.5f + 0.06f
            fullMinX = cx - coverHalfW - margin
            fullMaxX = cx + coverHalfW + margin
        } else if (pageMode == PageMode.SINGLE) {
            val cx = computeSinglePageCenterX(singlePageIndex, spec.pageW, spineGap)
            fullMinX = cx - spec.pageW * 0.56f - margin
            fullMaxX = cx + spec.pageW * 0.56f + margin
        } else {
            fullMinX = -openHalfW - margin
            fullMaxX = openHalfW + margin
        }

        val threshold = 0.14f
        val rawFrac = if (currentDist >= baseDist - threshold) 0f else (baseDist - currentDist) / max(0.5f, baseDist - minDist)
        val clampedFrac = rawFrac.coerceIn(0f, 1f)
        val zoomFraction = when {
            keepZoomBounds -> 1f
            clampedFrac == 0f -> 0f
            else -> min(1f, clampedFrac.pow(0.55f) * 1.15f)
        }
        val rawMinX = baseTarget.x + (fullMinX - baseTarget.x) * zoomFraction
        val rawMaxX = baseTarget.x + (fullMaxX - baseTarget.x) * zoomFraction
        val rawMinZ = baseTarget.z + (fullMinZ - baseTarget.z) * zoomFraction
        val rawMaxZ = baseTarget.z + (fullMaxZ - baseTarget.z) * zoomFraction
        return PanBounds(
            minX = min(rawMinX, rawMaxX),
            maxX = max(rawMinX, rawMaxX),
            minZ = min(rawMinZ, rawMaxZ),
            maxZ = max(rawMinZ, rawMaxZ),
            zoomFraction = zoomFraction
        )
    }

    data class ClampedTarget(val pos: Vec3, val target: Vec3, val clamped: Boolean)

    fun clampCameraPanTarget(pos: Vec3, target: Vec3, baseTargetY: Float, bounds: PanBounds): ClampedTarget {
        val x = target.x.coerceIn(bounds.minX, bounds.maxX)
        val y = baseTargetY
        val z = target.z.coerceIn(bounds.minZ, bounds.maxZ)
        val dx = x - target.x
        val dy = y - target.y
        val dz = z - target.z
        val clamped = dx != 0f || dy != 0f || dz != 0f
        return ClampedTarget(
            pos = if (clamped) Vec3(pos.x + dx, pos.y + dy, pos.z + dz) else pos,
            target = Vec3(x, y, z),
            clamped = clamped
        )
    }

    fun isDoubleTapGesture(
        prevX: Float, prevY: Float, prevTime: Long,
        currX: Float, currY: Float, currTime: Long,
        maxIntervalMs: Long = 320L, maxDistPx: Float = 48f
    ): Boolean {
        val dt = currTime - prevTime
        if (dt < 0L || dt > maxIntervalMs) return false
        return hypot(currX - prevX, currY - prevY) <= maxDistPx
    }

    fun computeDoubleTapZoomTarget(
        hitPoint: Vec3, camPos: Vec3, camTarget: Vec3, baseDist: Float, minDist: Float, bounds: PanBounds
    ): CameraFraming {
        val dir = (camPos - camTarget).normalized()
        val zoomDist = max(minDist + 0.25f, min(baseDist * 0.5f, baseDist - 1.8f))
        val tx = hitPoint.x.coerceIn(bounds.minX, bounds.maxX)
        val ty = camTarget.y
        val tz = hitPoint.z.coerceIn(bounds.minZ, bounds.maxZ)
        val target = Vec3(tx, ty, tz)
        return CameraFraming(target + dir * zoomDist, target, zoomDist)
    }

    fun wrapAngleRad(rad: Float): Float {
        var a = rad
        val twoPi = (PI * 2.0).toFloat()
        val pi = PI.toFloat()
        while (a > pi) a -= twoPi
        while (a < -pi) a += twoPi
        return a
    }

    data class TwoFingerDelta(
        val prevMidX: Float, val prevMidY: Float,
        val currMidX: Float, val currMidY: Float,
        val prevDist: Float, val currDist: Float,
        val zoomScale: Float,
        val currAngleRad: Float, val deltaAngleRad: Float,
        val rotateUnlocked: Boolean, val rotateActive: Boolean
    )

    fun computeTwoFingerMapGestureDelta(
        px0: Float, py0: Float, px1: Float, py1: Float,
        cx0: Float, cy0: Float, cx1: Float, cy1: Float,
        startAngleRad: Float, prevAngleRad: Float, rotateUnlocked: Boolean,
        rotateThresholdRad: Float = 0.18f, rotateGain: Float = 0.85f
    ): TwoFingerDelta {
        val prevMidX = (px0 + px1) * 0.5f
        val prevMidY = (py0 + py1) * 0.5f
        val currMidX = (cx0 + cx1) * 0.5f
        val currMidY = (cy0 + cy1) * 0.5f
        val prevDist = max(8f, hypot(px1 - px0, py1 - py0))
        val currDist = max(8f, hypot(cx1 - cx0, cy1 - cy0))
        val zoomScale = prevDist / currDist
        val currAngleRad = atan2(cy1 - cy0, cx1 - cx0)
        val totalTwist = abs(wrapAngleRad(currAngleRad - startAngleRad))
        val unlocked = rotateUnlocked || totalTwist >= rotateThresholdRad
        val deltaAngleRad = if (unlocked) wrapAngleRad(currAngleRad - prevAngleRad) * rotateGain else 0f
        return TwoFingerDelta(
            prevMidX, prevMidY, currMidX, currMidY, prevDist, currDist,
            zoomScale, currAngleRad, deltaAngleRad, unlocked, unlocked && abs(deltaAngleRad) > 1e-5f
        )
    }

    fun applyAnchorScaleXZ(pos: Vec3, target: Vec3, anchor: Vec3, ratio: Float, planeY: Float): Pair<Vec3, Vec3> {
        return Pair(
            Vec3(anchor.x + (pos.x - anchor.x) * ratio, planeY + (pos.y - planeY) * ratio, anchor.z + (pos.z - anchor.z) * ratio),
            Vec3(anchor.x + (target.x - anchor.x) * ratio, planeY, anchor.z + (target.z - anchor.z) * ratio)
        )
    }

    fun applyAnchorRotateY(pos: Vec3, target: Vec3, anchor: Vec3, angleRad: Float): Pair<Vec3, Vec3> {
        val c = cos(angleRad)
        val s = sin(angleRad)
        val pdx = pos.x - anchor.x
        val pdz = pos.z - anchor.z
        val tdx = target.x - anchor.x
        val tdz = target.z - anchor.z
        return Pair(
            Vec3(anchor.x + pdx * c - pdz * s, pos.y, anchor.z + pdx * s + pdz * c),
            Vec3(anchor.x + tdx * c - tdz * s, target.y, anchor.z + tdx * s + tdz * c)
        )
    }

    fun applyTwoFingerTiltOrbit(pos: Vec3, target: Vec3, deltaPolarRad: Float, minPolarRad: Float, maxPolarRad: Float): Vec3 {
        val o = pos - target
        val radius = o.length()
        if (radius < 1e-5f) return pos
        val currPolar = acos((o.y / radius).coerceIn(-1f, 1f))
        val nextPolar = (currPolar + deltaPolarRad).coerceIn(minPolarRad, maxPolarRad)
        val horiz = hypot(o.x, o.z)
        val sinNext = sin(nextPolar)
        val cosNext = cos(nextPolar)
        if (horiz < 1e-5f) return Vec3(target.x, target.y + radius * cosNext, target.z + radius * sinNext)
        val scaleXZ = radius * sinNext / horiz
        return Vec3(target.x + o.x * scaleXZ, target.y + radius * cosNext, target.z + o.z * scaleXZ)
    }

    fun classifyTwoFingerMoveMode(
        currentMode: String,
        startDxSpan: Float, startDySpan: Float,
        startDist: Float, currDist: Float,
        totalMidDx: Float, totalMidDy: Float,
        totalTwistRad: Float
    ): String {
        if (currentMode != "pending") return currentMode
        val moveDist = hypot(totalMidDx, totalMidDy)
        val distChange = abs(currDist - startDist)
        if (moveDist < 8f && distChange < 10f && totalTwistRad < 0.09f) return "pending"
        val sideBySide = abs(startDxSpan) >= abs(startDySpan) * 1.05f
        val straightVertical = abs(totalMidDy) > abs(totalMidDx) * 1.45f && abs(totalMidDy) >= 8f
        val lowPinchAndTwist = distChange < 24f && totalTwistRad < 0.22f
        return if (sideBySide && straightVertical && lowPinchAndTwist) "tilt" else "pan"
    }

    fun clampGroundPanStep(shiftX: Float, shiftZ: Float, cameraDist: Float): Vec2 {
        val maxStep = max(0.25f, cameraDist * 0.45f)
        val mag = hypot(shiftX, shiftZ)
        if (mag <= maxStep) return Vec2(shiftX, shiftZ)
        val s = maxStep / mag
        return Vec2(shiftX * s, shiftZ * s)
    }

    data class PinchGuard(val blockNewStroke: Boolean, val abortActiveStroke: Boolean, val revertInitialMark: Boolean)
    fun evaluateTouchPinchGuard(activeTouchCount: Int, strokeElapsedMs: Long): PinchGuard {
        val multi = activeTouchCount >= 2
        return PinchGuard(multi, multi, multi && strokeElapsedMs <= 420L)
    }

    fun computeStandingPovMaxDistance(polarAngleRad: Float, targetY: Float): Float {
        val maxY = RoomDims.floorY + CameraBounds.MAX_STANDING_HEIGHT_M * UNITS_PER_METER
        val maxDeltaY = max(0.1f, maxY - targetY)
        val cosPolar = max(0.01f, cos(max(0f, polarAngleRad)))
        return min(CameraBounds.MAX_DISTANCE, maxDeltaY / cosPolar)
    }

    fun computeEffectiveStandingMaxDistance(polarAngleRad: Float, targetY: Float, baseDist: Float): Float {
        val standingMax = computeStandingPovMaxDistance(polarAngleRad, targetY)
        return max(standingMax, baseDist + 0.12f)
    }

    fun computeAdaptiveStandingFov(
        currentDist: Float,
        baseDist: Float,
        effectiveMaxDist: Float,
        baseFov: Float = CameraBounds.BASE_FOV,
        maxWideFov: Float = max(baseFov, CameraBounds.MAX_WIDE_FOV)
    ): Float {
        val span = effectiveMaxDist - baseDist
        if (span <= 1e-4f || currentDist <= baseDist) return baseFov
        val t = ((currentDist - baseDist) / span).coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        return baseFov + (maxWideFov - baseFov) * smooth
    }

    fun computePerspectiveLockedToolDir(baseDir: Vec3, tipPos: Vec3, camPos: Vec3, camTarget: Vec3, camUp: Vec3): Vec3 {
        val f = (camTarget - camPos).normalized()
        var r = f.cross(camUp)
        val rLen = r.length()
        r = if (rLen < 1e-5f) Vec3(1f, 0f, 0f) else r * (1f / rLen)
        val u = r.cross(f)
        val ray = tipPos - camPos
        val depth = ray.dot(f)
        if (depth <= 1e-4f) return baseDir
        val vr = baseDir.dot(r)
        val vu = baseDir.dot(u)
        val vf = baseDir.dot(f)
        val px = ray.dot(r)
        val vrLocked = vr + vf * (px / depth)
        return (r * vrLocked + u * vu + f * vf).normalized()
    }

    fun computeJoinedCasementAngles(openFactor: Float, maxSwingRad: Float = PI.toFloat() * 0.75f): Pair<Float, Float> {
        val clamped = openFactor.coerceIn(0f, 1f)
        val eased = clamped * clamped * (3f - 2f * clamped)
        val angle = eased * maxSwingRad
        return Pair(angle, if (angle == 0f) 0f else -angle)
    }

    data class TimeOfDayLightingConfig(
        val mode: TimeOfDay,
        val bgHex: Int,
        val fogHex: Int,
        val fogDensity: Float,
        val hemiSkyHex: Int,
        val hemiGroundHex: Int,
        val hemiIntensity: Float,
        val keyHex: Int,
        val keyIntensity: Float,
        val rimHex: Int,
        val rimIntensity: Float,
        val lampPoolHex: Int,
        val lampPoolIntensity: Float,
        val grassTintHex: Int,
        val moonVisible: Boolean,
        val cleanNightPaper: Boolean,
        val exposure: Float
    )

    fun getTimeOfDayLightingConfig(mode: TimeOfDay): TimeOfDayLightingConfig = if (mode == TimeOfDay.NIGHT) {
        TimeOfDayLightingConfig(
            mode = TimeOfDay.NIGHT,
            bgHex = 0x0b1220,
            fogHex = 0x0b1220,
            fogDensity = 0.005f,
            hemiSkyHex = 0x738bb8,
            hemiGroundHex = 0x262220,
            hemiIntensity = 0.46f,
            keyHex = 0xe6efff,
            keyIntensity = 0.88f,
            rimHex = 0x7c93bf,
            rimIntensity = 0.34f,
            lampPoolHex = 0xfff3de,
            lampPoolIntensity = 1.65f,
            grassTintHex = 0x3a4d3f,
            moonVisible = true,
            cleanNightPaper = true,
            exposure = 1.04f
        )
    } else {
        TimeOfDayLightingConfig(
            mode = TimeOfDay.DAY,
            bgHex = 0xcfe4f5,
            fogHex = 0xd7e9f5,
            fogDensity = 0.004f,
            hemiSkyHex = 0xdbeafe,
            hemiGroundHex = 0x3f281a,
            hemiIntensity = 0.62f,
            keyHex = 0xfff0d4,
            keyIntensity = 2.15f,
            rimHex = 0xffd2a4,
            rimIntensity = 0.45f,
            lampPoolHex = 0xffdfb0,
            lampPoolIntensity = 1.35f,
            grassTintHex = 0xffffff,
            moonVisible = false,
            cleanNightPaper = false,
            exposure = 1.08f
        )
    }

    data class FlashlightConfig(
        val spotColorHex: Int,
        val spotIntensity: Float,
        val spotDistance: Float,
        val spotAngleRad: Float,
        val spotPenumbra: Float,
        val spotDecay: Float,
        val divergenceRad: Float,
        val coreIntensity: Float,
        val coreAngleRad: Float,
        val poolIntensity: Float,
        val poolDistance: Float,
        val poolDecay: Float,
        val deskPoolOpacity: Float,
        val beamConeOpacity: Float,
        val innerConeOpacity: Float,
        val bulbEmissiveIntensity: Float,
        val reflectorEmissiveIntensity: Float
    )

    fun getDeskLampFlashlightConfig(mode: TimeOfDay): FlashlightConfig {
        val div = 8.5f * PI.toFloat() / 180f
        val surfaceR = 0.6437f + 3.3f * tan(div)
        val angle = atan2(surfaceR, 3.3f + 0.291f)
        return if (mode == TimeOfDay.NIGHT) {
            FlashlightConfig(
                spotColorHex = 0xfff3d8, spotIntensity = 14.8f, spotDistance = 10.15f,
                spotAngleRad = angle, spotPenumbra = 0.03f, spotDecay = 0.45f, divergenceRad = div,
                coreIntensity = 4.4f, coreAngleRad = angle * 0.56f, poolIntensity = 0.34f,
                poolDistance = 2.0f, poolDecay = 2.0f,
                deskPoolOpacity = 0.37f, beamConeOpacity = 0.068f, innerConeOpacity = 0.16f,
                bulbEmissiveIntensity = 2.5f, reflectorEmissiveIntensity = 0.7f
            )
        } else {
            FlashlightConfig(
                spotColorHex = 0xfff5de, spotIntensity = 12.2f, spotDistance = 10.15f,
                spotAngleRad = angle, spotPenumbra = 0.03f, spotDecay = 0.45f, divergenceRad = div,
                coreIntensity = 3.4f, coreAngleRad = angle * 0.56f, poolIntensity = 0.22f,
                poolDistance = 2.0f, poolDecay = 2.0f,
                deskPoolOpacity = 0.32f, beamConeOpacity = 0.018f, innerConeOpacity = 0.075f,
                bulbEmissiveIntensity = 2.1f, reflectorEmissiveIntensity = 0.52f
            )
        }
    }

    data class DeskLampFK(
        val baseOrigin: Vec3,
        val lampScale: Float,
        val turretHeight: Float,
        val yawRad: Float,
        val lowerArmLength: Float,
        val shoulderPitchRad: Float,
        val upperArmLength: Float,
        val elbowPitchRad: Float,
        val wristPitchRad: Float,
        val wristToMouthOffset: Float,
        val mouthToBulbOffset: Float,
        val mouthRadiusLocal: Float,
        val dirXZ: Vec3,
        val sideAxis: Vec3,
        val localBasePivot: Vec3,
        val localElbowPivot: Vec3,
        val localWristPivot: Vec3,
        val worldMouthCenter: Vec3,
        val worldBulbCenter: Vec3,
        val beamDir: Vec3,
        val mouthRadiusWorld: Float
    )

    fun computeDeskLampForwardKinematics(
        baseOrigin: Vec3 = Vec3(-3.85f, 0.016f, -1.12f),
        lampScale: Float = 0.38f * (BOOK_SPECS.getValue(BookType.LEATHER).pageH / 0.297f) / 1.85f
    ): DeskLampFK {
        val turretHeight = 0.255f
        val yawRad = atan2(0.51f, 0.86f)
        val lowerArmLength = 0.86653f
        val shoulderPitchRad = 23.445f * PI.toFloat() / 180f
        val upperArmLength = 1.55888f
        val elbowPitchRad = -70.099f * PI.toFloat() / 180f
        val wristPitchRad = 75.654f * PI.toFloat() / 180f
        val wristToMouthOffset = 0.42f
        val mouthToBulbOffset = 0.165f
        val mouthRadiusLocal = 0.365f

        val dirXZ = Vec3(cos(yawRad), 0f, sin(yawRad))
        val sideAxis = Vec3(-dirXZ.z, 0f, dirXZ.x)
        fun rotatePitch(angleRad: Float): Vec3 {
            val s = sin(angleRad)
            val c = cos(angleRad)
            return Vec3(-s * dirXZ.x, c, -s * dirXZ.z)
        }
        val a1 = shoulderPitchRad
        val a2 = a1 + elbowPitchRad
        val a3 = a2 + wristPitchRad
        val lowerUp = rotatePitch(a1)
        val upperUp = rotatePitch(a2)
        val headUp = rotatePitch(a3)
        val beamDir = headUp * -1f

        val basePivot = Vec3(0f, turretHeight, 0f)
        val elbowPivot = basePivot + lowerUp * lowerArmLength
        val wristPivot = elbowPivot + upperUp * upperArmLength
        val mouthLocal = wristPivot - headUp * wristToMouthOffset
        val bulbLocal = mouthLocal + headUp * mouthToBulbOffset

        fun toWorld(p: Vec3) = Vec3(
            baseOrigin.x + p.x * lampScale,
            baseOrigin.y + p.y * lampScale,
            baseOrigin.z + p.z * lampScale
        )
        return DeskLampFK(
            baseOrigin, lampScale, turretHeight, yawRad, lowerArmLength, shoulderPitchRad,
            upperArmLength, elbowPitchRad, wristPitchRad, wristToMouthOffset, mouthToBulbOffset,
            mouthRadiusLocal, dirXZ, sideAxis, basePivot, elbowPivot, wristPivot,
            toWorld(mouthLocal), toWorld(bulbLocal), beamDir, mouthRadiusLocal * lampScale
        )
    }

    data class SpotConic(
        val centerX: Float, val centerZ: Float,
        val radiusMinor: Float, val radiusMajor: Float,
        val azimuthRad: Float, val clampedHalfAngleRad: Float,
        val axisHitPoint: Vec3, val farHitPoint: Vec3
    )

    fun computeSpotLightConicSection(apexPos: Vec3, beamDir: Vec3, halfAngleRad: Float, planeY: Float): SpotConic {
        var d = beamDir.normalized()
        if (d.y > -1e-4f) {
            d = Vec3(d.x, -1e-4f, d.z).normalized()
        }
        val cosTilt = (-d.y).coerceIn(1e-4f, 1f)
        val sinTilt = hypot(d.x, d.z)
        val tiltRad = atan2(sinTilt, cosTilt)
        val clampedAngle = halfAngleRad.coerceIn(0.03f, PI.toFloat() * 0.45f - tiltRad)
        val cosCone = cos(clampedAngle)
        val sinCone = sin(clampedAngle)
        val denom = max(1e-5f, cosCone * cosCone - sinTilt * sinTilt)
        val height = max(0.25f, apexPos.y - planeY)
        val ux = if (sinTilt > 1e-6f) d.x / sinTilt else 1f
        val uz = if (sinTilt > 1e-6f) d.z / sinTilt else 0f
        val azimuthRad = if (sinTilt > 1e-6f) atan2(d.z, d.x) else 0f
        val sCenter = height * sinTilt * cosTilt / denom
        val radiusMajor = height * sinCone * cosCone / denom
        val radiusMinor = height * sinCone / sqrt(denom)
        val cx = apexPos.x + ux * sCenter
        val cz = apexPos.z + uz * sCenter
        val tAxis = height / cosTilt
        return SpotConic(
            centerX = cx,
            centerZ = cz,
            radiusMinor = radiusMinor,
            radiusMajor = radiusMajor,
            azimuthRad = azimuthRad,
            clampedHalfAngleRad = clampedAngle,
            axisHitPoint = Vec3(apexPos.x + d.x * tAxis, planeY, apexPos.z + d.z * tAxis),
            farHitPoint = Vec3(cx + ux * radiusMajor, planeY, cz + uz * radiusMajor)
        )
    }

    data class DeskLampSpotRig(
        val coneApexWorld: Vec3,
        val spotTargetWorld: Vec3,
        val spotAngleRad: Float,
        val effectiveMouthRadiusWorld: Float,
        val deskConic: SpotConic,
        val boundedSpotDistance: Float
    )

    fun computeDeskLampConicSpotRig(
        mouthCenterWorld: Vec3,
        beamDirWorld: Vec3,
        mouthRadiusWorld: Float,
        deskY: Float,
        divergenceRad: Float
    ): DeskLampSpotRig {
        val effR = max(0.05f, mouthRadiusWorld * 0.96f)
        val div = divergenceRad.coerceIn(0.04f, 0.4f)
        val a = beamDirWorld.normalized()
        val apexBack = effR / tan(div)
        val apex = mouthCenterWorld - a * apexBack
        val conic = computeSpotLightConicSection(apex, a, div, deskY)
        val maxSlant = conic.farHitPoint.distanceTo(apex)
        val floorAxisDist = (max(0.5f, apex.y) - RoomDims.floorY) / max(0.15f, -a.y)
        val boundedDist = min(maxSlant * 1.2f, max(maxSlant + 0.85f, floorAxisDist * 0.7f))
        return DeskLampSpotRig(apex, conic.axisHitPoint, conic.clampedHalfAngleRad, effR, conic, boundedDist)
    }

    data class RawMeshArrays(
        val positions: FloatArray,
        val normals: FloatArray,
        val uvs: FloatArray,
        val indices: ShortArray
    )

    fun computeCorotBeamConeGeometryData(
        mouthCenter: Vec3,
        mouthAxisDir: Vec3,
        mouthRadius: Float,
        coneApex: Vec3,
        deskY: Float,
        radialSegments: Int = 64
    ): RawMeshArrays {
        val segs = max(12, radialSegments)
        val a = mouthAxisDir.normalized()
        val ref = if (abs(a.z) < 0.9f) Vec3(0f, 0f, 1f) else Vec3(1f, 0f, 0f)
        val u = a.cross(ref).normalized()
        val v = a.cross(u)
        val ringCols = segs + 1
        val vertCount = ringCols * 2
        val positions = FloatArray(vertCount * 3)
        val normals = FloatArray(vertCount * 3)
        val uvs = FloatArray(vertCount * 2)
        val indices = ShortArray(segs * 6)
        for (i in 0..segs) {
            val frac = i.toFloat() / segs
            val theta = frac * PI.toFloat() * 2f
            val c = cos(theta)
            val s = sin(theta)
            val radDir = u * c + v * s
            val top = mouthCenter + radDir * mouthRadius
            val rdx = top.x - coneApex.x
            val rdy = min(-1e-4f, top.y - coneApex.y)
            val rdz = top.z - coneApex.z
            val tHit = (deskY - coneApex.y) / rdy
            val bot = Vec3(coneApex.x + rdx * tHit, deskY, coneApex.z + rdz * tHit)
            val tang = u * -s + v * c
            var n = tang.cross(Vec3(rdx, rdy, rdz)).normalized()
            if (n.dot(radDir) < 0f) n *= -1f

            val topIdx = i
            val botIdx = ringCols + i
            positions[topIdx * 3] = top.x
            positions[topIdx * 3 + 1] = top.y
            positions[topIdx * 3 + 2] = top.z
            normals[topIdx * 3] = n.x
            normals[topIdx * 3 + 1] = n.y
            normals[topIdx * 3 + 2] = n.z
            uvs[topIdx * 2] = frac
            uvs[topIdx * 2 + 1] = 0f

            positions[botIdx * 3] = bot.x
            positions[botIdx * 3 + 1] = bot.y
            positions[botIdx * 3 + 2] = bot.z
            normals[botIdx * 3] = n.x
            normals[botIdx * 3 + 1] = n.y
            normals[botIdx * 3 + 2] = n.z
            uvs[botIdx * 2] = frac
            uvs[botIdx * 2 + 1] = 1f

            if (i < segs) {
                val base = i * 6
                indices[base] = topIdx.toShort()
                indices[base + 1] = (topIdx + 1).toShort()
                indices[base + 2] = botIdx.toShort()
                indices[base + 3] = botIdx.toShort()
                indices[base + 4] = (topIdx + 1).toShort()
                indices[base + 5] = (botIdx + 1).toShort()
            }
        }
        return RawMeshArrays(positions, normals, uvs, indices)
    }

    data class DirtyRect(val minX: Int, val minY: Int, val maxX: Int, val maxY: Int)

    fun mergeDirtyRect(existing: DirtyRect?, x0: Float, y0: Float, x1: Float, y1: Float, pad: Float, maxW: Int, maxH: Int): DirtyRect? {
        val minX = max(0, floor(min(x0, x1) - pad).toInt())
        val minY = max(0, floor(min(y0, y1) - pad).toInt())
        val maxX = min(maxW, ceil(max(x0, x1) + pad).toInt())
        val maxY = min(maxH, ceil(max(y0, y1) + pad).toInt())
        if (maxX <= minX || maxY <= minY) return existing
        if (existing == null) return DirtyRect(minX, minY, maxX, maxY)
        return DirtyRect(
            min(existing.minX, minX),
            min(existing.minY, minY),
            max(existing.maxX, maxX),
            max(existing.maxY, maxY)
        )
    }

    data class RearDoorPanelRect(val x: Float, val y: Float, val width: Float, val height: Float)
    data class RearDoorPanelLayout(
        val handleX: Float,
        val handleY: Float,
        val insetMargin: Float,
        val upperPanels: List<RearDoorPanelRect>,
        val lowerPanels: List<RearDoorPanelRect>
    )

    fun computeRearDoorPanelLayout(leafW: Float, leafH: Float, leafBottomY: Float): RearDoorPanelLayout {
        val sideStileW = m(0.095f)
        val centerMullionW = m(0.058f)
        val topRailH = m(0.125f)
        val bottomRailH = m(0.18f)
        val lockRailH = m(0.16f)
        val panelWidth = (leafW - sideStileW * 2f - centerMullionW) * 0.5f
        val colOffsetX = panelWidth * 0.5f + centerMullionW * 0.5f
        val lockRailCenterY = leafBottomY + leafH * 0.46f
        val lockRailBottomY = lockRailCenterY - lockRailH * 0.5f
        val lockRailTopY = lockRailCenterY + lockRailH * 0.5f
        val lowerPanelBottomY = leafBottomY + bottomRailH
        val lowerPanelHeight = lockRailBottomY - lowerPanelBottomY
        val lowerPanelCenterY = lowerPanelBottomY + lowerPanelHeight * 0.5f
        val upperPanelTopY = leafBottomY + leafH - topRailH
        val upperPanelHeight = upperPanelTopY - lockRailTopY
        val upperPanelCenterY = lockRailTopY + upperPanelHeight * 0.5f
        val insetMargin = m(0.018f)
        val handleX = -leafW * 0.5f + sideStileW * 0.5f
        val handleY = lockRailCenterY
        return RearDoorPanelLayout(
            handleX = handleX,
            handleY = handleY,
            insetMargin = insetMargin,
            upperPanels = listOf(
                RearDoorPanelRect(-colOffsetX, upperPanelCenterY, panelWidth, upperPanelHeight),
                RearDoorPanelRect(colOffsetX, upperPanelCenterY, panelWidth, upperPanelHeight)
            ),
            lowerPanels = listOf(
                RearDoorPanelRect(-colOffsetX, lowerPanelCenterY, panelWidth, lowerPanelHeight),
                RearDoorPanelRect(colOffsetX, lowerPanelCenterY, panelWidth, lowerPanelHeight)
            )
        )
    }
}
