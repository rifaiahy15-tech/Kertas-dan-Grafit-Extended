package com.kertasgrafit

import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.engine.Vec3
import com.kertasgrafit.gl.Quat
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.PageMode
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookMathTest {
    @Test
    fun strokeDynamicsScalesWithGradeAndPressure() {
        val light2h = BookMath.computeStrokeDynamics(4.5f, PencilGrade.G_2H, 2.5f, 0.2f)
        val heavy4b = BookMath.computeStrokeDynamics(4.5f, PencilGrade.G_4B, 0.2f, 0.9f)
        assertTrue(heavy4b.radius > light2h.radius)
        assertTrue(heavy4b.opacity > light2h.opacity)
    }

    @Test
    fun pageFlipDeformationEndpointsAndArch() {
        val start = BookMath.computePageFlipDeformation(0.5f, 0.5f, 0f)
        val mid = BookMath.computePageFlipDeformation(0.5f, 0.5f, 0.5f)
        val end = BookMath.computePageFlipDeformation(0.5f, 0.5f, 1f)
        assertEquals(0f, start.angle, 1e-4f)
        assertEquals(PI.toFloat(), end.angle, 1e-4f)
        assertTrue(mid.archY > 0.1f)
    }

    @Test
    fun pageNavigationDoubleAndSingleModes() {
        val doubleNext = BookMath.resolvePageNavigation(PageMode.DOUBLE, 0, 0, 1)
        assertNotNull(doubleNext)
        assertEquals(1, doubleNext.nextSpread)
        assertTrue(doubleNext.needsLeafFlip)

        val singleRight = BookMath.resolvePageNavigation(PageMode.SINGLE, 0, 0, 1)
        assertNotNull(singleRight)
        assertEquals(1, singleRight.nextSinglePage)
        assertFalse(singleRight.needsLeafFlip)

        val singleFlip = BookMath.resolvePageNavigation(PageMode.SINGLE, 0, 1, 1)
        assertNotNull(singleFlip)
        assertEquals(1, singleFlip.nextSpread)
        assertTrue(singleFlip.needsLeafFlip)

        assertNull(BookMath.resolvePageNavigation(PageMode.DOUBLE, 0, 0, -1))
    }

    @Test
    fun topBoundAndDeskLampKinematicsValid() {
        assertTrue(BookMath.isTopBoundBook(BookType.SKETCHBOOK))
        assertFalse(BookMath.isTopBoundBook(BookType.LEATHER))
        val fk = BookMath.computeDeskLampForwardKinematics()
        assertTrue(fk.beamDir.y < -0.5f)
        val flash = BookMath.getDeskLampFlashlightConfig(TimeOfDay.NIGHT)
        val rig = BookMath.computeDeskLampConicSpotRig(fk.worldMouthCenter, fk.beamDir, fk.mouthRadiusWorld, 0.017f, flash.divergenceRad)
        assertTrue(rig.deskConic.radiusMajor >= rig.deskConic.radiusMinor)
    }

    @Test
    fun touchPinchGuardAndWritability() {
        assertFalse(BookMath.canWriteToBook(isOpen = false, openFactor = 1f, isFlipping = false, tool = ToolType.PENCIL))
        assertFalse(BookMath.canWriteToBook(isOpen = true, openFactor = 1f, isFlipping = false, tool = ToolType.CAMERA))
        assertTrue(BookMath.canWriteToBook(isOpen = true, openFactor = 1f, isFlipping = false, tool = ToolType.PENCIL))

        val guard = BookMath.evaluateTouchPinchGuard(2, 120L)
        assertTrue(guard.abortActiveStroke)
        assertTrue(guard.revertInitialMark)
    }

    @Test
    fun quatUnitVectorAlignment() {
        val from = Vec3(0f, 1f, 0f)
        val to = Vec3(0.45f, 0.85f, 0.35f).normalized()
        val q = Quat.fromUnitVectors(from, to)
        val rot = q.rotateVec3(from)
        assertTrue(abs(rot.x - to.x) < 1e-4f)
        assertTrue(abs(rot.y - to.y) < 1e-4f)
        assertTrue(abs(rot.z - to.z) < 1e-4f)
    }

    @Test
    fun standingPovReaches175cmAndWidensFov() {
        assertEquals(1.75f, BookMath.CameraBounds.MAX_STANDING_HEIGHT_M, 1e-4f)
        val polar = 0.46f
        val targetY = 0.12f
        val maxStand = BookMath.computeStandingPovMaxDistance(polar, targetY)
        val eyeY = targetY + maxStand * kotlin.math.cos(polar)
        val eyeHeightMeters = (eyeY - BookMath.RoomDims.floorY) / BookMath.UNITS_PER_METER
        assertTrue(eyeHeightMeters <= 1.751f && eyeHeightMeters >= 1.74f)

        val baseDist = 5.5f
        val effMax = BookMath.computeEffectiveStandingMaxDistance(polar, targetY, baseDist)
        assertTrue(effMax > baseDist)
        val fovClose = BookMath.computeAdaptiveStandingFov(baseDist, baseDist, effMax)
        val fovStand = BookMath.computeAdaptiveStandingFov(effMax, baseDist, effMax)
        assertEquals(BookMath.CameraBounds.BASE_FOV, fovClose, 1e-3f)
        assertEquals(BookMath.CameraBounds.MAX_WIDE_FOV, fovStand, 1e-3f)
    }

    @Test
    fun githubBookModeFramingAndPermissionsMatch() {
        val openDouble = BookMath.computeBookModeFraming(
            isOpen = true,
            pageMode = PageMode.DOUBLE,
            singlePageIndex = 0,
            bookType = BookType.LEATHER,
            fovDeg = BookMath.CameraBounds.BASE_FOV,
            aspect = 9f / 19.5f
        )
        assertEquals(0f, openDouble.pos.x, 1e-4f)
        assertEquals(5.65f, openDouble.pos.y, 1e-4f)
        assertEquals(2.85f, openDouble.pos.z, 1e-4f)
        assertEquals(0f, openDouble.target.x, 1e-4f)
        assertEquals(0.12f, openDouble.target.y, 1e-4f)
        assertEquals(-0.16f, openDouble.target.z, 1e-4f)

        val singleSide = BookMath.computeBookModeFraming(
            isOpen = true,
            pageMode = PageMode.SINGLE,
            singlePageIndex = 1,
            bookType = BookType.LEATHER,
            fovDeg = BookMath.CameraBounds.BASE_FOV,
            aspect = 16f / 9f
        )
        assertEquals(0.14f, singleSide.target.y, 1e-4f)
        assertEquals(-0.14f, singleSide.target.z, 1e-4f)
        assertTrue(singleSide.target.x > 0f)

        val locked = BookMath.getCameraGesturePermissions(false)
        assertFalse(locked.allowPan)
        assertFalse(locked.allowZoom)
        assertTrue(locked.allowRotate)

        val zoomed = BookMath.getCameraGesturePermissions(true)
        assertTrue(zoomed.allowPan)
        assertTrue(zoomed.allowZoom)
        assertTrue(zoomed.allowRotate)
    }

    @Test
    fun frustumCullingAcceptsVisibleAndRejectsBehindCamera() {
        val proj = com.kertasgrafit.gl.Mat4.identity()
        val view = com.kertasgrafit.gl.Mat4.identity()
        val vp = com.kertasgrafit.gl.Mat4.identity()
        com.kertasgrafit.gl.Mat4.perspective(proj, 36f, 9f / 16f, 0.25f, 100f)
        com.kertasgrafit.gl.Mat4.lookAt(view, Vec3(0f, 5f, 4f), Vec3(0f, 0f, 0f), Vec3(0f, 1f, 0f))
        com.kertasgrafit.gl.Mat4.multiply(vp, proj, view)

        val frustum = com.kertasgrafit.gl.Frustum().apply { setFromViewProj(vp) }
        // Active book at origin is inside view
        assertTrue(frustum.intersectsAabb(-1.5f, 0f, -1.5f, 1.5f, 0.4f, 1.5f, pad = 0.1f))
        // Rear door far behind camera is culled
        assertFalse(frustum.intersectsAabb(-4f, -6f, 20f, 4f, 10f, 24f, pad = 0.1f))
        // Far off to the side is culled
        assertFalse(frustum.intersectsAabb(25f, 0f, -1f, 28f, 3f, 1f, pad = 0.1f))
    }

    @Test
    fun glNodeMatrixCachingUpdatesOnlyWhenDirty() {
        val parent = com.kertasgrafit.gl.GlNode("parent")
        val child = com.kertasgrafit.gl.GlNode("child").apply { setPos(2f, 0f, 0f) }
        parent.add(child)
        parent.updateWorldMatrices()
        assertEquals(2f, child.worldMatrix[12], 1e-4f)

        // Mutate parent position — child must automatically pick up new world position
        parent.setPos(0f, 3f, -1f)
        parent.updateWorldMatrices()
        assertEquals(2f, child.worldMatrix[12], 1e-4f)
        assertEquals(3f, child.worldMatrix[13], 1e-4f)
        assertEquals(-1f, child.worldMatrix[14], 1e-4f)
    }

    @Test
    fun shelfBooksAtFullRealScaleFitInsideBookshelfCompartment() {
        val sW = BookMath.m(0.38f)
        val sD = BookMath.m(0.28f)
        val sH = BookMath.m(0.84f)
        val panelT = BookMath.m(0.022f)
        val backT = BookMath.m(0.008f)
        val midShelfY = BookMath.m(0.41f)
        val innerW = sW - panelT * 2f
        val clearH = (sH - panelT) - (midShelfY + panelT)
        val clearD = (sD * 0.5f - BookMath.m(0.010f)) - (-sD * 0.5f + backT)

        var totalThick = 0f
        for (bt in BookType.entries) {
            val s = BookMath.BOOK_SPECS.getValue(bt)
            val topBound = BookMath.isTopBoundBook(bt)
            val coverW = if (topBound) s.pageW + s.coverMarginX * 2f else s.pageW + s.coverMarginX
            val coverH = if (topBound) s.pageH + s.coverMarginY else s.pageH + s.coverMarginY * 2f
            val closedThick = s.coverThickness * 2f + s.totalStackThickness * 0.5f + 0.006f
            assertTrue(coverH <= clearH, "${bt.id} height $coverH exceeds clearH $clearH")
            assertTrue(coverW <= clearD, "${bt.id} depth $coverW exceeds clearD $clearD")
            totalThick += closedThick
        }
        assertTrue(totalThick + BookMath.m(0.048f) < innerW, "Total book thickness $totalThick exceeds shelf innerW $innerW")
    }
}
