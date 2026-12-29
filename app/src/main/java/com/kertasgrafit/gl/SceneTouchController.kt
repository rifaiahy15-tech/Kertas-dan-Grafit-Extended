package com.kertasgrafit.gl

import android.os.SystemClock
import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.engine.PageBuffer
import com.kertasgrafit.engine.StrokeSegment
import com.kertasgrafit.engine.Vec2
import com.kertasgrafit.engine.Vec3
import com.kertasgrafit.model.PageMode
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.ToolType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class TouchSample(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val timeMs: Long
)

data class PointerInfo(val id: Int, val x: Float, val y: Float, val pressure: Float)

sealed interface TouchPacket {
    data class Down(val pointerId: Int, val x: Float, val y: Float, val pressure: Float, val timeMs: Long, val allPointers: List<PointerInfo>) : TouchPacket
    data class Move(val primaryId: Int, val samples: List<TouchSample>, val allPointers: List<PointerInfo>) : TouchPacket
    data class Up(val pointerId: Int, val x: Float, val y: Float, val timeMs: Long, val allPointers: List<PointerInfo>) : TouchPacket
    data object Cancel : TouchPacket
}

class SceneTouchController(
    private val host: TouchHost
) {
    interface TouchHost {
        val viewW: Float
        val viewH: Float
        val invViewProj: FloatArray
        val camPos: Vec3
        val camTarget: Vec3
        val baseTarget: Vec3
        val baseDist: Float
        val cameraZoomedIn: Boolean
        val tool: ToolType
        val pageMode: PageMode
        val spreadIndex: Int
        val singlePageIndex: Int
        val isOpen: Boolean
        val openFactor: Float
        val isFlipping: Boolean
        val bookParts: BookParts?
        val roomRoot: GlNode
        val bookRoot: GlNode
        val pencilGrade: PencilGrade
        val pencilColorArgb: Int
        val brushSize: Float

        fun activePageBuffer(isLeftSide: Boolean): PageBuffer?
        fun markPageEdited(pageIdx: Int)
        fun onPencilTouchSound()
        fun onStrokeVelocity(v: Float)
        fun onStopStrokeSound()
        fun onUpdateHandTool(worldPos: Vec3?, isWriting: Boolean)
        fun onRoomObjectTap(tag: String)
        fun onApplyCameraPosTarget(newPos: Vec3, newTarget: Vec3)
        fun onAnimateCameraTo(newPos: Vec3, newTarget: Vec3)
        fun onSetCameraZoomedIn(zoomed: Boolean)
        fun onResetCamera()
        fun onDoubleTapBookCheck(): Boolean
        fun onPageModified()
    }

    private var strokePointerId = -1
    private var activeStrokePage: PageBuffer? = null
    private var activeIsLeft = true
    private var strokeStartMs = 0L
    private var lastDrawPx = 0f
    private var lastDrawPy = 0f
    private var lastCtrlX = 0f
    private var lastCtrlY = 0f
    private var lastSampleMs = 0L
    private var hadFirstMove = false

    private var orbitPointerId = -1
    private var orbitDownX = 0f
    private var orbitDownY = 0f
    private var orbitDownMs = 0L
    private var orbitPrevX = 0f
    private var orbitPrevY = 0f
    private var orbitMovedPx = 0f

    private var lastTapX = -1000f
    private var lastTapY = -1000f
    private var lastTapMs = 0L

    private var twoFingerActive = false
    private var tfStartDist = 1f
    private var tfStartDx = 0f
    private var tfStartDy = 0f
    private var tfStartMidX = 0f
    private var tfStartMidY = 0f
    private var tfStartAngle = 0f
    private var tfPrevAngle = 0f
    private var tfPrevP0 = Vec2(0f, 0f)
    private var tfPrevP1 = Vec2(0f, 0f)
    private var tfRotateUnlocked = false
    private var tfMoveMode = "pending"

    fun handlePacket(packet: TouchPacket) {
        when (packet) {
            is TouchPacket.Down -> onDown(packet)
            is TouchPacket.Move -> onMove(packet)
            is TouchPacket.Up -> onUp(packet)
            TouchPacket.Cancel -> abortAll()
        }
    }

    fun isInteracting(): Boolean = strokePointerId != -1 || orbitPointerId != -1 || twoFingerActive

    private fun onDown(p: TouchPacket.Down) {
        val count = p.allPointers.size
        if (count >= 2) {
            val guard = BookMath.evaluateTouchPinchGuard(count, p.timeMs - strokeStartMs)
            if (guard.abortActiveStroke && activeStrokePage != null) {
                if (guard.revertInitialMark) activeStrokePage?.undo() else activeStrokePage?.commitUndo()
                activeStrokePage = null
                strokePointerId = -1
                host.onStopStrokeSound()
                host.onUpdateHandTool(null, false)
            }
            orbitPointerId = -1
            startTwoFinger(p.allPointers[0], p.allPointers[1])
            return
        }

        val writable = BookMath.canWriteToBook(host.isOpen, host.openFactor, host.isFlipping, host.tool)
        if (writable) {
            val hit = raycastWritablePage(p.x, p.y)
            if (hit != null) {
                val isLeft = hit.node === host.bookParts?.leftPageNode
                val pb = host.activePageBuffer(isLeft)
                val uv = hit.uv
                if (pb != null && uv != null) {
                    strokePointerId = p.pointerId
                    activeStrokePage = pb
                    activeIsLeft = isLeft
                    strokeStartMs = p.timeMs
                    lastSampleMs = p.timeMs
                    hadFirstMove = false
                    pb.pushUndo()
                    host.markPageEdited(pb.pageIndex)

                    val px = uv.x * pb.w
                    val py = uv.y * pb.h
                    lastDrawPx = px; lastDrawPy = py
                    lastCtrlX = px; lastCtrlY = py
                    if (host.tool == ToolType.ERASER) {
                        pb.eraseSegment(px, py, px + 0.01f, py + 0.01f, host.brushSize, 0f)
                    } else {
                        pb.drawGraphiteSegment(px, py, px + 0.01f, py + 0.01f, host.pencilColorArgb, host.brushSize, host.pencilGrade, 0.25f, p.pressure)
                    }
                    host.onPageModified()
                    host.onPencilTouchSound()
                    host.onUpdateHandTool(hit.worldPoint, true)
                    return
                }
            }
        }

        // Start 1-finger camera orbit / tap detection
        orbitPointerId = p.pointerId
        orbitDownX = p.x; orbitDownY = p.y
        orbitPrevX = p.x; orbitPrevY = p.y
        orbitDownMs = p.timeMs
        orbitMovedPx = 0f
    }

    private fun onMove(p: TouchPacket.Move) {
        if (p.allPointers.size >= 2) {
            if (!twoFingerActive) startTwoFinger(p.allPointers[0], p.allPointers[1])
            stepTwoFinger(p.allPointers[0], p.allPointers[1])
            return
        }
        if (twoFingerActive) return

        val activePb = activeStrokePage
        if (activePb != null && p.primaryId == strokePointerId) {
            val segments = ArrayList<StrokeSegment>(p.samples.size)
            var lastWorld: Vec3? = null
            var lastVel = 0f
            for (sample in p.samples) {
                val hit = raycastWritablePage(sample.x, sample.y, preferredNode = if (activeIsLeft) host.bookParts?.leftPageNode else host.bookParts?.rightPageNode)
                    ?: continue
                val uv = hit.uv ?: continue
                val px = uv.x * activePb.w
                val py = uv.y * activePb.h
                val dist = hypot(px - lastCtrlX, py - lastCtrlY)
                if (dist < 0.7f) continue
                val dtMs = max(1L, sample.timeMs - lastSampleMs).toFloat()
                val vel = dist / dtMs
                lastVel = vel
                lastSampleMs = sample.timeMs
                lastWorld = hit.worldPoint

                if (host.tool == ToolType.ERASER) {
                    activePb.eraseSegment(lastCtrlX, lastCtrlY, px, py, host.brushSize, vel)
                    lastCtrlX = px; lastCtrlY = py
                } else {
                    val midX = if (hadFirstMove) (lastCtrlX + px) * 0.5f else px
                    val midY = if (hadFirstMove) (lastCtrlY + py) * 0.5f else py
                    segments.add(StrokeSegment(lastDrawPx, lastDrawPy, lastCtrlX, lastCtrlY, midX, midY, vel, sample.pressure))
                    lastDrawPx = midX; lastDrawPy = midY
                    lastCtrlX = px; lastCtrlY = py
                    hadFirstMove = true
                }
            }
            if (segments.isNotEmpty()) {
                activePb.drawGraphiteBatch(segments, host.pencilColorArgb, host.brushSize, host.pencilGrade)
            }
            if (lastWorld != null) {
                host.onPageModified()
                host.onStrokeVelocity(lastVel)
                host.onUpdateHandTool(lastWorld, true)
            }
            return
        }

        if (p.primaryId == orbitPointerId && p.samples.isNotEmpty()) {
            val s = p.samples.last()
            val dx = s.x - orbitPrevX
            val dy = s.y - orbitPrevY
            orbitPrevX = s.x; orbitPrevY = s.y
            orbitMovedPx += hypot(dx, dy)
            applySingleFingerOrbit(dx, dy)
        }
    }

    private fun onUp(p: TouchPacket.Up) {
        if (twoFingerActive) {
            if (p.allPointers.size < 2) twoFingerActive = false
            return
        }

        val pb = activeStrokePage
        if (p.pointerId == strokePointerId && pb != null) {
            if (host.tool == ToolType.PENCIL && hypot(lastCtrlX - lastDrawPx, lastCtrlY - lastDrawPy) > 0.5f) {
                pb.drawGraphiteSegment(lastDrawPx, lastDrawPy, lastCtrlX, lastCtrlY, host.pencilColorArgb, host.brushSize, host.pencilGrade, 0.25f, 0.5f)
            }
            pb.commitUndo()
            activeStrokePage = null
            strokePointerId = -1
            host.onStopStrokeSound()
            host.onPageModified()
            host.onUpdateHandTool(null, false)
            return
        }

        if (p.pointerId == orbitPointerId) {
            val elapsed = p.timeMs - orbitDownMs
            val distFromDown = hypot(p.x - orbitDownX, p.y - orbitDownY)
            orbitPointerId = -1
            if (orbitMovedPx < 14f && distFromDown < 14f && elapsed < 360L) {
                if (handleTap(p.x, p.y, p.timeMs)) return
            }
        }
    }

    private fun handleTap(x: Float, y: Float, timeMs: Long): Boolean {
        val isDouble = BookMath.isDoubleTapGesture(lastTapX, lastTapY, lastTapMs, x, y, timeMs)
        if (isDouble) {
            lastTapMs = 0L
            // Match GitHub toggleDoubleTapZoomAt: reset directly when in a zoomed session (even if pinched back out)
            if (host.cameraZoomedIn) {
                host.onResetCamera()
                return true
            }
            val hitPt = resolveDoubleTapWorldPoint(x, y, host.baseTarget.y) ?: return true
            val bounds = BookMath.computeBookPanBounds(
                host.pageMode, host.singlePageIndex, host.isOpen,
                host.bookParts?.bookType ?: com.kertasgrafit.model.BookType.LEATHER,
                host.baseTarget, host.baseDist, host.baseDist * 0.5f,
                BookMath.CameraBounds.MIN_DISTANCE, host.bookRoot.position.z,
                keepZoomBounds = true
            )
            val zoom = BookMath.computeDoubleTapZoomTarget(
                hitPt, host.camPos, host.camTarget, host.baseDist, BookMath.CameraBounds.MIN_DISTANCE, bounds
            )
            host.onSetCameraZoomedIn(true)
            host.onAnimateCameraTo(zoom.pos, zoom.target)
            return true
        }
        lastTapX = x; lastTapY = y; lastTapMs = timeMs

        val ray = Ray.fromScreen(x, y, host.viewW, host.viewH, host.invViewProj)
        val tags = if (!host.isOpen) setOf("window", "wall_switch", "book_cover") else setOf("window", "wall_switch")
        val hit = raycastNodes(ray, listOf(host.roomRoot, host.bookRoot), tags)
        if (hit != null) {
            host.onRoomObjectTap(hit.tag)
            return true
        }
        if (host.isOpen && host.openFactor >= 0.96f) {
            val preferredNode = if (host.pageMode == PageMode.SINGLE) {
                if (host.singlePageIndex % 2 == 0) host.bookParts?.leftPageNode else host.bookParts?.rightPageNode
            } else null
            val pageHit = raycastWritablePage(x, y, preferredNode = preferredNode)
            if (pageHit != null) {
                val isLeft = pageHit.node === host.bookParts?.leftPageNode
                host.markPageEdited(host.spreadIndex * 2 + if (isLeft) 0 else 1)
            }
        }
        return false
    }

    private fun resolveDoubleTapWorldPoint(x: Float, y: Float, planeY: Float): Vec3? {
        if (host.isOpen && host.openFactor >= 0.96f) {
            val preferredNode = if (host.pageMode == PageMode.SINGLE) {
                if (host.singlePageIndex % 2 == 0) host.bookParts?.leftPageNode else host.bookParts?.rightPageNode
            } else null
            val pageHit = raycastWritablePage(x, y, preferredNode = preferredNode)
            if (pageHit != null) {
                return Vec3(pageHit.worldPoint.x, planeY, pageHit.worldPoint.z)
            }
        }
        val ray = Ray.fromScreen(x, y, host.viewW, host.viewH, host.invViewProj)
        return ray.intersectHorizontalPlane(planeY)
    }

    private fun raycastHorizontalPlaneAt(x: Float, y: Float, planeY: Float): Vec3? {
        val ray = Ray.fromScreen(x, y, host.viewW, host.viewH, host.invViewProj)
        if (abs(ray.dir.y) < 0.08f) return null
        return ray.intersectHorizontalPlane(planeY, maxDist = 40f)
    }

    private fun startTwoFinger(p0: PointerInfo, p1: PointerInfo) {
        twoFingerActive = true
        tfPrevP0 = Vec2(p0.x, p0.y)
        tfPrevP1 = Vec2(p1.x, p1.y)
        tfStartDx = p1.x - p0.x
        tfStartDy = p1.y - p0.y
        tfStartDist = max(8f, hypot(tfStartDx, tfStartDy))
        tfStartMidX = (p0.x + p1.x) * 0.5f
        tfStartMidY = (p0.y + p1.y) * 0.5f
        tfStartAngle = atan2(tfStartDy, tfStartDx)
        tfPrevAngle = tfStartAngle
        tfRotateUnlocked = false
        tfMoveMode = "pending"
    }

    private fun stepTwoFinger(p0: PointerInfo, p1: PointerInfo) {
        val perms = BookMath.getCameraGesturePermissions(host.cameraZoomedIn)

        val currMidXRaw = (p0.x + p1.x) * 0.5f
        val currMidYRaw = (p0.y + p1.y) * 0.5f
        val currDistRaw = max(8f, hypot(p1.x - p0.x, p1.y - p0.y))
        val currAngleRaw = atan2(p1.y - p0.y, p1.x - p0.x)
        val totalMidDx = currMidXRaw - tfStartMidX
        val totalMidDy = currMidYRaw - tfStartMidY
        val totalTwist = abs(BookMath.wrapAngleRad(currAngleRaw - tfStartAngle))

        tfMoveMode = if (perms.allowPan) {
            BookMath.classifyTwoFingerMoveMode(tfMoveMode, tfStartDx, tfStartDy, tfStartDist, currDistRaw, totalMidDx, totalMidDy, totalTwist)
        } else {
            "pan"
        }

        val twistThreshold = when {
            !perms.allowPan -> 0.11f
            tfMoveMode == "tilt" -> 0.34f
            else -> 0.18f
        }
        val twistGain = if (!perms.allowPan) 1.0f else 0.82f

        val delta = BookMath.computeTwoFingerMapGestureDelta(
            tfPrevP0.x, tfPrevP0.y, tfPrevP1.x, tfPrevP1.y,
            p0.x, p0.y, p1.x, p1.y,
            tfStartAngle, tfPrevAngle, tfRotateUnlocked,
            rotateThresholdRad = twistThreshold,
            rotateGain = twistGain
        )
        tfRotateUnlocked = delta.rotateUnlocked
        tfPrevAngle = delta.currAngleRad
        tfPrevP0 = Vec2(p0.x, p0.y)
        tfPrevP1 = Vec2(p1.x, p1.y)

        var pos = host.camPos
        var tgt = host.camTarget
        val planeY = host.baseTarget.y

        if (perms.allowPan) {
            if (tfMoveMode == "tilt") {
                // Slide 2 fingers UP -> tilt lower into 3D perspective; slide DOWN -> flatten top-down
                val deltaPolarRad = -(delta.currMidY - delta.prevMidY) * 0.0052f
                if (abs(deltaPolarRad) > 1e-5f) {
                    pos = BookMath.applyTwoFingerTiltOrbit(pos, tgt, deltaPolarRad, BookMath.CameraBounds.MIN_POLAR_ANGLE, BookMath.CameraBounds.MAX_POLAR_ANGLE)
                }
            } else {
                val pPrev = raycastHorizontalPlaneAt(delta.prevMidX, delta.prevMidY, planeY)
                val pCurr = raycastHorizontalPlaneAt(delta.currMidX, delta.currMidY, planeY)
                if (pPrev != null && pCurr != null) {
                    val dist = pos.distanceTo(tgt)
                    val step = BookMath.clampGroundPanStep(pPrev.x - pCurr.x, pPrev.z - pCurr.z, dist)
                    pos = Vec3(pos.x + step.x, pos.y, pos.z + step.y)
                    tgt = Vec3(tgt.x + step.x, tgt.y, tgt.z + step.y)
                }
            }
        }

        val anchor = if (perms.allowPan && tfMoveMode != "tilt") {
            raycastHorizontalPlaneAt(delta.currMidX, delta.currMidY, planeY) ?: Vec3(tgt.x, planeY, tgt.z)
        } else {
            Vec3(tgt.x, planeY, tgt.z)
        }

        val curDist = pos.distanceTo(tgt)
        val polar = computePolarAngle(pos, tgt)
        val effectiveMax = BookMath.computeEffectiveStandingMaxDistance(polar, planeY, host.baseDist)
        val clampedDist = (curDist * delta.zoomScale).coerceIn(BookMath.CameraBounds.MIN_DISTANCE, effectiveMax)
        if (perms.allowZoom) {
            val ratio = if (curDist > 1e-4f) clampedDist / curDist else 1f
            if (abs(ratio - 1f) > 1e-4f) {
                val (sPos, sTgt) = BookMath.applyAnchorScaleXZ(pos, tgt, anchor, ratio, planeY)
                pos = sPos; tgt = sTgt
            }
        }

        if (delta.rotateActive && perms.allowRotate) {
            val (rPos, rTgt) = BookMath.applyAnchorRotateY(pos, tgt, anchor, -delta.deltaAngleRad)
            pos = rPos; tgt = rTgt
        }

        if (perms.allowPan || perms.allowZoom) {
            val targetOffset = hypot(tgt.x - host.baseTarget.x, tgt.z - host.baseTarget.z)
            if (clampedDist < host.baseDist - 0.22f || targetOffset > 0.08f) {
                host.onSetCameraZoomedIn(true)
            }
        }

        host.onApplyCameraPosTarget(pos, tgt)
    }

    private fun applySingleFingerOrbit(dx: Float, dy: Float) {
        val offset = host.camPos - host.camTarget
        val r = offset.length().coerceAtLeast(0.5f)
        var theta = atan2(offset.x, offset.z)
        var phi = computePolarAngle(host.camPos, host.camTarget)
        val rotSpeed = (2f * PI.toFloat()) / max(320f, min(host.viewW, host.viewH)) * 0.72f
        theta -= dx * rotSpeed
        phi = (phi - dy * rotSpeed).coerceIn(BookMath.CameraBounds.MIN_POLAR_ANGLE, BookMath.CameraBounds.MAX_POLAR_ANGLE)
        val sinPhi = sin(phi)
        val nextOffset = Vec3(r * sinPhi * sin(theta), r * cos(phi), r * sinPhi * cos(theta))
        host.onApplyCameraPosTarget(host.camTarget + nextOffset, host.camTarget)
    }

    private fun raycastWritablePage(x: Float, y: Float, preferredNode: GlNode? = null): RaycastHit? {
        val parts = host.bookParts ?: return null
        val ray = Ray.fromScreen(x, y, host.viewW, host.viewH, host.invViewProj)
        if (preferredNode != null) {
            return raycastBestPlaneUv(ray, preferredNode, parts.spec.pageW, parts.spec.pageH)
        }
        val hL = raycastBestPlaneUv(ray, parts.leftPageNode, parts.spec.pageW, parts.spec.pageH)
        val hR = raycastBestPlaneUv(ray, parts.rightPageNode, parts.spec.pageW, parts.spec.pageH)
        return when {
            hL != null && hR != null -> if (hL.distance <= hR.distance) hL else hR
            hL != null -> hL
            else -> hR
        }
    }

    private fun abortAll() {
        if (activeStrokePage != null) {
            activeStrokePage?.commitUndo()
            activeStrokePage = null
            host.onStopStrokeSound()
            host.onUpdateHandTool(null, false)
        }
        strokePointerId = -1
        orbitPointerId = -1
        twoFingerActive = false
    }
}
