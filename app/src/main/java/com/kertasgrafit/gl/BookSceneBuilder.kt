package com.kertasgrafit.gl

import android.graphics.Typeface
import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.engine.BookMath.computePageFlipDeformation
import com.kertasgrafit.engine.BookMath.computePerspectiveLockedToolDir
import com.kertasgrafit.engine.BookMath.computeStackThicknesses
import com.kertasgrafit.engine.BookMath.isTopBoundBook
import com.kertasgrafit.engine.ProceduralTextures
import com.kertasgrafit.engine.Vec3
import com.kertasgrafit.model.BookSpec
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.PaperTone
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class BookParts(
    val bookType: BookType,
    val spec: BookSpec,
    val topBound: Boolean,
    val spineGap: Float,
    val spineNode: GlNode,
    val backCoverPivot: GlNode,
    val frontCoverPivot: GlNode,
    val frontCoverMeshNode: GlNode,
    val leftStackNode: GlNode,
    val rightStackNode: GlNode,
    val leftPageNode: GlNode,
    val rightPageNode: GlNode,
    val leftPageMat: GlMaterial,
    val rightPageMat: GlMaterial,
    val paperEdgeMat: GlMaterial,
    val frontOuterCoverMat: GlMaterial,
    val flipPivot: GlNode,
    val flipFrontMesh: GlMesh,
    val flipBackMesh: GlMesh,
    val flipFrontMat: GlMaterial,
    val flipBackMat: GlMaterial,
    val frontBasePos: FloatArray,
    val backBasePos: FloatArray,
    val flipSegX: Int,
    val flipSegY: Int,
    val spiralAssembly: GlNode?,
    val spiralHolesL: GlNode?,
    val spiralHolesR: GlNode?,
    val spiralRingRadius: Float,
    val closedSpineGroup: GlNode?,
    val closedSpineDepthScale: Float,
    val openGutterGroup: GlNode?,
    val openStrapMesh: GlNode?,
    val ribbonPivot: GlNode?,
    val strapBand: GlNode?,
    val closedStrapTop: GlNode?,
    val closedStrapBottom: GlNode?,
    val closedStrapFrontEdge: GlNode?,
    val closedStrapBackEdge: GlNode?,
    val ownedTextures: MutableList<Int>
) {
    fun release() {
        ownedTextures.forEach { GlTextureUtils.deleteTexture(it) }
        ownedTextures.clear()
    }
}

object BookSceneBuilder {
    fun buildBookModelInto(
        targetRoot: GlNode,
        bType: BookType,
        typeface: Typeface?,
        isShelfClone: Boolean = false
    ): BookParts {
        val spec = BookMath.BOOK_SPECS.getValue(bType)
        val topBound = isTopBoundBook(bType)
        val spineGap = if (bType == BookType.SPIRAL || topBound) 0.09f else 0.04f
        val coverW = if (topBound) spec.pageW + spec.coverMarginX * 2f else spec.pageW + spec.coverMarginX
        val coverH = if (topBound) spec.pageH + spec.coverMarginY else spec.pageH + spec.coverMarginY * 2f
        val ct = spec.coverThickness
        val totalStack = spec.totalStackThickness
        val ownedTex = ArrayList<Int>()
        val castSh = !isShelfClone

        val coverBmp = ProceduralTextures.createCoverBitmap(bType, spec.label, typeface, if (isShelfClone) 256 else 1024)
        val coverTex = GlTextureUtils.uploadBitmap(coverBmp, repeat = false)
        val edgeTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createPaperEdgeBitmap(spec.defaultTone, false), repeat = true)
        ownedTex.add(coverTex)
        ownedTex.add(edgeTex)

        val outerCoverMat = GlMaterial(
            baseColorHex = 0xFFFFFF,
            textureId = coverTex,
            roughness = if (bType == BookType.LEATHER) 0.54f else 0.72f,
            metalness = 0.04f,
            castShadow = castSh
        )
        val innerCoverMat = GlMaterial(
            baseColorHex = spec.spineColorHex,
            roughness = 0.80f,
            metalness = 0.04f,
            castShadow = castSh
        )
        val frontOuterCoverMat = GlMaterial(
            baseColorHex = 0xFFFFFF,
            textureId = coverTex,
            roughness = if (bType == BookType.LEATHER) 0.54f else 0.72f,
            metalness = 0.04f,
            texRot180 = !topBound,
            castShadow = castSh
        )
        val spineMat = GlMaterial(
            baseColorHex = spec.spineColorHex,
            roughness = if (bType == BookType.LEATHER) 0.48f else 0.70f,
            metalness = 0.06f,
            castShadow = castSh
        )
        val paperEdgeMat = GlMaterial(
            baseColorHex = 0xFFFFFF,
            textureId = edgeTex,
            texRepeat = com.kertasgrafit.engine.Vec2(1f, 3f),
            roughness = 0.88f,
            metalness = 0.0f,
            castShadow = castSh
        )

        val spineNode = GlNode("spine_mesh").apply {
            setPos(0f, ct * 0.5f, 0f)
            val spineMesh = if (topBound) {
                GlMesh.createBox(coverW, ct, spineGap + ct)
            } else {
                GlMesh.createBox(spineGap + ct, ct, coverH)
            }
            addPart(spineMesh, spineMat)
            hitTag = "book_cover"
            if (!isShelfClone) targetRoot.add(this)
        }

        val backCoverPivot = GlNode("back_cover_pivot").also { targetRoot.add(it) }
        val frontCoverPivot = GlNode("front_cover_pivot").also { targetRoot.add(it) }

        if (topBound) {
            backCoverPivot.setPos(0f, ct * 0.5f, spineGap * 0.5f)
            frontCoverPivot.setPos(0f, ct * 0.5f, -spineGap * 0.5f)
        } else {
            frontCoverPivot.setPos(-spineGap * 0.5f, ct * 0.5f, 0f)
            backCoverPivot.setPos(spineGap * 0.5f, ct * 0.5f, 0f)
        }

        val coverBox = GlMesh.createBox(coverW, ct, coverH, perFaceGroups = true)
        val backCoverMats = listOf(outerCoverMat, outerCoverMat, innerCoverMat, outerCoverMat, outerCoverMat, outerCoverMat)
        val frontCoverMats = listOf(outerCoverMat, outerCoverMat, innerCoverMat, frontOuterCoverMat, outerCoverMat, outerCoverMat)

        backCoverPivot.add(GlNode("back_cover").apply {
            if (topBound) setPos(0f, 0f, coverH * 0.5f) else setPos(coverW * 0.5f, 0f, 0f)
            addPart(coverBox, backCoverMats)
            hitTag = "book_cover"
        })

        val frontCoverMeshNode = GlNode("front_cover").apply {
            if (topBound) setPos(0f, 0f, -coverH * 0.5f) else setPos(-coverW * 0.5f, 0f, 0f)
            addPart(coverBox, frontCoverMats)
            hitTag = "book_cover"
        }
        frontCoverPivot.add(frontCoverMeshNode)

        val stackBox = GlMesh.createBox(spec.pageW, 1f, spec.pageH)
        val leftStackNode = GlNode("left_stack").apply {
            if (topBound) setPos(0f, ct * 0.5f, -spec.pageH * 0.5f)
            else setPos(-spec.pageW * 0.5f, ct * 0.5f, 0f)
            addPart(stackBox, paperEdgeMat)
            frontCoverPivot.add(this)
        }
        val rightStackNode = GlNode("right_stack").apply {
            if (topBound) setPos(0f, ct * 0.5f, spec.pageH * 0.5f)
            else setPos(spec.pageW * 0.5f, ct * 0.5f, 0f)
            addPart(stackBox, paperEdgeMat)
            backCoverPivot.add(this)
        }

        val leftPageMat = GlMaterial(baseColorHex = 0xFFFFFF, roughness = 0.90f, metalness = 0.0f, castShadow = false)
        val rightPageMat = GlMaterial(baseColorHex = 0xFFFFFF, roughness = 0.90f, metalness = 0.0f, castShadow = false)
        val pagePlane = GlMesh.createPlane(spec.pageW, spec.pageH)

        val leftPageNode = GlNode("left_page").apply {
            setRotX(-PI.toFloat() * 0.5f)
            if (topBound) setPos(0f, ct * 0.5f + 0.05f, -spec.pageH * 0.5f)
            else setPos(-spec.pageW * 0.5f, ct * 0.5f + 0.05f, 0f)
            addPart(pagePlane, leftPageMat)
            if (!isShelfClone) {
                hitTag = "book_page_left"
                hitHalfExtents = Vec3(spec.pageW * 0.5f, spec.pageH * 0.5f, 0.04f)
            }
            frontCoverPivot.add(this)
        }
        val rightPageNode = GlNode("right_page").apply {
            setRotX(-PI.toFloat() * 0.5f)
            if (topBound) setPos(0f, ct * 0.5f + 0.05f, spec.pageH * 0.5f)
            else setPos(spec.pageW * 0.5f, ct * 0.5f + 0.05f, 0f)
            addPart(pagePlane, rightPageMat)
            if (!isShelfClone) {
                hitTag = "book_page_right"
                hitHalfExtents = Vec3(spec.pageW * 0.5f, spec.pageH * 0.5f, 0.04f)
            }
            backCoverPivot.add(this)
        }

        // Binding-specific high-detail 3D hardware matching GitHub reference
        var spiralAssembly: GlNode? = null
        var spiralHolesL: GlNode? = null
        var spiralHolesR: GlNode? = null
        var closedSpineGroup: GlNode? = null
        var closedSpineDepthScale = 0.20f
        var openGutterGroup: GlNode? = null
        var openStrapMesh: GlNode? = null
        var closedElasticStrap: GlNode? = null
        var closedStrapTop: GlNode? = null
        var closedStrapBottom: GlNode? = null
        var closedStrapFrontEdge: GlNode? = null
        var closedStrapBackEdge: GlNode? = null
        var ribbonPivot: GlNode? = null

        val holeOffsetFromEdge = 0.048f
        val spiralRingRadius = spineGap * 0.5f + holeOffsetFromEdge
        val wireHalfPair = 0.016f
        val wireTubeR = 0.0072f
        val holeRadius = 0.0125f

        when (bType) {
            BookType.SPIRAL -> {
                val wireMat = GlMaterial(baseColorHex = 0xD8DCE2, roughness = 0.14f, metalness = 0.94f, castShadow = castSh)
                val holeMat = GlMaterial(baseColorHex = 0x181C22, roughness = 0.92f, metalness = 0.04f, castShadow = false)

                spiralAssembly = GlNode("spiral_assembly").also { targetRoot.add(it) }
                val frontCoverHoles = if (!isShelfClone) GlNode("spiral_front_cover_holes").also {
                    it.setPos(0f, -ct * 0.5f - 0.001f, 0f)
                    frontCoverPivot.add(it)
                } else null
                if (!isShelfClone) {
                    spiralHolesL = GlNode("spiral_holes_l").also { frontCoverPivot.add(it) }
                    spiralHolesR = GlNode("spiral_holes_r").also { backCoverPivot.add(it) }
                }

                val coilCount = 24
                val coilSpanZ = coverH * 0.5f - 0.042f
                val pageMaxHoleZ = spec.pageH * 0.5f - holeRadius - 0.008f
                val coverMaxHoleZ = coverH * 0.5f - holeRadius - 0.006f
                val loopMesh = GlMesh.createTorus(spiralRingRadius, wireTubeR, 8, 24, PI.toFloat() * 2f)
                val holeMesh = GlMesh.createCylinder(holeRadius, holeRadius, 0.003f, 10)

                for (i in 0 until coilCount) {
                    val z = -coilSpanZ + (i.toFloat() / (coilCount - 1)) * (coilSpanZ * 2f)
                    for (zOff in listOf(-wireHalfPair, wireHalfPair)) {
                        val lz = z + zOff
                        spiralAssembly.add(GlNode().apply {
                            setPos(0f, 0f, lz)
                            addPart(loopMesh, wireMat)
                        })
                        if (!isShelfClone) {
                            if (kotlin.math.abs(lz) <= pageMaxHoleZ) {
                                spiralHolesL?.add(GlNode().apply { setPos(-holeOffsetFromEdge, 0f, lz); addPart(holeMesh, holeMat) })
                                spiralHolesR?.add(GlNode().apply { setPos(holeOffsetFromEdge, 0f, lz); addPart(holeMesh, holeMat) })
                            }
                            if (kotlin.math.abs(lz) <= coverMaxHoleZ) {
                                frontCoverHoles?.add(GlNode().apply { setPos(-holeOffsetFromEdge, 0f, lz); addPart(holeMesh, holeMat) })
                            }
                        }
                    }
                }

                // Rigid spine cover panel connecting back & front covers cleanly inside the wire coils
                closedSpineDepthScale = 1f
                closedSpineGroup = GlNode("spiral_closed_spine").also { cs ->
                    cs.add(GlNode().apply {
                        setPos(-0.011f, 0f, 0f)
                        addPart(GlMesh.createBox(0.022f, 1f, coverH), spineMat)
                    })
                    cs.add(GlNode().apply {
                        setPos(0.003f, 0f, 0f)
                        addPart(GlMesh.createBox(0.008f, 0.96f, coverH - 0.002f), spineMat)
                    })
                    targetRoot.add(cs)
                }
            }

            BookType.SKETCHBOOK -> {
                val wireMat = GlMaterial(baseColorHex = 0xD8DCE2, roughness = 0.14f, metalness = 0.94f, castShadow = castSh)
                val holeMat = GlMaterial(baseColorHex = 0x181C22, roughness = 0.92f, metalness = 0.04f, castShadow = false)

                spiralAssembly = GlNode("sketch_spiral_assembly").also { targetRoot.add(it) }
                val frontCoverHoles = if (!isShelfClone) GlNode("sketch_front_cover_holes").also {
                    it.setPos(0f, -ct * 0.5f - 0.001f, 0f)
                    frontCoverPivot.add(it)
                } else null
                if (!isShelfClone) {
                    spiralHolesL = GlNode("sketch_holes_l").also { frontCoverPivot.add(it) }
                    spiralHolesR = GlNode("sketch_holes_r").also { backCoverPivot.add(it) }
                }

                val coilCount = 16
                val coilSpanX = coverW * 0.5f - 0.042f
                val pageMaxHoleX = spec.pageW * 0.5f - holeRadius - 0.008f
                val coverMaxHoleX = coverW * 0.5f - holeRadius - 0.006f
                val loopMesh = GlMesh.createTorus(spiralRingRadius, wireTubeR, 8, 24, PI.toFloat() * 2f)
                val holeMesh = GlMesh.createCylinder(holeRadius, holeRadius, 0.003f, 10)

                for (i in 0 until coilCount) {
                    val x = -coilSpanX + (i.toFloat() / (coilCount - 1)) * (coilSpanX * 2f)
                    for (xOff in listOf(-wireHalfPair, wireHalfPair)) {
                        val lx = x + xOff
                        spiralAssembly.add(GlNode().apply {
                            setPos(lx, 0f, 0f)
                            setRotY(PI.toFloat() * 0.5f)
                            addPart(loopMesh, wireMat)
                        })
                        if (!isShelfClone) {
                            if (kotlin.math.abs(lx) <= pageMaxHoleX) {
                                spiralHolesL?.add(GlNode().apply { setPos(lx, 0f, -holeOffsetFromEdge); addPart(holeMesh, holeMat) })
                                spiralHolesR?.add(GlNode().apply { setPos(lx, 0f, holeOffsetFromEdge); addPart(holeMesh, holeMat) })
                            }
                            if (kotlin.math.abs(lx) <= coverMaxHoleX) {
                                frontCoverHoles?.add(GlNode().apply { setPos(lx, 0f, -holeOffsetFromEdge); addPart(holeMesh, holeMat) })
                            }
                        }
                    }
                }

                // Rigid top spine cover panel connecting back & front covers cleanly inside the top wire coils
                closedSpineDepthScale = 1f
                closedSpineGroup = GlNode("sketch_closed_spine").also { cs ->
                    cs.add(GlNode().apply {
                        setPos(0f, 0f, -0.010f)
                        addPart(GlMesh.createBox(coverW, 1f, 0.020f), spineMat)
                    })
                    cs.add(GlNode().apply {
                        setPos(0f, 0f, 0.003f)
                        addPart(GlMesh.createBox(coverW - 0.002f, 0.96f, 0.008f), spineMat)
                    })
                    targetRoot.add(cs)
                }
            }

            BookType.LEATHER -> {
                val brassMat = GlMaterial(baseColorHex = 0xD4AA5A, roughness = 0.24f, metalness = 0.88f, castShadow = castSh)
                val ribMat = GlMaterial(baseColorHex = 0x35140F, roughness = 0.54f, metalness = 0.06f, castShadow = castSh)
                val hingeMat = GlMaterial(baseColorHex = 0x2D110C, roughness = 0.65f, metalness = 0.04f, castShadow = false)
                val endbandMat = GlMaterial(baseColorHex = 0xA4282B, roughness = 0.58f, metalness = 0.10f, castShadow = castSh)
                val threadMat = GlMaterial(baseColorHex = 0xE8D5B0, roughness = 0.72f, metalness = 0.02f, castShadow = false)

                // Brass corner guards on both covers (outer corners relative to spine pivot)
                val cornerMesh = GlMesh.createBox(0.16f, ct + 0.01f, 0.16f)
                val cornerPairs = listOf(
                    (coverW - 0.07f) to (coverH * 0.5f - 0.07f),
                    (coverW - 0.07f) to (-coverH * 0.5f + 0.07f)
                )
                for ((cx, cz) in cornerPairs) {
                    frontCoverPivot.add(GlNode().apply { setPos(-cx, 0f, cz); addPart(cornerMesh, brassMat) })
                    backCoverPivot.add(GlNode().apply { setPos(cx, 0f, cz); addPart(cornerMesh, brassMat) })
                }

                // Open spine gutter: French hinge grooves + 9 sewn center stitches
                if (!isShelfClone) {
                    openGutterGroup = GlNode("leather_open_gutter").also { targetRoot.add(it) }
                    val grooveMesh = GlMesh.createBox(0.016f, 0.008f, coverH * 0.99f)
                    for (gx in listOf(-spineGap * 0.5f - 0.012f, spineGap * 0.5f + 0.012f)) {
                        openGutterGroup.add(GlNode().apply { setPos(gx, ct + 0.003f, 0f); addPart(grooveMesh, hingeMat) })
                    }
                    val stitchMesh = GlMesh.createCylinder(0.004f, 0.004f, 0.068f, 6)
                    for (s in -4..4) {
                        openGutterGroup.add(GlNode().apply {
                            setPos(0f, ct + 0.012f, s * (spec.pageH * 0.095f))
                            setRotX(PI.toFloat() * 0.5f)
                            addPart(stitchMesh, threadMat)
                        })
                    }
                }

                // Articulated rounded leather spine barrel + flush backing/hinge wraps + 5 raised hub ribs + 10 gold fillets + woven headbands
                // thetaStart=PI..2PI bulges outward toward -X; flat back aligns exactly at spineGap*0.5f with cover outer edges
                closedSpineDepthScale = 0.24f
                closedSpineGroup = GlNode("leather_closed_spine").also { targetRoot.add(it) }
                val barrelMesh = GlMesh.bakeTransform(
                    GlMesh.createCylinder(0.5f, 0.5f, coverH, 28, openEnded = false, thetaStart = PI.toFloat(), thetaLength = PI.toFloat()),
                    rotEulerXYZ = Vec3(PI.toFloat() * 0.5f, 0f, 0f)
                )
                closedSpineGroup.add(GlNode().apply { addPart(barrelMesh, spineMat) })
                // Inner spine backing sealing the interior seam between barrel and paper block (inset in Y to avoid Z-fighting)
                closedSpineGroup.add(GlNode().apply {
                    setPos(0.028f, 0f, 0f)
                    addPart(GlMesh.createBox(0.06f, 0.98f, coverH - 0.002f), spineMat)
                })
                // Flush leather hinge lips wrapping seamlessly over the joint onto the front and back covers
                val hingeWrapMesh = GlMesh.createBox(0.14f, 0.014f, coverH)
                val hingeGrooveMesh = GlMesh.createBox(0.022f, 0.008f, coverH)
                for (signY in listOf(1f, -1f)) {
                    closedSpineGroup.add(GlNode().apply {
                        setPos(0.068f, signY * 0.4955f, 0f)
                        addPart(hingeWrapMesh, spineMat)
                    })
                    closedSpineGroup.add(GlNode().apply {
                        setPos(0.138f, signY * 0.498f, 0f)
                        addPart(hingeGrooveMesh, hingeMat)
                    })
                }

                // Raised hub ribs and gold fillets stay within theta=[1.08*PI..1.92*PI] so they never poke above front cover or below desk
                val ribMesh = GlMesh.bakeTransform(
                    GlMesh.createCylinder(0.5f, 0.5f, 0.044f, 24, openEnded = false, thetaStart = PI.toFloat() * 1.08f, thetaLength = PI.toFloat() * 0.84f),
                    rotEulerXYZ = Vec3(PI.toFloat() * 0.5f, 0f, 0f),
                    scale = Vec3(1.10f, 0.96f, 1.0f)
                )
                val filletMesh = GlMesh.bakeTransform(
                    GlMesh.createCylinder(0.5f, 0.5f, 0.011f, 24, openEnded = false, thetaStart = PI.toFloat() * 1.09f, thetaLength = PI.toFloat() * 0.82f),
                    rotEulerXYZ = Vec3(PI.toFloat() * 0.5f, 0f, 0f),
                    scale = Vec3(1.045f, 0.955f, 1.0f)
                )
                for (zf in listOf(-0.34f, -0.17f, 0f, 0.17f, 0.34f)) {
                    val rz = coverH * zf
                    closedSpineGroup.add(GlNode().apply { setPos(0f, 0f, rz); addPart(ribMesh, ribMat) })
                    closedSpineGroup.add(GlNode().apply { setPos(0f, 0f, rz - 0.03f); addPart(filletMesh, brassMat) })
                    closedSpineGroup.add(GlNode().apply { setPos(0f, 0f, rz + 0.03f); addPart(filletMesh, brassMat) })
                }

                val headbandMesh = GlMesh.bakeTransform(
                    GlMesh.createCylinder(0.44f, 0.44f, 0.036f, 20, openEnded = false, thetaStart = PI.toFloat() * 1.06f, thetaLength = PI.toFloat() * 0.88f),
                    rotEulerXYZ = Vec3(PI.toFloat() * 0.5f, 0f, 0f)
                )
                val headTrimMesh = GlMesh.bakeTransform(
                    GlMesh.createCylinder(0.45f, 0.45f, 0.012f, 20, openEnded = false, thetaStart = PI.toFloat() * 1.06f, thetaLength = PI.toFloat() * 0.88f),
                    rotEulerXYZ = Vec3(PI.toFloat() * 0.5f, 0f, 0f)
                )
                for (hz in listOf(-(coverH * 0.5f - 0.022f), (coverH * 0.5f - 0.022f))) {
                    closedSpineGroup.add(GlNode().apply { setPos(0f, 0f, hz); addPart(headbandMesh, endbandMat) })
                    closedSpineGroup.add(GlNode().apply { setPos(0f, 0f, hz + if (hz > 0f) -0.018f else 0.018f); addPart(headTrimMesh, brassMat) })
                }

                // Curved flat satin bookmark ribbon anchored past top spine edge, running full crease onto desk blotter
                if (!isShelfClone) {
                    val ribbonPts = listOf(
                        Vec3(-0.014f, 0.004f, -coverH * 0.5f - 0.12f),
                        Vec3(0f, ct + totalStack * 0.24f, -coverH * 0.5f - 0.005f),
                        Vec3(0f, ct + totalStack * 0.60f, -spec.pageH * 0.49f),
                        Vec3(0f, ct + totalStack * 0.59f, -spec.pageH * 0.26f),
                        Vec3(0f, ct + totalStack * 0.59f, 0f),
                        Vec3(0.015f, ct + totalStack * 0.55f, spec.pageH * 0.48f),
                        Vec3(0.08f, ct + totalStack * 0.25f, spec.pageH * 0.56f),
                        Vec3(0.20f, 0.012f, spec.pageH * 0.68f),
                        Vec3(0.36f, 0.004f, spec.pageH * 0.79f)
                    )
                    val ribMesh = GlMesh.createFlatRibbon(ribbonPts, width = 0.056f, thickness = 0.0055f, tubularSegs = 48, radialSegs = 8)
                    ribbonPivot = GlNode("leather_ribbon").apply {
                        addPart(ribMesh, endbandMat)
                        targetRoot.add(this)
                    }
                }
            }

            BookType.POCKET -> {
                val strapMat = GlMaterial(baseColorHex = 0xD9A05B, roughness = 0.72f, metalness = 0.05f, castShadow = castSh)
                val hingeMat = GlMaterial(baseColorHex = 0x202B22, roughness = 0.74f, metalness = 0.03f, castShadow = false)
                val threadMat = GlMaterial(baseColorHex = 0xEDE3CC, roughness = 0.72f, metalness = 0.02f, castShadow = false)

                if (!isShelfClone) {
                    openGutterGroup = GlNode("pocket_open_gutter").also { targetRoot.add(it) }
                    val grooveMesh = GlMesh.createBox(0.013f, 0.007f, coverH * 0.99f)
                    for (gx in listOf(-spineGap * 0.5f - 0.01f, spineGap * 0.5f + 0.01f)) {
                        openGutterGroup.add(GlNode().apply { setPos(gx, ct + 0.003f, 0f); addPart(grooveMesh, hingeMat) })
                    }
                    val stitchMesh = GlMesh.createCylinder(0.0035f, 0.0035f, 0.072f, 6)
                    for (s in -3..3) {
                        openGutterGroup.add(GlNode().apply {
                            setPos(0f, ct + 0.010f, s * (spec.pageH * 0.12f))
                            setRotX(PI.toFloat() * 0.5f)
                            addPart(stitchMesh, threadMat)
                        })
                    }
                }

                closedSpineDepthScale = 0.13f
                closedSpineGroup = GlNode("pocket_closed_spine").also { targetRoot.add(it) }
                val pocketBarrel = GlMesh.bakeTransform(
                    GlMesh.createCylinder(0.5f, 0.5f, coverH, 28, openEnded = false, thetaStart = PI.toFloat(), thetaLength = PI.toFloat()),
                    rotEulerXYZ = Vec3(PI.toFloat() * 0.5f, 0f, 0f)
                )
                closedSpineGroup.add(GlNode().apply { addPart(pocketBarrel, spineMat) })
                // Inner spine backing sealing the interior seam between barrel and paper block
                closedSpineGroup.add(GlNode().apply {
                    setPos(0.04f, 0f, 0f)
                    addPart(GlMesh.createBox(0.09f, 0.98f, coverH - 0.002f), spineMat)
                })
                // Flush spine hinge wrap lips + clean recessed crease lines matching cover outer edges and coverH
                val hingeWrapMesh = GlMesh.createBox(0.18f, 0.016f, coverH)
                val hingeGrooveMesh = GlMesh.createBox(0.032f, 0.008f, coverH)
                for (signY in listOf(1f, -1f)) {
                    closedSpineGroup.add(GlNode().apply {
                        setPos(0.085f, signY * 0.4945f, 0f)
                        addPart(hingeWrapMesh, spineMat)
                    })
                    closedSpineGroup.add(GlNode().apply {
                        setPos(0.175f, signY * 0.498f, 0f)
                        addPart(hingeGrooveMesh, hingeMat)
                    })
                }

                // Mini cream flat bookmark ribbon anchored past top spine edge, running full crease onto blotter
                if (!isShelfClone) {
                    val ribbonPts = listOf(
                        Vec3(-0.012f, 0.004f, -coverH * 0.5f - 0.09f),
                        Vec3(0f, ct + totalStack * 0.24f, -coverH * 0.5f - 0.004f),
                        Vec3(0f, ct + totalStack * 0.60f, -spec.pageH * 0.485f),
                        Vec3(0f, ct + totalStack * 0.59f, -spec.pageH * 0.25f),
                        Vec3(0f, ct + totalStack * 0.59f, 0f),
                        Vec3(0.012f, ct + totalStack * 0.55f, spec.pageH * 0.48f),
                        Vec3(0.065f, ct + totalStack * 0.22f, spec.pageH * 0.56f),
                        Vec3(0.16f, 0.010f, spec.pageH * 0.66f),
                        Vec3(0.28f, 0.004f, spec.pageH * 0.77f)
                    )
                    val ribMesh = GlMesh.createFlatRibbon(ribbonPts, width = 0.042f, thickness = 0.0045f, tubularSegs = 44, radialSegs = 8)
                    ribbonPivot = GlNode("pocket_ribbon").apply {
                        addPart(ribMesh, threadMat)
                        targetRoot.add(this)
                    }
                }

                // Elastic pen loop attached to outer fore-edge of back cover (right side)
                backCoverPivot.add(GlNode("pocket_pen_loop").apply {
                    setPos(coverW + 0.012f, 0f, -spec.pageH * 0.14f)
                    setEulerXYZ(PI.toFloat() * 0.5f, 0f, -PI.toFloat() * 0.7f)
                    addPart(GlMesh.createTorus(0.042f, 0.009f, 8, 16, PI.toFloat() * 1.4f), strapMat)
                })

                // Open elastic strap resting cleanly around right back cover
                if (!isShelfClone) {
                    openStrapMesh = GlNode("pocket_open_strap").apply {
                        setPos(coverW - 0.14f, -0.001f, 0f)
                        addPart(GlMesh.createBox(0.056f, ct + 0.004f, coverH + 0.014f), strapMat)
                        backCoverPivot.add(this)
                    }
                }

                // Closed elastic strap segments dynamically positioned in updateStackLayout() to hug the exact closed cover height
                val unitBox = GlMesh.createBox(1f, 1f, 1f)
                val strapTopNode = GlNode("pocket_strap_top").apply { addPart(unitBox, strapMat) }
                val strapBottomNode = GlNode("pocket_strap_bottom").apply { addPart(unitBox, strapMat) }
                val strapFrontEdgeNode = GlNode("pocket_strap_front_edge").apply { addPart(unitBox, strapMat) }
                val strapBackEdgeNode = GlNode("pocket_strap_back_edge").apply { addPart(unitBox, strapMat) }
                closedStrapTop = strapTopNode
                closedStrapBottom = strapBottomNode
                closedStrapFrontEdge = strapFrontEdgeNode
                closedStrapBackEdge = strapBackEdgeNode
                closedElasticStrap = GlNode("pocket_closed_strap").apply {
                    visible = isShelfClone
                    add(strapTopNode)
                    add(strapBottomNode)
                    add(strapFrontEdgeNode)
                    add(strapBackEdgeNode)
                    backCoverPivot.add(this)
                }
            }
        }

        // Flipping page dynamic mesh (front & back with vertex bend support)
        val flipSegX = if (topBound) 12 else 28
        val flipSegY = if (topBound) 28 else 12
        val rawFrontPlane = GlMesh.createPlane(spec.pageW, spec.pageH, flipSegX, flipSegY, dynamic = true)
        val rawBackPlane = GlMesh.createPlane(spec.pageW, spec.pageH, flipSegX, flipSegY, dynamic = true)
        val flipFrontOffset = if (topBound) Vec3(0f, 0.003f, spec.pageH * 0.5f) else Vec3(spec.pageW * 0.5f, 0.003f, 0f)
        val flipBackOffset = if (topBound) Vec3(0f, -0.0015f, spec.pageH * 0.5f) else Vec3(spec.pageW * 0.5f, -0.0015f, 0f)

        val bakedFront = GlMesh.bakeTransform(rawFrontPlane, Vec3(-PI.toFloat() * 0.5f, 0f, 0f), flipFrontOffset)
        val flipFrontMesh = GlMesh(bakedFront.positions, bakedFront.normals, bakedFront.uvs, bakedFront.indices, dynamicPositions = true)
        val bakedBack = GlMesh.bakeTransform(rawBackPlane, Vec3(PI.toFloat() * 0.5f, 0f, 0f), flipBackOffset)
        val flipBackMesh = GlMesh(bakedBack.positions, bakedBack.normals, bakedBack.uvs, bakedBack.indices, dynamicPositions = true)

        val flipFrontMat = GlMaterial(baseColorHex = 0xFFFFFF, roughness = 0.90f, metalness = 0.0f, doubleSided = false, castShadow = true)
        val flipBackMat = GlMaterial(baseColorHex = 0xFFFFFF, roughness = 0.90f, metalness = 0.0f, doubleSided = false, texRot180 = !topBound, castShadow = false)

        val flipPivot = GlNode("flip_pivot").apply {
            visible = false
            skipFrustumCull = true
            add(GlNode("flip_front").apply { skipFrustumCull = true; addPart(flipFrontMesh, flipFrontMat) })
            add(GlNode("flip_back").apply { skipFrustumCull = true; addPart(flipBackMesh, flipBackMat) })
            if (!isShelfClone) targetRoot.add(this)
        }

        val parts = BookParts(
            bookType = bType,
            spec = spec,
            topBound = topBound,
            spineGap = spineGap,
            spineNode = spineNode,
            backCoverPivot = backCoverPivot,
            frontCoverPivot = frontCoverPivot,
            frontCoverMeshNode = frontCoverMeshNode,
            leftStackNode = leftStackNode,
            rightStackNode = rightStackNode,
            leftPageNode = leftPageNode,
            rightPageNode = rightPageNode,
            leftPageMat = leftPageMat,
            rightPageMat = rightPageMat,
            paperEdgeMat = paperEdgeMat,
            frontOuterCoverMat = frontOuterCoverMat,
            flipPivot = flipPivot,
            flipFrontMesh = flipFrontMesh,
            flipBackMesh = flipBackMesh,
            flipFrontMat = flipFrontMat,
            flipBackMat = flipBackMat,
            frontBasePos = flipFrontMesh.positions.copyOf(),
            backBasePos = flipBackMesh.positions.copyOf(),
            flipSegX = flipSegX,
            flipSegY = flipSegY,
            spiralAssembly = spiralAssembly,
            spiralHolesL = spiralHolesL,
            spiralHolesR = spiralHolesR,
            spiralRingRadius = spiralRingRadius,
            closedSpineGroup = closedSpineGroup,
            closedSpineDepthScale = closedSpineDepthScale,
            openGutterGroup = openGutterGroup,
            openStrapMesh = openStrapMesh,
            ribbonPivot = ribbonPivot,
            strapBand = closedElasticStrap,
            closedStrapTop = closedStrapTop,
            closedStrapBottom = closedStrapBottom,
            closedStrapFrontEdge = closedStrapFrontEdge,
            closedStrapBackEdge = closedStrapBackEdge,
            ownedTextures = ownedTex
        )

        if (isShelfClone) {
            updateStackLayout(parts, spreadIndex = 0, openFactor = 0f, isSinglePage = false, singlePageIndex = 0)
        }
        return parts
    }

    fun updateStackLayout(parts: BookParts, spreadIndex: Int, openFactor: Float, isSinglePage: Boolean, singlePageIndex: Int) {
        val spec = parts.spec
        val ct = spec.coverThickness
        val stacks = computeStackThicknesses(spreadIndex, BookMath.TOTAL_SPREADS, spec.totalStackThickness)
        val closedRatio = (1f - openFactor).coerceIn(0f, 1f)
        val easedClosed = if (closedRatio < 0.5f) {
            2f * closedRatio * closedRatio
        } else {
            1f - ((-2f * closedRatio + 2f) * (-2f * closedRatio + 2f)) * 0.5f
        }

        if (parts.topBound) {
            val lH = stacks.leftThickness * (1f - easedClosed * 0.5f)
            val rH = stacks.rightThickness * (1f - easedClosed * 0.5f)
            val closedHeight = ct * 2f + lH + rH + 0.006f

            parts.leftStackNode.visible = true
            parts.leftStackNode.setScale(1f, lH, 1f)
            parts.leftStackNode.setPos(0f, ct * 0.5f + lH * 0.5f, -spec.pageH * 0.5f)
            parts.rightStackNode.setScale(1f, rH, 1f)
            parts.rightStackNode.setPos(0f, ct * 0.5f + rH * 0.5f, spec.pageH * 0.5f)

            val lPageY = ct * 0.5f + lH + 0.004f
            val rPageY = ct * 0.5f + rH + 0.004f
            parts.leftPageNode.setPos(0f, lPageY, -spec.pageH * 0.5f)
            parts.rightPageNode.setPos(0f, rPageY, spec.pageH * 0.5f)
            parts.leftPageNode.visible = openFactor > 0.35f
            parts.rightPageNode.visible = openFactor > 0.1f

            parts.spiralHolesL?.setPos(0f, lPageY + 0.001f, 0f)
            parts.spiralHolesR?.setPos(0f, rPageY + 0.001f, 0f)

            val lift = easedClosed * (ct + lH + rH + 0.006f)
            parts.backCoverPivot.setPos(0f, ct * 0.5f, parts.spineGap * 0.5f)
            // +PI lifts the top cover (-Z) UP vertically over the back cover (+Z), mirroring leather journal's -PI around Z
            parts.frontCoverPivot.setRotX(PI.toFloat() * easedClosed)
            parts.frontCoverPivot.setPos(0f, ct * 0.5f + lift, -parts.spineGap * 0.5f + easedClosed * parts.spineGap)
            parts.frontCoverMeshNode.setPos(0f, 0f, -((spec.pageH + spec.coverMarginY) * 0.5f))

            parts.spineNode.visible = easedClosed < 0.85f
            parts.spineNode.setPos(0f, ct * 0.5f, easedClosed * (parts.spineGap * 0.5f))
            parts.spineNode.setScale(1f, 1f, max(0.1f, 1f - easedClosed * 0.8f))

            parts.spiralAssembly?.let { sa ->
                val openMidY = ct * 0.5f + spec.totalStackThickness * 0.5f + 0.004f
                val closedMidY = closedHeight * 0.5f
                val closedRy = closedMidY + 0.014f
                val r = parts.spiralRingRadius
                val dyCover = (closedMidY - ct * 0.5f).coerceIn(0f, closedRy * 0.99f)
                val zAtCover = r * sqrt(max(0f, 1f - (dyCover / closedRy) * (dyCover / closedRy)))
                val closedPosZ = r - zAtCover
                sa.setPos(0f, openMidY + (closedMidY - openMidY) * easedClosed, closedPosZ * easedClosed)
                sa.setScale(1f, 1f + ((closedRy / r) - 1f) * easedClosed, 1f)
            }

            parts.ribbonPivot?.visible = false
            parts.openStrapMesh?.visible = false
            parts.strapBand?.visible = false
            parts.closedSpineGroup?.let { cs ->
                cs.visible = easedClosed > 0.06f
                val h = ct + (closedHeight - ct) * easedClosed
                cs.setPos(0f, h * 0.5f, parts.spineGap * 0.5f)
                cs.setScale(1f, h, 1f)
            }
            parts.openGutterGroup?.visible = false
            return
        }

        // Side-bound book layout (LTR: front cover on left folds over back cover on right)
        val lH = stacks.leftThickness * (1f - easedClosed * 0.5f)
        val rH = stacks.rightThickness * (1f - easedClosed * 0.5f)
        val closedHeight = ct * 2f + lH + rH + 0.006f

        parts.leftStackNode.setScale(1f, lH, 1f)
        parts.leftStackNode.setPos(-spec.pageW * 0.5f, ct * 0.5f + lH * 0.5f, 0f)
        parts.rightStackNode.setScale(1f, rH, 1f)
        parts.rightStackNode.setPos(spec.pageW * 0.5f, ct * 0.5f + rH * 0.5f, 0f)

        val lPageY = ct * 0.5f + lH + 0.004f
        val rPageY = ct * 0.5f + rH + 0.004f
        parts.leftPageNode.setPos(-spec.pageW * 0.5f, lPageY, 0f)
        parts.rightPageNode.setPos(spec.pageW * 0.5f, rPageY, 0f)
        parts.leftPageNode.visible = openFactor > 0.35f
        parts.rightPageNode.visible = openFactor > 0.1f

        parts.spiralHolesL?.setPos(0f, lPageY + 0.001f, 0f)
        parts.spiralHolesR?.setPos(0f, rPageY + 0.001f, 0f)

        val lift = easedClosed * (ct + lH + rH + 0.006f)
        parts.backCoverPivot.setPos(parts.spineGap * 0.5f, ct * 0.5f, 0f)
        parts.frontCoverPivot.setRotZ(-PI.toFloat() * easedClosed)
        parts.frontCoverPivot.setPos(-parts.spineGap * 0.5f + easedClosed * parts.spineGap, ct * 0.5f + lift, 0f)

        parts.spineNode.visible = easedClosed < 0.85f
        parts.spineNode.setPos(easedClosed * (parts.spineGap * 0.5f), ct * 0.5f, 0f)
        parts.spineNode.setScale(max(0.1f, 1f - easedClosed * 0.8f), 1f, 1f)

        parts.spiralAssembly?.let { sa ->
            val openMidY = ct * 0.5f + spec.totalStackThickness * 0.5f + 0.004f
            val closedMidY = closedHeight * 0.5f
            val closedRy = closedMidY + 0.012f
            val r = parts.spiralRingRadius
            val dyCover = (closedMidY - ct * 0.5f).coerceIn(0f, closedRy * 0.99f)
            val xAtCover = r * sqrt(max(0f, 1f - (dyCover / closedRy) * (dyCover / closedRy)))
            val closedPosX = r - xAtCover
            sa.setPos(closedPosX * easedClosed, openMidY + (closedMidY - openMidY) * easedClosed, 0f)
            sa.setScale(1f, 1f + ((closedRy / r) - 1f) * easedClosed, 1f)
        }

        parts.closedSpineGroup?.let { cs ->
            if (parts.bookType == BookType.SPIRAL) {
                cs.visible = easedClosed > 0.06f
                val h = ct + (closedHeight - ct) * easedClosed
                cs.setPos(parts.spineGap * 0.5f, h * 0.5f, 0f)
                cs.setScale(1f, h, 1f)
            } else {
                cs.visible = easedClosed > 0.03f
                val h = ct + (closedHeight - ct) * easedClosed
                cs.setPos(parts.spineGap * 0.5f, h * 0.5f, 0f)
                cs.setScale(parts.closedSpineDepthScale * max(0.08f, easedClosed), h, 1f)
            }
        }

        parts.openGutterGroup?.visible = easedClosed < 0.42f

        val openStrap = parts.openStrapMesh
        val closedStrap = parts.strapBand
        if (closedStrap != null) {
            val coverW = spec.pageW + spec.coverMarginX
            val coverH = spec.pageH + spec.coverMarginY * 2f
            val strapW = 0.056f
            val strapT = 0.008f
            val embed = 0.001f
            val strapX = coverW - 0.14f
            val yBot = -ct * 0.5f
            val yTop = closedHeight - ct * 0.5f
            val zSpan = coverH + (strapT - embed) * 2f
            val edgeH = closedHeight + (strapT - embed) * 2f
            val edgeCenterY = (yTop + yBot) * 0.5f
            val edgeOffsetZ = coverH * 0.5f + strapT * 0.5f - embed

            parts.closedStrapTop?.let {
                it.setPos(strapX, yTop + strapT * 0.5f - embed, 0f)
                it.setScale(strapW, strapT, zSpan)
            }
            parts.closedStrapBottom?.let {
                it.setPos(strapX, yBot - strapT * 0.5f + embed, 0f)
                it.setScale(strapW, strapT, zSpan)
            }
            parts.closedStrapFrontEdge?.let {
                it.setPos(strapX, edgeCenterY, edgeOffsetZ)
                it.setScale(strapW, edgeH, strapT)
            }
            parts.closedStrapBackEdge?.let {
                it.setPos(strapX, edgeCenterY, -edgeOffsetZ)
                it.setScale(strapW, edgeH, strapT)
            }
        }
        val snappedClosed = easedClosed >= 0.96f
        if (openStrap != null && closedStrap != null) {
            openStrap.visible = !snappedClosed
            closedStrap.visible = snappedClosed
        } else {
            closedStrap?.visible = snappedClosed
        }

        parts.ribbonPivot?.visible = easedClosed < 0.65f && !(isSinglePage && singlePageIndex % 2 == 0)
    }

    fun deformFlippingPage(parts: BookParts, progress: Float, spreadIndex: Int = 0) {
        val spec = parts.spec
        val cols = parts.flipSegX + 1
        val rows = parts.flipSegY + 1

        fun applyGrid(base: FloatArray, outPos: FloatArray, outNorm: FloatArray, invertNorm: Boolean) {
            for (iy in 0 until rows) {
                for (ix in 0 until cols) {
                    val idx = iy * cols + ix
                    val bx = base[idx * 3]
                    val by = base[idx * 3 + 1]
                    val bz = base[idx * 3 + 2]
                    val u = if (parts.topBound) (bz / spec.pageH).coerceIn(0f, 1f) else (bx / spec.pageW).coerceIn(0f, 1f)
                    val v = if (parts.topBound) (bx / spec.pageW + 0.5f).coerceIn(0f, 1f) else (bz / spec.pageH + 0.5f).coerceIn(0f, 1f)
                    val def = computePageFlipDeformation(u, v, progress)
                    outPos[idx * 3] = bx
                    outPos[idx * 3 + 1] = by + def.archY
                    outPos[idx * 3 + 2] = bz
                }
            }
            for (iy in 0 until rows) {
                val iy0 = max(0, iy - 1); val iy1 = min(rows - 1, iy + 1)
                for (ix in 0 until cols) {
                    val ix0 = max(0, ix - 1); val ix1 = min(cols - 1, ix + 1)
                    val iL = iy * cols + ix0; val iR = iy * cols + ix1
                    val iU = iy0 * cols + ix; val iD = iy1 * cols + ix
                    val tx = Vec3(outPos[iR * 3] - outPos[iL * 3], outPos[iR * 3 + 1] - outPos[iL * 3 + 1], outPos[iR * 3 + 2] - outPos[iL * 3 + 2])
                    val tz = Vec3(outPos[iD * 3] - outPos[iU * 3], outPos[iD * 3 + 1] - outPos[iU * 3 + 1], outPos[iD * 3 + 2] - outPos[iU * 3 + 2])
                    var n = tz.cross(tx)
                    val len = sqrt(n.x * n.x + n.y * n.y + n.z * n.z).coerceAtLeast(1e-5f)
                    n = n * (1f / len)
                    if (invertNorm) n *= -1f
                    val idx = iy * cols + ix
                    outNorm[idx * 3] = n.x; outNorm[idx * 3 + 1] = n.y; outNorm[idx * 3 + 2] = n.z
                }
            }
        }

        val centerDef = computePageFlipDeformation(0.5f, 0.5f, progress)
        val stacks = computeStackThicknesses(spreadIndex, BookMath.TOTAL_SPREADS, spec.totalStackThickness)
        val stackY = spec.coverThickness * 0.5f + max(stacks.leftThickness, stacks.rightThickness) + 0.012f
        if (parts.topBound) {
            parts.flipPivot.setPos(0f, stackY, parts.spineGap * 0.5f)
            parts.flipPivot.setRotX(-centerDef.angle)
        } else {
            parts.flipPivot.setPos(parts.spineGap * 0.5f, stackY, 0f)
            parts.flipPivot.setRotZ(centerDef.angle)
        }

        val fPos = FloatArray(parts.frontBasePos.size)
        val fNorm = FloatArray(parts.frontBasePos.size)
        applyGrid(parts.frontBasePos, fPos, fNorm, invertNorm = false)
        parts.flipFrontMesh.updateDynamicPositionsNormals(fPos, fNorm)

        val bPos = FloatArray(parts.backBasePos.size)
        val bNorm = FloatArray(parts.backBasePos.size)
        applyGrid(parts.backBasePos, bPos, bNorm, invertNorm = false)
        parts.flipBackMesh.updateDynamicPositionsNormals(bPos, bNorm)
    }

    fun updateEdgePaperTone(parts: BookParts, tone: PaperTone, timeOfDay: TimeOfDay) {
        val tex = GlTextureUtils.uploadBitmap(ProceduralTextures.createPaperEdgeBitmap(tone, timeOfDay == TimeOfDay.NIGHT), repeat = true)
        val oldTex = parts.paperEdgeMat.textureId
        parts.paperEdgeMat.textureId = tex
        parts.ownedTextures.add(tex)
        if (oldTex != 0) {
            GlTextureUtils.deleteTexture(oldTex)
            parts.ownedTextures.remove(oldTex)
        }
    }
}

class HandToolRig {
    val root = GlNode("hand_tool_root").apply { visible = false }
    val nibCursorNode = GlNode("nib_cursor").apply { visible = false; renderOrder = 6 }

    private val pencilGroup = GlNode("hand_pencil")
    private val eraserGroup = GlNode("hand_eraser")
    private lateinit var bodyPaintMat: GlMaterial
    private lateinit var corePaintMat: GlMaterial
    private lateinit var nibRingMat: GlMaterial
    private var showPencilModel = true

    fun build() {
        pencilGroup.clearChildren()
        pencilGroup.parts.clear()
        eraserGroup.clearChildren()
        eraserGroup.parts.clear()
        root.clearChildren()
        root.parts.clear()
        nibCursorNode.clearChildren()
        nibCursorNode.parts.clear()

        // Match GitHub reference hand pencil geometry & materials exactly (gold ferrule, tinted shaft & lead)
        bodyPaintMat = GlMaterial(baseColorHex = 0x262422, roughness = 0.45f, metalness = 0.06f)
        corePaintMat = GlMaterial(baseColorHex = 0x262422, roughness = 0.40f, metalness = 0.20f)
        val woodMat = GlMaterial(baseColorHex = 0xE3C397, roughness = 0.78f)
        val ferruleMat = GlMaterial(baseColorHex = 0xD4AF37, roughness = 0.22f, metalness = 0.90f)
        val endEraserMat = GlMaterial(baseColorHex = 0xE4928A, roughness = 0.82f)

        pencilGroup.add(GlNode().apply { setPos(0f, 0.0275f, 0f); addPart(GlMesh.createCylinder(0.011f, 0f, 0.055f, 10), corePaintMat) })
        pencilGroup.add(GlNode().apply { setPos(0f, 0.125f, 0f); addPart(GlMesh.createCylinder(0.032f, 0.011f, 0.14f, 12), woodMat) })
        pencilGroup.add(GlNode().apply { setPos(0f, 0.785f, 0f); addPart(GlMesh.createCylinder(0.032f, 0.032f, 1.18f, 6), bodyPaintMat) })
        pencilGroup.add(GlNode().apply { setPos(0f, 1.415f, 0f); addPart(GlMesh.createCylinder(0.033f, 0.033f, 0.085f, 12), ferruleMat) })
        pencilGroup.add(GlNode().apply { setPos(0f, 1.49f, 0f); addPart(GlMesh.createCylinder(0.030f, 0.030f, 0.065f, 12), endEraserMat) })
        root.add(pencilGroup)

        // Match GitHub reference A4-anchored eraser dimensions (2.1 x 4.6 x 1.1 cm) with paper-thin open-ended sleeve extending flush to the rear edge so only the rear face shows rubber
        val eraserScaleU = BookMath.BOOK_SPECS.getValue(BookType.LEATHER).pageH / 0.297f
        val rubberW = 0.021f * eraserScaleU
        val rubberH = 0.046f * eraserScaleU
        val rubberD = 0.011f * eraserScaleU
        val tipExpose = 0.0115f * eraserScaleU
        val sleeveH = rubberH - tipExpose
        val sleevePad = 0.00022f * eraserScaleU
        val rubberMat = GlMaterial(baseColorHex = 0xE68F88, roughness = 0.86f)
        val sleeveMat = GlMaterial(
            baseColorHex = 0x3B4252,
            roughness = 0.65f,
            doubleSided = true,
            polygonOffset = true,
            castShadow = false
        )
        eraserGroup.add(GlNode().apply {
            setPos(0f, rubberH * 0.5f, 0f)
            addPart(GlMesh.createBox(rubberW, rubberH, rubberD), rubberMat)
        })
        eraserGroup.add(GlNode().apply {
            setPos(0f, tipExpose + sleeveH * 0.5f, 0f)
            addPart(GlMesh.createBox(rubberW + sleevePad, sleeveH, rubberD + sleevePad, openEnded = true), sleeveMat)
        })
        root.add(eraserGroup)

        nibRingMat = GlMaterial(baseColorHex = 0x262422, alpha = 0.72f, unlit = true, isTransparent = true, depthWrite = false, doubleSided = true, castShadow = false, receiveShadow = false)
        nibCursorNode.setRotX(-PI.toFloat() * 0.5f)
        nibCursorNode.addPart(GlMesh.createRing(0.012f, 0.021f, 24), nibRingMat)
    }

    fun setStyle(tool: ToolType, showHandPencil: Boolean, colorHex: Int, brushSize: Float, grade: PencilGrade) {
        showPencilModel = showHandPencil
        if (!::corePaintMat.isInitialized || !::bodyPaintMat.isInitialized || !::nibRingMat.isInitialized) return
        corePaintMat.baseColorHex = colorHex
        bodyPaintMat.baseColorHex = colorHex
        pencilGroup.visible = tool == ToolType.PENCIL
        eraserGroup.visible = tool == ToolType.ERASER

        nibRingMat.baseColorHex = if (tool == ToolType.ERASER) 0xE25555 else colorHex
        val s = if (tool == ToolType.ERASER) max(0.8f, brushSize * 0.38f) else max(0.55f, brushSize * grade.widthMultiplier * 0.20f)
        nibCursorNode.setScale(s)
    }

    fun updateAt(worldPos: Vec3?, tool: ToolType, isWriting: Boolean, camPos: Vec3, camTarget: Vec3, camUp: Vec3) {
        if (worldPos == null || !isWriting || tool == ToolType.CAMERA) {
            nibCursorNode.visible = false
            root.visible = false
            return
        }
        nibCursorNode.setPos(worldPos.x, worldPos.y + 0.004f, worldPos.z)
        nibCursorNode.visible = true

        if (!showPencilModel) {
            root.visible = false
            return
        }
        root.visible = true
        val lift = 0.002f
        val tipPos = Vec3(worldPos.x, worldPos.y + lift, worldPos.z)
        root.setPos(tipPos.x, tipPos.y, tipPos.z)
        // Lock horizontal orientation (world-Y yaw + horizontal screen-perspective lock) while vertical tilt stays unlocked
        val degToRad = (PI / 180.0).toFloat()
        val dx = camPos.x - camTarget.x
        val dz = camPos.z - camTarget.z
        val horizDistSq = dx * dx + dz * dz
        val camYaw = if (horizDistSq > 1e-4f) kotlin.math.atan2(dx, dz) else 0f
        val horizLockQ = Quat.fromEulerXYZ(0f, camYaw, 0f)
        val baseTiltQ = Quat.fromEulerXYZ(30f * degToRad, 25f * degToRad, -15f * degToRad)
        val baseQ = horizLockQ * baseTiltQ
        val baseDir = baseQ.rotateVec3(Vec3(0f, 1f, 0f))
        val lockedDir = computePerspectiveLockedToolDir(baseDir, tipPos, camPos, camTarget, camUp)
        val alignQ = Quat.fromUnitVectors(baseDir, lockedDir)
        root.quaternion = alignQ * baseQ
    }

    fun release() {
        root.releaseMeshesRecursive()
        nibCursorNode.releaseMeshesRecursive()
    }
}
