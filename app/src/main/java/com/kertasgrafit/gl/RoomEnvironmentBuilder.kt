package com.kertasgrafit.gl

import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.engine.BookMath.RoomDims
import com.kertasgrafit.engine.BookMath.m
import com.kertasgrafit.engine.ProceduralTextures
import com.kertasgrafit.engine.Vec2
import com.kertasgrafit.engine.Vec3
import com.kertasgrafit.model.BookType
import com.kertasgrafit.model.TimeOfDay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class RoomEnvironmentBuilder {
    val root = GlNode("roomEnvironment")

    private val ownedTextures = ArrayList<Int>()
    private var daySkyTex = 0
    private var nightSkyTex = 0

    private lateinit var skyDomeMat: GlMaterial
    private lateinit var moonMat: GlMaterial
    private lateinit var grassMat: GlMaterial
    private lateinit var switchLeftRockerMat: GlMaterial
    private lateinit var switchRightRockerMat: GlMaterial
    private lateinit var deskPlankMat: GlMaterial

    private lateinit var moonNode: GlNode
    private lateinit var leftSashPivot: GlNode
    private lateinit var rightSashPivot: GlNode
    private lateinit var leftRockerPivot: GlNode
    private lateinit var rightRockerPivot: GlNode

    private val shelfBooks = EnumMapPlaceholder()
    var outletPlugTipWorld: Vec3 = Vec3(m(-0.40f) - m(0.036f), RoomDims.floorY + m(0.36f) - m(0.05f), RoomDims.frontWallZ + m(0.018f) + m(0.034f))
        private set
    val deskBaseMat: GlMaterial get() = deskPlankMat

    fun build(shelfBookNodes: Map<BookType, GlNode>): GlNode {
        ownedTextures.clear()
        root.clearChildren()
        root.parts.clear()
        shelfBooks.clear()

        val woodTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createWoodColorBitmap(512), repeat = true)
        val floorTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createFloorWoodBitmap(512), repeat = true)
        val carpetTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createCarpetBitmap(), repeat = false)
        val grassTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createGrassBitmap(512), repeat = true)
        daySkyTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createSkyBackdropBitmap(TimeOfDay.DAY), repeat = false)
        nightSkyTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createSkyBackdropBitmap(TimeOfDay.NIGHT), repeat = false)
        ownedTextures.addAll(listOf(woodTex, floorTex, carpetTex, grassTex, daySkyTex, nightSkyTex))

        deskPlankMat = GlMaterial(baseColorHex = 0xFFFFFF, textureId = woodTex, texRepeat = Vec2(1.66f, 0.94f), roughness = 0.56f, metalness = 0.04f)
        val roomWoodMat = deskPlankMat.copy().apply { excludeSpotLight = true }
        val tableFrameMat = GlMaterial(baseColorHex = 0xDFDFDF, textureId = woodTex, texRepeat = Vec2(0.5f, 1.4f), roughness = 0.72f, metalness = 0.04f, excludeSpotLight = true)
        val darkBrownWoodMat = GlMaterial(baseColorHex = 0x623D2A, textureId = woodTex, texRepeat = Vec2(0.9f, 1.6f), roughness = 0.48f, metalness = 0.04f, excludeSpotLight = true)
        val darkBrownTrimMat = GlMaterial(baseColorHex = 0x2C1910, roughness = 0.52f, metalness = 0.06f, excludeSpotLight = true)
        val darkBrownInteriorMat = GlMaterial(baseColorHex = 0x523222, textureId = woodTex, texRepeat = Vec2(0.9f, 1.6f), roughness = 0.56f, metalness = 0.03f, excludeSpotLight = true)
        val cabinetGlassMat = GlMaterial(baseColorHex = 0xDFF1FC, roughness = 0.06f, metalness = 0.08f, alpha = 0.25f, isTransparent = true, doubleSided = true, depthWrite = false, castShadow = false, excludeSpotLight = true)
        val doorWoodMat = GlMaterial(baseColorHex = 0x7B523B, textureId = woodTex, texRepeat = Vec2(0.95f, 1.9f), roughness = 0.68f, metalness = 0.01f, excludeSpotLight = true)
        val doorPanelRecessMat = GlMaterial(baseColorHex = 0x3B2416, roughness = 0.92f, metalness = 0.0f, excludeSpotLight = true)
        val brassHandleMat = GlMaterial(baseColorHex = 0xC9A15A, roughness = 0.24f, metalness = 0.88f, excludeSpotLight = true)
        val wallMat = GlMaterial(baseColorHex = 0xDFD8CE, roughness = 0.96f, metalness = 0.0f, specularStrength = 0.0f, castShadow = false, excludeSpotLight = true)
        val extWallMat = GlMaterial(baseColorHex = 0xDFD8CE, roughness = 0.96f, metalness = 0.0f, specularStrength = 0.0f, castShadow = true, excludeSpotLight = true)
        val trimMat = GlMaterial(baseColorHex = 0xEAE4DB, roughness = 0.88f, metalness = 0.0f, specularStrength = 0.0f, castShadow = false, excludeSpotLight = true)
        val metalMat = GlMaterial(baseColorHex = 0x22252A, roughness = 0.46f, metalness = 0.16f, excludeSpotLight = true)
        val floorMat = GlMaterial(baseColorHex = 0xFFFFFF, textureId = floorTex, texRepeat = Vec2(5f, 5f), roughness = 0.86f, metalness = 0.0f, specularStrength = 0.12f, castShadow = false, excludeSpotLight = true)

        buildDesk(tableFrameMat)
        buildRoomShell(wallMat, extWallMat, trimMat, metalMat, floorMat)
        buildVents(metalMat, darkBrownTrimMat, darkBrownWoodMat)
        buildWindow(metalMat)
        buildChair(roomWoodMat)
        buildWardrobe(darkBrownWoodMat, darkBrownTrimMat, darkBrownInteriorMat, cabinetGlassMat, brassHandleMat)
        buildBookshelf(roomWoodMat, shelfBookNodes)
        buildRearDoor(doorWoodMat, doorPanelRecessMat, darkBrownWoodMat, darkBrownTrimMat, brassHandleMat)
        buildOutletAndSwitch()
        buildCarpet(carpetTex)
        buildOutdoor(grassTex)

        return root
    }

    private fun buildDesk(tableFrameMat: GlMaterial) {
        // Exact GitHub RectangularDesk + UnderDeskRack (roomEnvironment.ts lines 530-622)
        val g = GlNode("desk").also { root.add(it) }
        val deskW = RoomDims.deskW
        val deskD = RoomDims.deskD
        val deskH = RoomDims.deskThickness
        val floorY = RoomDims.floorY

        g.add(GlNode("desk_top").apply {
            setPos(0f, -deskH * 0.5f, 0f)
            addPart(GlMesh.createBox(deskW, deskH, deskD), deskPlankMat)
            hitTag = "desk"
            hitHalfExtents = Vec3(deskW * 0.5f, deskH * 0.5f, deskD * 0.5f)
        })

        // 4 solid aprons under tabletop
        val apronH = m(0.06f)
        val apronW = deskW - m(0.09f)
        val apronD = deskD - m(0.08f)
        val apronY = -deskH - apronH * 0.5f
        val apronT = m(0.02f)
        val fbApronMesh = GlMesh.createBox(apronW, apronH, apronT)
        val lrApronMesh = GlMesh.createBox(apronT, apronH, apronD - apronT * 2f)
        g.add(GlNode().apply { setPos(0f, apronY, apronD * 0.5f - apronT * 0.5f); addPart(fbApronMesh, tableFrameMat) })
        g.add(GlNode().apply { setPos(0f, apronY, -apronD * 0.5f + apronT * 0.5f); addPart(fbApronMesh, tableFrameMat) })
        g.add(GlNode().apply { setPos(-apronW * 0.5f + apronT * 0.5f, apronY, 0f); addPart(lrApronMesh, tableFrameMat) })
        g.add(GlNode().apply { setPos(apronW * 0.5f - apronT * 0.5f, apronY, 0f); addPart(lrApronMesh, tableFrameMat) })

        // 4 corner square legs (4.8 cm)
        val legH = -deskH - floorY
        val legW = m(0.048f)
        val legMesh = GlMesh.createBox(legW, legH, legW)
        val legOffsets = listOf(
            Vec2(-apronW * 0.5f + legW * 0.5f, -apronD * 0.5f + legW * 0.5f),
            Vec2(apronW * 0.5f - legW * 0.5f, -apronD * 0.5f + legW * 0.5f),
            Vec2(-apronW * 0.5f + legW * 0.5f, apronD * 0.5f - legW * 0.5f),
            Vec2(apronW * 0.5f - legW * 0.5f, apronD * 0.5f - legW * 0.5f)
        )
        legOffsets.forEach { o ->
            g.add(GlNode("desk_leg").apply {
                setPos(o.x, floorY + legH * 0.5f, o.y)
                addPart(legMesh, tableFrameMat)
            })
        }

        // Under-desk wooden rack: 2-tier open right side rack + slim rear upper shelf (center knee bay clear)
        val rackGroup = GlNode("under_desk_rack").also { g.add(it) }
        val rackDividerX = m(0.26f)
        val rightInnerLegX = apronW * 0.5f - legW * 0.5f
        val rackSpanW = rightInnerLegX - rackDividerX - legW * 0.35f
        val rackCenterX = rackDividerX + rackSpanW * 0.5f + m(0.012f)
        val rackD = apronD - m(0.055f)
        val innerPostH = -deskH - apronH - floorY
        val innerPostMesh = GlMesh.createBox(m(0.03f), innerPostH, m(0.03f))
        rackGroup.add(GlNode().apply {
            setPos(rackDividerX, floorY + innerPostH * 0.5f, apronD * 0.5f - m(0.036f))
            addPart(innerPostMesh, tableFrameMat)
        })
        rackGroup.add(GlNode().apply {
            setPos(rackDividerX, floorY + innerPostH * 0.5f, -apronD * 0.5f + m(0.036f))
            addPart(innerPostMesh, tableFrameMat)
        })

        val sideShelfMesh = GlMesh.createBox(rackSpanW, m(0.022f), rackD)
        for (sy in listOf(floorY + m(0.15f), floorY + m(0.40f))) {
            rackGroup.add(GlNode().apply {
                setPos(rackCenterX, sy, 0f)
                addPart(sideShelfMesh, tableFrameMat)
            })
        }
        val backRailMesh = GlMesh.createBox(rackSpanW, m(0.03f), m(0.016f))
        rackGroup.add(GlNode().apply {
            setPos(rackCenterX, floorY + m(0.428f), -rackD * 0.5f + m(0.008f))
            addPart(backRailMesh, tableFrameMat)
        })
        rackGroup.add(GlNode().apply {
            setPos(rackCenterX, floorY + m(0.178f), -rackD * 0.5f + m(0.008f))
            addPart(backRailMesh, tableFrameMat)
        })

        // Slim upper under-desk book/tray shelf recessed at rear under apron
        val cubbyW = rackDividerX - (-apronW * 0.5f + legW)
        val cubbyD = m(0.24f)
        val cubbyY = -deskH - apronH - m(0.085f)
        val cubbyCenterX = (-apronW * 0.5f + legW + rackDividerX) * 0.5f
        val cubbyZ = -apronD * 0.5f + cubbyD * 0.5f + m(0.024f)
        rackGroup.add(GlNode().apply {
            setPos(cubbyCenterX, cubbyY, cubbyZ)
            addPart(GlMesh.createBox(cubbyW, m(0.02f), cubbyD), tableFrameMat)
        })
        val bracketMesh = GlMesh.createBox(m(0.02f), m(0.085f), cubbyD)
        rackGroup.add(GlNode().apply {
            setPos(-apronW * 0.5f + legW * 0.6f, cubbyY + m(0.0425f), cubbyZ)
            addPart(bracketMesh, tableFrameMat)
        })
        rackGroup.add(GlNode().apply {
            setPos(rackDividerX - m(0.01f), cubbyY + m(0.0425f), cubbyZ)
            addPart(bracketMesh, tableFrameMat)
        })
    }

    private fun buildRoomShell(wallMat: GlMaterial, extWallMat: GlMaterial, trimMat: GlMaterial, metalMat: GlMaterial, floorMat: GlMaterial) {
        val roomW = RoomDims.rightWallX - RoomDims.leftWallX
        val roomD = RoomDims.rearWallZ - RoomDims.frontWallZ
        val roomH = RoomDims.ceilingY - RoomDims.floorY
        val wallZMid = (RoomDims.frontWallZ + RoomDims.rearWallZ) * 0.5f
        val wallYMid = (RoomDims.floorY + RoomDims.ceilingY) * 0.5f
        val wallT = m(0.08f)

        // Floor & Ceiling
        root.add(GlNode("floor").apply {
            setPos(0f, RoomDims.floorY, wallZMid)
            setRotX(-PI.toFloat() * 0.5f)
            addPart(GlMesh.createPlane(m(4.4f), m(4.4f)), floorMat)
        })
        root.add(GlNode("ceiling").apply {
            setPos(0f, RoomDims.ceilingY, wallZMid)
            setRotX(PI.toFloat() * 0.5f)
            addPart(GlMesh.createPlane(roomW, roomD), wallMat)
        })

        // Left & Right Walls + Baseboard (right wall and front window wall cast shadows outward onto outdoor lawn)
        val sideWallMesh = GlMesh.createBox(wallT, roomH, roomD)
        root.add(GlNode("left_wall").apply { setPos(RoomDims.leftWallX - wallT * 0.5f, wallYMid, wallZMid); addPart(sideWallMesh, wallMat) })
        root.add(GlNode("right_wall").apply { setPos(RoomDims.rightWallX + wallT * 0.5f, wallYMid, wallZMid); addPart(sideWallMesh, extWallMat) })

        val sideSkirt = GlMesh.createBox(m(0.014f), m(0.085f), roomD)
        root.add(GlNode().apply { setPos(RoomDims.leftWallX + m(0.007f), RoomDims.floorY + m(0.0425f), wallZMid); addPart(sideSkirt, trimMat) })
        root.add(GlNode().apply { setPos(RoomDims.rightWallX - m(0.007f), RoomDims.floorY + m(0.0425f), wallZMid); addPart(sideSkirt, trimMat) })

        // Front wall with window & vent cutouts
        fun addWallBox(w: Float, h: Float, x: Float, y: Float, z: Float, mat: GlMaterial = wallMat) {
            if (w <= 0.001f || h <= 0.001f) return
            root.add(GlNode().apply { setPos(x, y, z); addPart(GlMesh.createBox(w, h, wallT), mat) })
        }
        val fZ = RoomDims.frontWallZ - wallT * 0.5f
        addWallBox(roomW, RoomDims.winMinY - RoomDims.floorY, 0f, (RoomDims.floorY + RoomDims.winMinY) * 0.5f, fZ, extWallMat)
        addWallBox(roomW, RoomDims.ventMinY - RoomDims.winMaxY, 0f, (RoomDims.winMaxY + RoomDims.ventMinY) * 0.5f, fZ, extWallMat)
        addWallBox(roomW, RoomDims.ceilingY - RoomDims.ventMaxY, 0f, (RoomDims.ventMaxY + RoomDims.ceilingY) * 0.5f, fZ, extWallMat)
        val sideFrontW = RoomDims.rightWallX - RoomDims.winHalfW
        val frontSideH = RoomDims.winMaxY - RoomDims.winMinY
        addWallBox(sideFrontW, frontSideH, -RoomDims.winHalfW - sideFrontW * 0.5f, (RoomDims.winMinY + RoomDims.winMaxY) * 0.5f, fZ, extWallMat)
        addWallBox(sideFrontW, frontSideH, RoomDims.winHalfW + sideFrontW * 0.5f, (RoomDims.winMinY + RoomDims.winMaxY) * 0.5f, fZ, extWallMat)
        addWallBox(sideFrontW, RoomDims.ventHeight, -RoomDims.winHalfW - sideFrontW * 0.5f, (RoomDims.ventMinY + RoomDims.ventMaxY) * 0.5f, fZ, extWallMat)
        addWallBox(sideFrontW, RoomDims.ventHeight, RoomDims.winHalfW + sideFrontW * 0.5f, (RoomDims.ventMinY + RoomDims.ventMaxY) * 0.5f, fZ, extWallMat)
        root.add(GlNode().apply { setPos(0f, RoomDims.floorY + m(0.0425f), RoomDims.frontWallZ + m(0.007f)); addPart(GlMesh.createBox(roomW, m(0.085f), m(0.014f)), trimMat) })

        // Rear wall with door + symmetrical transom vent cutout (both 86 cm wide, centered at x = 0)
        val rZ = RoomDims.rearWallZ + wallT * 0.5f
        val doorHalfW = m(0.43f)
        val doorMaxY = RoomDims.floorY + m(2.05f)
        val rearSideW = RoomDims.rightWallX - doorHalfW
        val rearSideCenterX = doorHalfW + rearSideW * 0.5f
        addWallBox(rearSideW, doorMaxY - RoomDims.floorY, -rearSideCenterX, (RoomDims.floorY + doorMaxY) * 0.5f, rZ)
        addWallBox(rearSideW, doorMaxY - RoomDims.floorY, rearSideCenterX, (RoomDims.floorY + doorMaxY) * 0.5f, rZ)
        addWallBox(roomW, RoomDims.ventMinY - doorMaxY, 0f, (doorMaxY + RoomDims.ventMinY) * 0.5f, rZ)
        addWallBox(roomW, RoomDims.ceilingY - RoomDims.ventMaxY, 0f, (RoomDims.ventMaxY + RoomDims.ceilingY) * 0.5f, rZ)
        addWallBox(rearSideW, RoomDims.ventHeight, -rearSideCenterX, (RoomDims.ventMinY + RoomDims.ventMaxY) * 0.5f, rZ)
        addWallBox(rearSideW, RoomDims.ventHeight, rearSideCenterX, (RoomDims.ventMinY + RoomDims.ventMaxY) * 0.5f, rZ)

        // Rear baseboards (window sill is built inside JoinedVerticalDualWindow)
        val rSkirt = GlMesh.createBox(rearSideW, m(0.085f), m(0.014f))
        root.add(GlNode().apply { setPos(-rearSideCenterX, RoomDims.floorY + m(0.0425f), RoomDims.rearWallZ - m(0.007f)); addPart(rSkirt, trimMat) })
        root.add(GlNode().apply { setPos(rearSideCenterX, RoomDims.floorY + m(0.0425f), RoomDims.rearWallZ - m(0.007f)); addPart(rSkirt, trimMat) })
    }

    private fun buildVents(metalMat: GlMaterial, rearFrameMat: GlMaterial, rearSlatMat: GlMaterial) {
        // Exact GitHub buildTransomVent design (src/roomEnvironment.ts)
        val frontSlatMat = GlMaterial(baseColorHex = 0x2D3137, roughness = 0.44f, metalness = 0.14f, excludeSpotLight = true)
        val cavityMat = GlMaterial(
            baseColorHex = 0x0F1216,
            roughness = 0.98f,
            metalness = 0.0f,
            specularStrength = 0.0f,
            doubleSided = true,
            castShadow = false,
            excludeSpotLight = true
        )
        val wallT = m(0.08f)
        val frameT = m(0.026f)
        val frameD = wallT + m(0.022f)
        val midW = m(0.024f)
        val ventH = RoomDims.ventHeight
        val centerY = (RoomDims.ventMinY + RoomDims.ventMaxY) * 0.5f

        fun addVent(
            ventW: Float,
            z: Float,
            isRear: Boolean,
            frameMat: GlMaterial,
            slatMat: GlMaterial
        ) {
            val g = GlNode(if (isRear) "rear_vent" else "front_vent").apply { setPos(0f, centerY, z); root.add(this) }
            val topSpanW = if (isRear) ventW else ventW + m(0.036f)
            // Rear vent outer frame aligns identically with GitHub RearWallDoor outer frame (86 cm, ±0.430 m)
            val sideSpanW = ventW
            val topMesh = GlMesh.createBox(topSpanW, frameT, frameD)
            val sideMesh = GlMesh.createBox(frameT, ventH - frameT * 2f, frameD)
            g.add(GlNode().apply { setPos(0f, ventH * 0.5f - frameT * 0.5f, 0f); addPart(topMesh, frameMat) })
            g.add(GlNode().apply { setPos(0f, -ventH * 0.5f + frameT * 0.5f, 0f); addPart(topMesh, frameMat) })
            g.add(GlNode().apply { setPos(-sideSpanW * 0.5f + frameT * 0.5f, 0f, 0f); addPart(sideMesh, frameMat) })
            g.add(GlNode().apply { setPos(sideSpanW * 0.5f - frameT * 0.5f, 0f, 0f); addPart(sideMesh, frameMat) })
            // Center vertical mid-mullion dividing transom vent into twin symmetrical bays
            g.add(GlNode().apply { setPos(0f, 0f, 0f); addPart(GlMesh.createBox(midW, ventH - frameT * 2f, frameD * 0.86f), frameMat) })

            val usableH = ventH - frameT * 2f
            val bayW = (sideSpanW - frameT * 2f - midW) * 0.5f
            val slatCount = RoomDims.ventSlatCount
            val slatMesh = GlMesh.createBox(bayW - m(0.004f), m(0.011f), m(0.068f))
            for (side in listOf(-1f, 1f)) {
                val bayX = side * (midW * 0.5f + bayW * 0.5f)
                for (i in 0 until slatCount) {
                    val sy = -usableH * 0.5f + ((i + 0.5f) / slatCount) * usableH
                    g.add(GlNode().apply {
                        setPos(bayX, sy, 0f)
                        setRotX(if (isRear) -0.58f else 0.58f)
                        addPart(slatMesh, slatMat)
                    })
                }
            }
            if (isRear) {
                // Protruding top cornice cap matching GitHub RearWallDoor corniceCap (92.8 cm wide, 2.6 cm tall, 6.0 cm deep, 1.4 cm proud)
                val crownW = ventW + m(0.068f)
                val crownH = m(0.026f)
                val crownD = m(0.060f)
                val crownFrontZ = -frameD * 0.5f - m(0.014f)
                g.add(GlNode("rear_vent_crown").apply {
                    setPos(0f, ventH * 0.5f + crownH * 0.5f, crownFrontZ + crownD * 0.5f)
                    addPart(GlMesh.createBox(crownW, crownH, crownD), frameMat)
                })

                // Deep recessed open-front dark airway cavity matching GitHub's THREE.BackSide 16 cm box
                val cw = ventW - m(0.012f)
                val ch = ventH - m(0.012f)
                val cd = m(0.16f)
                val zFront = wallT * 0.5f - m(0.005f)
                val zCenter = zFront + cd * 0.5f
                g.add(GlNode().apply { setPos(0f, 0f, zFront + cd); setRotY(PI.toFloat()); addPart(GlMesh.createPlane(cw, ch), cavityMat) })
                g.add(GlNode().apply { setPos(0f, ch * 0.5f, zCenter); setRotX(PI.toFloat() * 0.5f); addPart(GlMesh.createPlane(cw, cd), cavityMat) })
                g.add(GlNode().apply { setPos(0f, -ch * 0.5f, zCenter); setRotX(-PI.toFloat() * 0.5f); addPart(GlMesh.createPlane(cw, cd), cavityMat) })
                g.add(GlNode().apply { setPos(-cw * 0.5f, 0f, zCenter); setRotY(PI.toFloat() * 0.5f); addPart(GlMesh.createPlane(cd, ch), cavityMat) })
                g.add(GlNode().apply { setPos(cw * 0.5f, 0f, zCenter); setRotY(-PI.toFloat() * 0.5f); addPart(GlMesh.createPlane(cd, ch), cavityMat) })
            }
        }
        val frontCenterZ = RoomDims.frontWallZ - wallT * 0.5f
        val rearCenterZ = RoomDims.rearWallZ + wallT * 0.5f
        val rearDoorW = m(0.86f)
        // Front window vent: 100 x 36 cm; Rear door vent: 86 x 36 cm (open recessed airway)
        addVent(RoomDims.winHalfW * 2f, frontCenterZ, false, metalMat, frontSlatMat)
        addVent(rearDoorW, rearCenterZ, true, rearFrameMat, rearSlatMat)
    }

    private fun buildWindow(outerFrameMat: GlMaterial) {
        // Imported from GitHub reference: JoinedVerticalDualWindow + buildCasementSash (100 x 130 cm, 2x4 slim grid mullions)
        val sashMat = GlMaterial(baseColorHex = 0x2D3137, roughness = 0.44f, metalness = 0.14f, excludeSpotLight = true)
        val handleMat = GlMaterial(baseColorHex = 0xC7CCD1, roughness = 0.28f, metalness = 0.80f, excludeSpotLight = true)
        val glassMat = GlMaterial(
            baseColorHex = 0xDCF0FF,
            roughness = 0.08f,
            metalness = 0.08f,
            alpha = 0.12f,
            isTransparent = true,
            doubleSided = true,
            depthWrite = false,
            castShadow = false,
            excludeSpotLight = true
        )

        val wallT = m(0.08f)
        val frontCenterZ = RoomDims.frontWallZ - wallT * 0.5f
        val openW = RoomDims.winHalfW * 2f
        val winH = RoomDims.winMaxY - RoomDims.winMinY
        val winMidY = (RoomDims.winMinY + RoomDims.winMaxY) * 0.5f
        val frameDepth = wallT + m(0.02f)

        val g = GlNode("window").apply { setPos(0f, 0f, 0f); root.add(this) }

        val sillH = m(0.022f)
        g.add(GlNode("win_sill").apply {
            setPos(0f, RoomDims.winMinY + sillH * 0.5f, frontCenterZ + m(0.015f))
            addPart(GlMesh.createBox(openW + m(0.07f), sillH, wallT + m(0.05f)), outerFrameMat)
        })
        g.add(GlNode("win_top_frame").apply {
            setPos(0f, RoomDims.winMaxY - m(0.008f), frontCenterZ)
            addPart(GlMesh.createBox(openW + m(0.04f), m(0.026f), frameDepth), outerFrameMat)
        })
        val jambMesh = GlMesh.createBox(m(0.026f), winH, frameDepth)
        g.add(GlNode("win_left_jamb").apply {
            setPos(-RoomDims.winHalfW + m(0.008f), winMidY, frontCenterZ)
            addPart(jambMesh, outerFrameMat)
        })
        g.add(GlNode("win_right_jamb").apply {
            setPos(RoomDims.winHalfW - m(0.008f), winMidY, frontCenterZ)
            addPart(jambMesh, outerFrameMat)
        })

        val jambInnerOffset = m(0.021f)
        val sealOverlap = m(0.001f)
        val innerBotY = RoomDims.winMinY + sillH
        val innerTopY = RoomDims.winMaxY - m(0.021f)
        val innerMidY = (innerBotY + innerTopY) * 0.5f
        val sashW = (RoomDims.winHalfW - jambInnerOffset) + sealOverlap
        val sashH = (innerTopY - innerBotY) + sealOverlap * 2f
        val sashPivotZ = frontCenterZ - m(0.024f)

        fun buildCasementSash(side: Int): GlNode {
            val dirX = if (side < 0) 1f else -1f
            val midX = dirX * (sashW * 0.5f)
            val railThick = m(0.022f)
            val depth = m(0.02f)
            val pivotX = if (side < 0) -RoomDims.winHalfW + jambInnerOffset - sealOverlap else RoomDims.winHalfW - jambInnerOffset + sealOverlap
            val pivot = GlNode(if (side < 0) "win_left" else "win_right").apply {
                setPos(pivotX, innerMidY, sashPivotZ)
                g.add(this)
            }

            val stileMesh = GlMesh.createBox(railThick, sashH, depth)
            val railMesh = GlMesh.createBox(sashW, railThick, depth)
            pivot.add(GlNode().apply { setPos(dirX * (railThick * 0.5f), 0f, 0f); addPart(stileMesh, sashMat) })
            pivot.add(GlNode().apply { setPos(dirX * (sashW - railThick * 0.5f), 0f, 0f); addPart(stileMesh, sashMat) })
            pivot.add(GlNode().apply { setPos(midX, sashH * 0.5f - railThick * 0.5f, 0f); addPart(railMesh, sashMat) })
            pivot.add(GlNode().apply { setPos(midX, -sashH * 0.5f + railThick * 0.5f, 0f); addPart(railMesh, sashMat) })

            // Slim grid mullions inside the vertical sash (2 columns x 4 panes)
            val innerSpanW = sashW - railThick * 2f
            val innerSpanH = sashH - railThick * 2f
            pivot.add(GlNode().apply {
                setPos(midX, 0f, 0f)
                addPart(GlMesh.createBox(m(0.012f), innerSpanH + m(0.002f), m(0.013f)), sashMat)
            })
            val hMullionMesh = GlMesh.createBox(innerSpanW + m(0.002f), m(0.012f), m(0.013f))
            for (frac in listOf(-0.25f, 0f, 0.25f)) {
                pivot.add(GlNode().apply {
                    setPos(midX, innerSpanH * frac, 0f)
                    addPart(hMullionMesh, sashMat)
                })
            }

            pivot.add(GlNode("window_glass").apply {
                setPos(midX, 0f, 0f)
                addPart(GlMesh.createPlane(innerSpanW + m(0.002f), innerSpanH + m(0.002f)), glassMat)
                renderOrder = 2
                hitTag = "window"
                hitHalfExtents = Vec3(sashW * 0.5f, sashH * 0.5f, m(0.03f))
            })

            // Metallic handle mounted on inner stile facing room (+Z)
            val handleX = dirX * (sashW - railThick * 0.5f)
            pivot.add(GlNode().apply {
                setPos(handleX, m(-0.12f), depth * 0.5f + m(0.0045f))
                addPart(GlMesh.createBox(m(0.009f), m(0.044f), m(0.009f)), handleMat)
            })
            pivot.add(GlNode().apply {
                setPos(handleX, m(-0.132f), depth * 0.5f + m(0.014f))
                addPart(GlMesh.createBox(m(0.007f), m(0.038f), m(0.016f)), handleMat)
            })

            return pivot
        }

        leftSashPivot = buildCasementSash(-1)
        rightSashPivot = buildCasementSash(1)

        // Invisible aperture hit box so tapping anywhere on the window toggles open/close
        g.add(GlNode("window_aperture_hit").apply {
            setPos(0f, winMidY, frontCenterZ - m(0.012f))
            hitTag = "window"
            hitHalfExtents = Vec3(openW * 0.5f, winH * 0.5f, m(0.045f))
        })
    }

    fun setWindowOpenFactor(openFactor: Float) {
        if (!::leftSashPivot.isInitialized || !::rightSashPivot.isInitialized) return
        val (leftA, rightA) = BookMath.computeJoinedCasementAngles(openFactor)
        leftSashPivot.setRotY(leftA)
        rightSashPivot.setRotY(rightA)
    }

    private fun buildChair(woodMat: GlMaterial) {
        // Sharp boxy all-wood oak study chair matching GitHub reference (no metal legs, 4 aprons + 4 stretchers + raised wood backrest)
        val g = GlNode("chair").apply { setPos(0f, 0f, m(0.58f)); setRotY(0.04f); root.add(this) }
        val seatW = m(0.44f); val seatD = m(0.44f); val seatY = m(-0.30f); val backTopY = m(0.20f)
        val seatSlabT = m(0.034f)
        g.add(GlNode().apply { setPos(0f, seatY - m(0.009f), 0f); addPart(GlMesh.createBox(seatW, seatSlabT, seatD), woodMat) })

        val apronW = seatW - m(0.032f); val apronD = seatD - m(0.032f)
        val apronH = m(0.038f); val apronY = seatY - m(0.026f) - apronH * 0.5f; val apronT = m(0.016f)
        val fbApronMesh = GlMesh.createBox(apronW, apronH, apronT)
        val lrApronMesh = GlMesh.createBox(apronT, apronH, apronD - apronT * 2f)
        g.add(GlNode().apply { setPos(0f, apronY, -apronD * 0.5f + apronT * 0.5f); addPart(fbApronMesh, woodMat) })
        g.add(GlNode().apply { setPos(0f, apronY, apronD * 0.5f - apronT * 0.5f); addPart(fbApronMesh, woodMat) })
        g.add(GlNode().apply { setPos(-apronW * 0.5f + apronT * 0.5f, apronY, 0f); addPart(lrApronMesh, woodMat) })
        g.add(GlNode().apply { setPos(apronW * 0.5f - apronT * 0.5f, apronY, 0f); addPart(lrApronMesh, woodMat) })

        val legTopY = seatY - m(0.024f)
        val legH = legTopY - RoomDims.floorY
        val legSize = m(0.038f)
        val legMesh = GlMesh.createBox(legSize, legH, legSize)
        val legOffX = apronW * 0.5f - legSize * 0.5f
        val legOffZ = apronD * 0.5f - legSize * 0.5f
        for ((lx, lz) in listOf(-legOffX to -legOffZ, legOffX to -legOffZ, -legOffX to legOffZ, legOffX to legOffZ)) {
            g.add(GlNode().apply { setPos(lx, RoomDims.floorY + legH * 0.5f, lz); addPart(legMesh, woodMat) })
        }

        val stretcherY = RoomDims.floorY + m(0.145f)
        val sideStretcher = GlMesh.createBox(m(0.022f), m(0.022f), apronD - legSize)
        val crossStretcher = GlMesh.createBox(apronW - legSize, m(0.022f), m(0.022f))
        g.add(GlNode().apply { setPos(-legOffX, stretcherY, 0f); addPart(sideStretcher, woodMat) })
        g.add(GlNode().apply { setPos(legOffX, stretcherY, 0f); addPart(sideStretcher, woodMat) })
        g.add(GlNode().apply { setPos(0f, stretcherY, m(0.016f)); addPart(crossStretcher, woodMat) })
        g.add(GlNode().apply { setPos(0f, stretcherY, legOffZ); addPart(crossStretcher, woodMat) })

        val backGroup = GlNode("chair_back").apply {
            setPos(0f, seatY - m(0.01f), legOffZ)
            setRotX(0.06f)
            g.add(this)
        }
        val backSpanH = backTopY - (seatY - m(0.01f))
        val postMesh = GlMesh.createBox(m(0.036f), backSpanH, m(0.036f))
        backGroup.add(GlNode().apply { setPos(-legOffX, backSpanH * 0.5f, 0f); addPart(postMesh, woodMat) })
        backGroup.add(GlNode().apply { setPos(legOffX, backSpanH * 0.5f, 0f); addPart(postMesh, woodMat) })
        val backWoodW = seatW - m(0.01f); val backWoodH = m(0.24f)
        backGroup.add(GlNode().apply { setPos(0f, backSpanH - backWoodH * 0.5f - m(0.012f), m(0.002f)); addPart(GlMesh.createBox(backWoodW, backWoodH, m(0.024f)), woodMat) })
        backGroup.add(GlNode().apply { setPos(0f, backSpanH - m(0.004f), m(0.002f)); addPart(GlMesh.createBox(backWoodW + m(0.01f), m(0.016f), m(0.03f)), woodMat) })
        backGroup.add(GlNode().apply { setPos(0f, backSpanH * 0.36f, m(0.002f)); addPart(GlMesh.createBox(backWoodW - m(0.06f), m(0.042f), m(0.02f)), woodMat) })
    }

    private fun buildWardrobe(
        wood: GlMaterial,
        trim: GlMaterial,
        inner: GlMaterial,
        glass: GlMaterial,
        brass: GlMaterial
    ) {
        // Real-world dark-brown glass-sided + glass-door vitrine (90 x 45 x 190 cm) matching GitHub reference
        val w = m(0.90f); val h = m(1.90f); val d = m(0.45f)
        val plinthH = m(0.07f); val topCapH = m(0.045f)
        val bodyH = h - plinthH - topCapH
        val postT = m(0.04f)
        val halfW = w * 0.5f; val halfD = d * 0.5f
        val g = GlNode("wardrobe").apply { setPos(m(1.15f), RoomDims.floorY, m(-0.10f)); root.add(this) }

        g.add(GlNode().apply { setPos(0f, plinthH * 0.5f, 0f); addPart(GlMesh.createBox(w, plinthH, d), trim) })
        g.add(GlNode().apply { setPos(0f, plinthH + m(0.012f), 0f); addPart(GlMesh.createBox(w, m(0.024f), d), wood) })
        g.add(GlNode().apply { setPos(0f, h - topCapH - m(0.014f), 0f); addPart(GlMesh.createBox(w, m(0.028f), d), wood) })
        g.add(GlNode().apply { setPos(0f, h - topCapH * 0.5f, m(0.006f)); addPart(GlMesh.createBox(w + m(0.04f), topCapH, d + m(0.032f)), trim) })
        g.add(GlNode().apply { setPos(0f, plinthH + bodyH * 0.5f, -halfD + m(0.011f)); addPart(GlMesh.createBox(w - postT * 0.8f, bodyH, m(0.022f)), inner) })

        val postMesh = GlMesh.createBox(postT, bodyH, postT)
        for ((px, pz) in listOf(
            (-halfW + postT * 0.5f) to (-halfD + postT * 0.5f),
            (halfW - postT * 0.5f) to (-halfD + postT * 0.5f),
            (-halfW + postT * 0.5f) to (halfD - postT * 0.5f),
            (halfW - postT * 0.5f) to (halfD - postT * 0.5f)
        )) {
            g.add(GlNode().apply { setPos(px, plinthH + bodyH * 0.5f, pz); addPart(postMesh, wood) })
        }

        // 4 interior shelves
        val shelfMesh = GlMesh.createBox(w - postT * 2.1f, m(0.02f), d - postT * 1.4f - m(0.016f))
        for (i in 1..4) {
            val sy = plinthH + (bodyH * i) / 5f
            g.add(GlNode().apply { setPos(0f, sy, m(-0.006f)); addPart(shelfMesh, inner) })
        }

        // Glass side panes + horizontal center mullions
        val sideOpenH = bodyH - m(0.052f); val sideOpenD = d - postT * 2f
        val sideGlassMesh = GlMesh.createPlane(sideOpenD, sideOpenH)
        val sideBarMesh = GlMesh.createBox(m(0.017f), m(0.017f), sideOpenD)
        for (side in listOf(-1f, 1f)) {
            val sx = side * (halfW - postT * 0.5f)
            g.add(GlNode().apply { setPos(sx, plinthH + bodyH * 0.5f, 0f); setRotY(PI.toFloat() * 0.5f); addPart(sideGlassMesh, glass); renderOrder = 2 })
            g.add(GlNode().apply { setPos(sx, plinthH + bodyH * 0.5f, 0f); addPart(sideBarMesh, trim) })
        }

        // Twin glass cabinet doors with center mullion bars & cylindrical brass bar handles
        val doorGap = m(0.008f)
        val doorW = (w - postT * 2f - doorGap) * 0.5f
        val doorH = bodyH - m(0.052f)
        val stileW = m(0.034f); val railH = m(0.034f); val doorDepth = m(0.018f)
        val doorZ = halfD - postT * 0.45f
        val doorCenterY = plinthH + bodyH * 0.5f
        val stileMesh = GlMesh.createBox(stileW, doorH, doorDepth)
        val railMesh = GlMesh.createBox(doorW - stileW * 2f, railH, doorDepth)
        val midBarMesh = GlMesh.createBox(doorW - stileW * 2f, m(0.015f), doorDepth * 0.8f)
        val glassPane = GlMesh.createPlane(doorW - stileW * 2f, doorH - railH * 2f)
        val handleBarMesh = GlMesh.createCylinder(m(0.005f), m(0.005f), m(0.16f), 12)
        val standOffMesh = GlMesh.createCylinder(m(0.0036f), m(0.0036f), m(0.016f), 10)

        for (sideSign in listOf(-1f, 1f)) {
            val door = GlNode().apply { setPos(sideSign * (doorW * 0.5f + doorGap * 0.5f), doorCenterY, doorZ); g.add(this) }
            door.add(GlNode().apply { setPos(sideSign * (doorW * 0.5f - stileW * 0.5f), 0f, 0f); addPart(stileMesh, wood) })
            door.add(GlNode().apply { setPos(-sideSign * (doorW * 0.5f - stileW * 0.5f), 0f, 0f); addPart(stileMesh, wood) })
            door.add(GlNode().apply { setPos(0f, doorH * 0.5f - railH * 0.5f, 0f); addPart(railMesh, wood) })
            door.add(GlNode().apply { setPos(0f, -doorH * 0.5f + railH * 0.5f, 0f); addPart(railMesh, wood) })
            door.add(GlNode().apply { setPos(0f, 0f, 0f); addPart(midBarMesh, trim) })
            door.add(GlNode().apply { addPart(glassPane, glass); renderOrder = 3 })
            val hx = -sideSign * (doorW * 0.5f - stileW * 0.5f)
            door.add(GlNode().apply { setPos(hx, m(-0.036f), doorDepth * 0.5f + m(0.014f)); addPart(handleBarMesh, brass) })
            door.add(GlNode().apply { setPos(hx, m(0.032f), doorDepth * 0.5f + m(0.007f)); setRotX(PI.toFloat() * 0.5f); addPart(standOffMesh, brass) })
            door.add(GlNode().apply { setPos(hx, m(-0.104f), doorDepth * 0.5f + m(0.007f)); setRotX(PI.toFloat() * 0.5f); addPart(standOffMesh, brass) })
        }
    }

    private fun buildBookshelf(shelfWoodMat: GlMaterial, shelfBookNodes: Map<BookType, GlNode>) {
        // Exact GitHub LeftBookShelf (38 x 28 x 84 cm) + kick plate + 8 mm HDF back + Box3 flush book mount
        val sW = m(0.38f); val sD = m(0.28f); val sH = m(0.84f)
        val panelT = m(0.022f)
        val backT = m(0.008f)
        val kickH = m(0.05f)
        val midShelfY = m(0.41f)
        val innerShelfW = sW - panelT * 2f
        val innerShelfD = sD - backT
        val g = GlNode("bookshelf").apply { setPos(m(-1.42f), RoomDims.floorY, m(-0.18f)); root.add(this) }

        val sideMesh = GlMesh.createBox(panelT, sH, sD)
        g.add(GlNode().apply { setPos(-sW * 0.5f + panelT * 0.5f, sH * 0.5f, 0f); addPart(sideMesh, shelfWoodMat) })
        g.add(GlNode().apply { setPos(sW * 0.5f - panelT * 0.5f, sH * 0.5f, 0f); addPart(sideMesh, shelfWoodMat) })
        g.add(GlNode().apply { setPos(0f, sH - panelT * 0.5f, 0f); addPart(GlMesh.createBox(innerShelfW, panelT, sD), shelfWoodMat) })
        g.add(GlNode().apply { setPos(0f, kickH + panelT * 0.5f, 0f); addPart(GlMesh.createBox(innerShelfW, panelT, sD), shelfWoodMat) })
        g.add(GlNode().apply { setPos(0f, kickH * 0.5f, sD * 0.5f - m(0.022f)); addPart(GlMesh.createBox(innerShelfW, kickH, m(0.018f)), shelfWoodMat) })
        g.add(GlNode().apply { setPos(0f, midShelfY + panelT * 0.5f, backT * 0.5f); addPart(GlMesh.createBox(innerShelfW, panelT, innerShelfD), shelfWoodMat) })
        g.add(GlNode().apply {
            setPos(0f, kickH + (sH - kickH - panelT) * 0.5f, -sD * 0.5f + backT * 0.5f)
            addPart(GlMesh.createBox(innerShelfW, sH - kickH - panelT, backT), shelfWoodMat)
        })

        // ShelfBooksMount: exact 1:1 scale matching active book dimensions; bottom flush at y=0 and spine front flush at z=0
        val upperShelfTopY = midShelfY + panelT
        val shelfFrontEdgeZ = sD * 0.5f - m(0.010f)
        val mount = GlNode("shelf_books_mount").apply {
            setPos(0f, upperShelfTopY, shelfFrontEdgeZ)
            g.add(this)
        }

        val bookBaseScale = 1.0f
        // Maps local X (spine->fore-edge) to -Z (front spine toward room, pages inside shelf),
        // local Y (book thickness) to +X (stacked side by side), local Z (book height) to -Y (upright).
        // Right-handed (det = +1) for both side-bound books and top-bound sketchbook (long edge vertical, spiral at top).
        val uprightQ = Quat.fromBasis(Vec3(0f, 0f, -1f), Vec3(1f, 0f, 0f), Vec3(0f, -1f, 0f))
        val order = listOf(BookType.SPIRAL, BookType.LEATHER, BookType.SKETCHBOOK, BookType.POCKET)

        data class PreparedShelfBook(val type: BookType, val wrapper: GlNode, val width: Float)
        val prepared = ArrayList<PreparedShelfBook>(order.size)

        for (bType in order) {
            val modelNode = shelfBookNodes[bType] ?: continue
            modelNode.setPos(0f, 0f, 0f)
            modelNode.quaternion = uprightQ
            modelNode.setScale(bookBaseScale)
            val wrapper = GlNode("shelf_${bType.id}").apply { add(modelNode) }
            wrapper.updateWorldMatrices()
            val (bMin, bMax) = computeSubtreeAabb(wrapper)
            val width = kotlin.math.max(0.01f, bMax.x - bMin.x)
            modelNode.setPos(-(bMin.x + bMax.x) * 0.5f, -bMin.y, -bMax.z)
            prepared.add(PreparedShelfBook(bType, wrapper, width))
        }

        val totalW = prepared.sumOf { it.width.toDouble() }.toFloat()
        val padX = m(0.024f)
        val gap = (innerShelfW - padX * 2f - totalW) / kotlin.math.max(1, prepared.size - 1)
        var cursorX = -innerShelfW * 0.5f + padX
        for (item in prepared) {
            item.wrapper.setPos(cursorX + item.width * 0.5f, 0f, 0f)
            mount.add(item.wrapper)
            shelfBooks[item.type] = item.wrapper
            cursorX += item.width + gap
        }
    }

    private fun computeSubtreeAabb(rootNode: GlNode): Pair<Vec3, Vec3> {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        fun visit(n: GlNode) {
            if (!n.visible) return
            val m = n.worldMatrix
            for (part in n.parts) {
                val b = part.getOrComputeBounds()
                val cx = b.center.x; val cy = b.center.y; val cz = b.center.z
                for (sx in floatArrayOf(-1f, 1f)) {
                    for (sy in floatArrayOf(-1f, 1f)) {
                        for (sz in floatArrayOf(-1f, 1f)) {
                            val lx = cx + sx * b.halfW
                            val ly = cy + sy * b.halfH
                            val lz = cz + sz * b.halfD
                            val wx = m[0] * lx + m[4] * ly + m[8] * lz + m[12]
                            val wy = m[1] * lx + m[5] * ly + m[9] * lz + m[13]
                            val wz = m[2] * lx + m[6] * ly + m[10] * lz + m[14]
                            if (wx < minX) minX = wx; if (wx > maxX) maxX = wx
                            if (wy < minY) minY = wy; if (wy > maxY) maxY = wy
                            if (wz < minZ) minZ = wz; if (wz > maxZ) maxZ = wz
                        }
                    }
                }
            }
            for (c in n.children) visit(c)
        }
        visit(rootNode)
        if (minX > maxX) return Pair(Vec3(0f, 0f, 0f), Vec3(0.05f, 0.05f, 0.05f))
        return Pair(Vec3(minX, minY, minZ), Vec3(maxX, maxY, maxZ))
    }

    fun setActiveBookType(activeType: BookType) {
        shelfBooks.forEach { (bType, node) ->
            node.visible = (bType != activeType)
        }
    }

    private fun buildRearDoor(
        doorWood: GlMaterial,
        recessMat: GlMaterial,
        darkWoodMat: GlMaterial,
        trimMat: GlMaterial,
        brass: GlMaterial
    ) {
        // Exact GitHub RearWallDoor design (src/roomEnvironment.ts lines 1310-1443): 86 x 205 cm outer frame, 92.8 cm cornice cap, 3 mm leaf reveal
        val w = m(0.86f); val h = m(2.05f)
        val outerArchW = m(0.05f); val outerArchD = m(0.044f)
        val jambInnerT = m(0.026f); val jambD = m(0.036f)
        val g = GlNode("rear_door").apply { setPos(0f, RoomDims.floorY, RoomDims.rearWallZ); root.add(this) }

        val archSideH = h - outerArchW
        val archSide = GlMesh.createBox(outerArchW, archSideH, outerArchD)
        val archZ = -outerArchD * 0.5f
        g.add(GlNode("door_left_arch").apply {
            setPos(-w * 0.5f + outerArchW * 0.5f, archSideH * 0.5f, archZ)
            addPart(archSide, trimMat)
        })
        g.add(GlNode("door_right_arch").apply {
            setPos(w * 0.5f - outerArchW * 0.5f, archSideH * 0.5f, archZ)
            addPart(archSide, trimMat)
        })
        g.add(GlNode("door_top_arch").apply {
            setPos(0f, h - outerArchW * 0.5f, archZ)
            addPart(GlMesh.createBox(w, outerArchW, outerArchD), trimMat)
        })
        g.add(GlNode("door_cornice_cap").apply {
            setPos(0f, h + m(0.013f), -outerArchD * 0.5f - m(0.006f))
            addPart(GlMesh.createBox(w + m(0.068f), m(0.026f), outerArchD + m(0.016f)), trimMat)
        })

        // GitHub inner jambs (butt-jointed at top corners to avoid coplanar Z-fighting)
        val innerOpenW = w - outerArchW * 2f; val innerOpenH = h - outerArchW
        val jambSideH = innerOpenH - jambInnerT
        val jambSide = GlMesh.createBox(jambInnerT, jambSideH, jambD)
        val jambZ = -jambD * 0.5f
        g.add(GlNode("door_left_jamb").apply {
            setPos(-innerOpenW * 0.5f + jambInnerT * 0.5f, jambSideH * 0.5f, jambZ)
            addPart(jambSide, darkWoodMat)
        })
        g.add(GlNode("door_right_jamb").apply {
            setPos(innerOpenW * 0.5f - jambInnerT * 0.5f, jambSideH * 0.5f, jambZ)
            addPart(jambSide, darkWoodMat)
        })
        g.add(GlNode("door_top_jamb").apply {
            setPos(0f, innerOpenH - jambInnerT * 0.5f, jambZ)
            addPart(GlMesh.createBox(innerOpenW, jambInnerT, jambD), darkWoodMat)
        })

        // Hidden dark backing behind the 3 mm reveal (matches GitHub's solid rearLowerWall behind the doorway)
        g.add(GlNode("door_wall_backing").apply {
            setPos(0f, h * 0.5f, m(0.008f))
            addPart(GlMesh.createBox(w + m(0.004f), h + m(0.004f), m(0.016f)), recessMat)
        })

        // Door leaf sized directly from GitHub inner jamb opening with crisp 3 mm reveal
        val leafW = innerOpenW - jambInnerT * 2f - m(0.006f)
        val leafH = innerOpenH - jambInnerT - m(0.006f)
        val leafBotY = m(0.006f); val leafZ = m(-0.016f)
        g.add(GlNode("door_leaf").apply { setPos(0f, leafBotY + leafH * 0.5f, leafZ); addPart(GlMesh.createBox(leafW, leafH, m(0.022f)), doorWood) })

        val frontFaceZ = leafZ - m(0.011f)
        val layout = BookMath.computeRearDoorPanelLayout(leafW, leafH, leafBotY)
        fun addPanel(rect: BookMath.RearDoorPanelRect) {
            val recessD = m(0.006f); val insetD = m(0.008f)
            g.add(GlNode().apply {
                setPos(rect.x, rect.y, frontFaceZ - recessD * 0.5f + m(0.0015f))
                addPart(GlMesh.createBox(rect.width, rect.height, recessD), recessMat)
            })
            g.add(GlNode().apply {
                setPos(rect.x, rect.y, frontFaceZ - insetD * 0.5f - m(0.002f))
                addPart(GlMesh.createBox(rect.width - layout.insetMargin * 2f, rect.height - layout.insetMargin * 2f, insetD), doorWood)
            })
        }
        layout.upperPanels.forEach(::addPanel)
        layout.lowerPanels.forEach(::addPanel)

        val hx = layout.handleX; val hy = layout.handleY
        g.add(GlNode().apply { setPos(hx, hy, frontFaceZ - m(0.0035f)); addPart(GlMesh.createBox(m(0.032f), m(0.132f), m(0.007f)), brass) })
        g.add(GlNode().apply { setPos(hx, hy + m(0.024f), frontFaceZ - m(0.013f)); setRotX(PI.toFloat() * 0.5f); addPart(GlMesh.createCylinder(m(0.011f), m(0.011f), m(0.024f), 16), brass) })
        g.add(GlNode().apply { setPos(hx + m(0.04f), hy + m(0.024f), frontFaceZ - m(0.024f)); addPart(GlMesh.createBox(m(0.092f), m(0.013f), m(0.011f)), brass) })
        g.add(GlNode().apply { setPos(hx, hy - m(0.034f), frontFaceZ - m(0.0066f)); setRotX(PI.toFloat() * 0.5f); addPart(GlMesh.createCylinder(m(0.0096f), m(0.0096f), m(0.0084f), 16), brass) })

        val hingeMesh = GlMesh.createCylinder(m(0.0068f), m(0.0068f), m(0.076f), 12)
        g.add(GlNode().apply { setPos(leafW * 0.5f - m(0.003f), leafH * 0.82f, leafZ - m(0.012f)); addPart(hingeMesh, brass) })
        g.add(GlNode().apply { setPos(leafW * 0.5f - m(0.003f), leafH * 0.20f, leafZ - m(0.012f)); addPart(hingeMesh, brass) })
        g.add(GlNode("door_threshold").apply {
            setPos(0f, m(0.005f), m(-0.026f))
            addPart(GlMesh.createBox(w, m(0.01f), m(0.064f)), trimMat)
        })
    }

    private fun buildOutletAndSwitch() {
        // Exact GitHub UnderDeskWallOutlet (Dual Schuko Type-F, 15.5 x 8.8 x 1.8 cm) + DeskLampPowerPlug
        // + RearDoorLightSwitch (8.6 x 8.6 x 1.4 cm)
        val fixtureIvoryMat = GlMaterial(baseColorHex = 0xEDEAE2, roughness = 0.42f, metalness = 0.04f, excludeSpotLight = true)
        val fixtureBezelMat = GlMaterial(baseColorHex = 0xCBC7BE, roughness = 0.52f, metalness = 0.06f, excludeSpotLight = true)
        val socketWellMat = GlMaterial(baseColorHex = 0x202226, roughness = 0.85f, metalness = 0.08f, excludeSpotLight = true)
        val blackPlugMat = GlMaterial(baseColorHex = 0x16171A, roughness = 0.62f, metalness = 0.10f, excludeSpotLight = true)
        val brassPinMat = GlMaterial(baseColorHex = 0xC8A252, roughness = 0.28f, metalness = 0.88f, excludeSpotLight = true)
        val steelClipMat = GlMaterial(baseColorHex = 0xBAC0C8, roughness = 0.24f, metalness = 0.90f, excludeSpotLight = true)

        val ox = m(-0.40f)
        val oy = RoomDims.floorY + m(0.36f)
        val oz = RoomDims.frontWallZ
        val oW = m(0.155f)
        val oH = m(0.088f)
        val oD = m(0.018f)
        val outlet = GlNode("outlet").apply { setPos(ox, oy, oz); root.add(this) }

        outlet.add(GlNode().apply { setPos(0f, 0f, oD * 0.225f); addPart(GlMesh.createBox(oW + m(0.006f), oH + m(0.006f), oD * 0.45f), fixtureBezelMat) })
        outlet.add(GlNode().apply { setPos(0f, 0f, oD * 0.5f); addPart(GlMesh.createBox(oW, oH, oD), fixtureIvoryMat) })

        val screwMesh = GlMesh.createCylinder(m(0.0032f), m(0.0032f), m(0.002f), 10)
        for (sx in listOf(-oW * 0.42f, oW * 0.42f)) {
            outlet.add(GlNode().apply { setPos(sx, 0f, oD + m(0.0008f)); setRotX(PI.toFloat() * 0.5f); addPart(screwMesh, steelClipMat) })
        }

        val socketOffsetX = m(0.036f)
        val socketR = m(0.022f)
        val wellMesh = GlMesh.createCylinder(socketR, socketR * 0.96f, m(0.004f), 24)
        val ringMesh = GlMesh.createTorus(socketR, m(0.0024f), 8, 24)
        val pinHoleMesh = GlMesh.createCylinder(m(0.0028f), m(0.0028f), m(0.005f), 10)
        val brassPinMesh = GlMesh.createCylinder(m(0.0018f), m(0.0018f), m(0.003f), 8)
        val clipMesh = GlMesh.createBox(m(0.008f), m(0.003f), m(0.004f))

        for (sx in listOf(-socketOffsetX, socketOffsetX)) {
            outlet.add(GlNode().apply { setPos(sx, 0f, oD + m(0.001f)); addPart(ringMesh, fixtureBezelMat) })
            outlet.add(GlNode().apply { setPos(sx, 0f, oD - m(0.001f)); setRotX(PI.toFloat() * 0.5f); addPart(wellMesh, socketWellMat) })
            for (px in listOf(-m(0.0095f), m(0.0095f))) {
                outlet.add(GlNode().apply { setPos(sx + px, 0f, oD + m(0.0005f)); setRotX(PI.toFloat() * 0.5f); addPart(pinHoleMesh, socketWellMat) })
                outlet.add(GlNode().apply { setPos(sx + px, 0f, oD + m(0.0002f)); setRotX(PI.toFloat() * 0.5f); addPart(brassPinMesh, brassPinMat) })
            }
            for (gy in listOf(-socketR * 0.84f, socketR * 0.84f)) {
                outlet.add(GlNode().apply { setPos(sx, gy, oD + m(0.0015f)); addPart(clipMesh, steelClipMat) })
            }
        }

        // Inserted matte-black molded right-angle power plug seated in LEFT socket well
        val plug = GlNode("lamp_plug").apply { setPos(-socketOffsetX, 0f, oD); outlet.add(this) }
        plug.add(GlNode().apply {
            setPos(0f, 0f, m(0.011f)); setRotX(PI.toFloat() * 0.5f)
            addPart(GlMesh.createCylinder(socketR * 0.84f, socketR * 0.88f, m(0.022f), 20), blackPlugMat)
        })
        plug.add(GlNode().apply {
            setPos(0f, -m(0.006f), m(0.032f))
            addPart(GlMesh.createBox(m(0.036f), m(0.04f), m(0.03f)), blackPlugMat)
        })
        plug.add(GlNode().apply {
            setPos(0f, -m(0.006f), m(0.049f)); setRotX(PI.toFloat() * 0.5f)
            addPart(GlMesh.createCylinder(m(0.012f), m(0.014f), m(0.016f), 14), blackPlugMat)
        })
        plug.add(GlNode().apply {
            setPos(0f, -m(0.036f), m(0.034f))
            addPart(GlMesh.createCylinder(m(0.006f), m(0.0046f), m(0.028f), 12), blackPlugMat)
        })
        outletPlugTipWorld = Vec3(ox - socketOffsetX, oy - m(0.05f), oz + oD + m(0.034f))

        // Rear Door Wall Light Switch (viewer's LEFT side of door: +X on rearWallZ facing -Z into room)
        val swW = m(0.086f); val swH = m(0.086f); val swD = m(0.014f)
        val sw = GlNode("wall_switch").apply {
            setPos(m(0.57f), RoomDims.floorY + m(1.25f), RoomDims.rearWallZ)
            setRotY(PI.toFloat())
            root.add(this)
        }
        sw.add(GlNode().apply { setPos(0f, 0f, swD * 0.225f); addPart(GlMesh.createBox(swW + m(0.006f), swH + m(0.006f), swD * 0.45f), fixtureBezelMat) })
        sw.add(GlNode("switch_plate").apply {
            setPos(0f, 0f, swD * 0.5f)
            addPart(GlMesh.createBox(swW, swH, swD), fixtureIvoryMat)
            hitTag = "wall_switch"
            hitHalfExtents = Vec3((swW + m(0.06f)) * 0.5f, (swH + m(0.06f)) * 0.5f, m(0.04f))
        })
        sw.add(GlNode().apply { setPos(0f, 0f, swD + m(0.0005f)); addPart(GlMesh.createBox(swW * 0.64f, swH * 0.62f, m(0.003f)), fixtureBezelMat) })

        switchLeftRockerMat = fixtureIvoryMat
        switchRightRockerMat = fixtureIvoryMat
        val paddleW = swW * 0.27f
        val paddleH = swH * 0.54f
        val paddleD = m(0.009f)
        val paddleMesh = GlMesh.createBox(paddleW, paddleH, paddleD)
        val barMesh = GlMesh.createBox(paddleW * 0.55f, m(0.003f), m(0.002f))

        leftRockerPivot = GlNode("sw_left").apply {
            setPos(-swW * 0.16f, 0f, swD + paddleD * 0.42f)
            setRotX(0.12f)
            addPart(paddleMesh, fixtureIvoryMat)
            add(GlNode().apply { setPos(0f, -paddleH * 0.28f, paddleD * 0.51f); addPart(barMesh, fixtureBezelMat) })
            hitTag = "wall_switch"
            sw.add(this)
        }
        rightRockerPivot = GlNode("sw_right").apply {
            setPos(swW * 0.16f, 0f, swD + paddleD * 0.42f)
            setRotX(0.12f)
            addPart(paddleMesh, fixtureIvoryMat)
            add(GlNode().apply { setPos(0f, -paddleH * 0.28f, paddleD * 0.51f); addPart(barMesh, fixtureBezelMat) })
            hitTag = "wall_switch"
            sw.add(this)
        }
        setWallSwitchState(false, false)
    }

    fun setWallSwitchState(deskLampOn: Boolean, roomNight: Boolean) {
        if (!::leftRockerPivot.isInitialized || !::rightRockerPivot.isInitialized) return
        // Match GitHub setWallSwitchState(isOn): both rocker paddles tilt together with no artificial emissive glow
        val angle = if (deskLampOn) -0.12f else 0.12f
        leftRockerPivot.setRotX(angle)
        rightRockerPivot.setRotX(angle)
    }

    private fun buildCarpet(carpetTex: Int) {
        val topMat = GlMaterial(baseColorHex = 0xFFFFFF, textureId = carpetTex, roughness = 1.0f, metalness = 0.0f, specularStrength = 0.0f, castShadow = true, excludeSpotLight = true)
        val sideMat = GlMaterial(baseColorHex = 0x3B3D41, roughness = 1.0f, metalness = 0.0f, specularStrength = 0.0f, castShadow = true, excludeSpotLight = true)
        val carpetMesh = GlMesh.createBox(m(0.95f), m(0.01f), m(1.30f), perFaceGroups = true)
        root.add(GlNode("carpet").apply {
            setPos(m(1.06f), RoomDims.floorY + m(0.005f), m(1.90f))
            addPart(carpetMesh, listOf(sideMat, sideMat, topMat, sideMat, sideMat, sideMat))
        })
    }

    private fun buildOutdoor(grassTex: Int) {
        skyDomeMat = GlMaterial(baseColorHex = 0xFFFFFF, textureId = daySkyTex, unlit = true, disableFog = true, doubleSided = true, castShadow = false, receiveShadow = false, excludeSpotLight = true)
        root.add(GlNode("sky_dome").apply {
            setPos(0f, m(0.8f), m(-2f))
            addPart(GlMesh.createSphere(m(15.5f), 20, 14), skyDomeMat)
        })

        moonMat = GlMaterial(baseColorHex = 0xE8EDEC, unlit = true, disableFog = true, castShadow = false, receiveShadow = false, excludeSpotLight = true)
        moonNode = GlNode("moon").apply {
            setPos(m(-0.48f), m(1.65f), m(-10.5f))
            visible = false
            addPart(GlMesh.createSphere(m(0.14f), 14, 10), moonMat)
            root.add(this)
        }

        grassMat = GlMaterial(
            baseColorHex = 0xFFFFFF,
            textureId = grassTex,
            texRepeat = Vec2(18f, 13f),
            roughness = 1.0f,
            metalness = 0.0f,
            specularStrength = 0.0f,
            castShadow = false,
            receiveShadow = true,
            excludeSpotLight = true
        )
        root.add(GlNode("grass_ground").apply {
            setPos(0f, RoomDims.floorY - m(0.01f), m(-8.5f))
            setRotX(-PI.toFloat() * 0.5f)
            addPart(GlMesh.createPlane(m(40f), m(32f)), grassMat)
        })
    }

    fun setDayNightMode(mode: TimeOfDay) {
        if (!::skyDomeMat.isInitialized) return
        val cfg = BookMath.getTimeOfDayLightingConfig(mode)
        skyDomeMat.textureId = if (mode == TimeOfDay.NIGHT) nightSkyTex else daySkyTex
        moonNode.visible = cfg.moonVisible
        grassMat.baseColorHex = cfg.grassTintHex
    }

    fun release() {
        ownedTextures.forEach { GlTextureUtils.deleteTexture(it) }
        ownedTextures.clear()
        root.releaseMeshesRecursive()
    }

    private class EnumMapPlaceholder : HashMap<BookType, GlNode>()
}
