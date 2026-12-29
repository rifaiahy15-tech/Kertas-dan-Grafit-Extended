package com.kertasgrafit.gl

import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.engine.ProceduralTextures
import com.kertasgrafit.engine.Vec2
import com.kertasgrafit.engine.Vec3
import com.kertasgrafit.model.TimeOfDay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class DeskLampAndPropsBuilder {
    val propsRoot = GlNode("deskProps")
    val lampRoot = GlNode("architectDeskLamp")

    private val ownedTextures = ArrayList<Int>()
    private lateinit var bulbMat: GlMaterial
    private lateinit var reflectorMat: GlMaterial
    private lateinit var spotPoolMat: GlMaterial
    private lateinit var beamConeMat: GlMaterial
    private lateinit var innerConeMat: GlMaterial

    private lateinit var spotPoolNode: GlNode
    private lateinit var beamConeNode: GlNode
    private lateinit var innerConeNode: GlNode

    lateinit var lampFk: BookMath.DeskLampFK
        private set
    lateinit var lampSpotRig: BookMath.DeskLampSpotRig
        private set

    fun build(outletPlugTipWorld: Vec3) {
        ownedTextures.clear()
        propsRoot.clearChildren()
        propsRoot.parts.clear()
        lampRoot.clearChildren()
        lampRoot.parts.clear()
        buildBlotterAndTray()
        buildArchitectDeskLamp(outletPlugTipWorld)
    }

    private fun buildBlotterAndTray() {
        val blotterMat = GlMaterial(baseColorHex = 0x241E1A, roughness = 1.0f, metalness = 0.0f, specularStrength = 0.0f, castShadow = false)
        propsRoot.add(GlNode("desk_blotter").apply {
            setPos(0f, 0.008f, 0.04f)
            addPart(GlMesh.createBox(9.4f, 0.016f, 4.1f), blotterMat)
        })

        // GitHub reference pencil tray: brass base plate + walnut inlay + 3 hexagonal colored pencils w/ gold ferrules & pink erasers
        val trayGroup = GlNode("pencil_tray").apply {
            setPos(3.05f, 0.016f, -0.35f)
            setRotY(-0.14f)
            propsRoot.add(this)
        }
        val trayMat = GlMaterial(baseColorHex = 0x2F2118, roughness = 0.58f, metalness = 0.08f, castShadow = false)
        val trimMat = GlMaterial(baseColorHex = 0xC29854, roughness = 0.26f, metalness = 0.84f)
        trayGroup.add(GlNode("tray_brass_plate").apply {
            setPos(0f, 0.013f, 0f)
            addPart(GlMesh.createBox(0.74f, 0.026f, 1.98f), trimMat)
        })
        trayGroup.add(GlNode("tray_walnut_inlay").apply {
            setPos(0f, 0.024f, 0f)
            addPart(GlMesh.createBox(0.64f, 0.024f, 1.88f), trayMat)
        })

        val woodTipMat = GlMaterial(baseColorHex = 0xE2C398, roughness = 0.78f)
        val leadMat = GlMaterial(baseColorHex = 0x22201E, roughness = 0.40f, metalness = 0.20f)
        val ferruleMat = GlMaterial(baseColorHex = 0xD4AF37, roughness = 0.20f, metalness = 0.90f)
        val eraserMat = GlMaterial(baseColorHex = 0xE08D85, roughness = 0.85f)
        val shaftMesh = GlMesh.createCylinder(0.032f, 0.032f, 1.32f, 6)
        val tipMesh = GlMesh.createCone(0.032f, 0.15f, 12)
        val leadMesh = GlMesh.createCone(0.011f, 0.05f, 10)
        val ferruleMesh = GlMesh.createCylinder(0.033f, 0.033f, 0.085f, 12)
        val eraserMesh = GlMesh.createCylinder(0.031f, 0.031f, 0.065f, 12)

        val pencilColors = listOf(0xD97706, 0x1E40AF, 0x15803D)
        pencilColors.forEachIndexed { idx, col ->
            val pNode = GlNode("tray_pencil_$idx").apply {
                setPos(-0.16f + idx * 0.16f, 0.08f, 0f)
                setEulerXYZ(PI.toFloat() * 0.5f, 0f, (idx - 1) * 0.04f)
                trayGroup.add(this)
            }
            pNode.add(GlNode().apply {
                addPart(shaftMesh, GlMaterial(baseColorHex = col, roughness = 0.45f, metalness = 0.05f))
            })
            pNode.add(GlNode().apply { setPos(0f, 0.735f, 0f); addPart(tipMesh, woodTipMat) })
            pNode.add(GlNode().apply { setPos(0f, 0.785f, 0f); addPart(leadMesh, leadMat) })
            pNode.add(GlNode().apply { setPos(0f, -0.70f, 0f); addPart(ferruleMesh, ferruleMat) })
            pNode.add(GlNode().apply { setPos(0f, -0.77f, 0f); addPart(eraserMesh, eraserMat) })
        }
    }

    private fun buildArchitectDeskLamp(outletPlugTipWorld: Vec3) {
        val origin = Vec3(-3.85f, 0.016f, -1.12f)
        lampFk = BookMath.computeDeskLampForwardKinematics(origin)
        val ls = lampFk.lampScale
        lampRoot.setPos(origin.x, origin.y, origin.z)
        lampRoot.setScale(ls)

        val matteBlack = GlMaterial(baseColorHex = 0x181A1D, roughness = 0.44f, metalness = 0.52f, excludeSpotLight = true)
        val satinBlack = GlMaterial(baseColorHex = 0x24272C, roughness = 0.28f, metalness = 0.70f, excludeSpotLight = true)
        val rubberCord = GlMaterial(baseColorHex = 0x141517, roughness = 0.78f, metalness = 0.08f, excludeSpotLight = true)
        val brushedSteel = GlMaterial(baseColorHex = 0xBAC0C8, roughness = 0.22f, metalness = 0.90f, excludeSpotLight = true)
        val ventSlotMat = GlMaterial(baseColorHex = 0x0B0C0E, roughness = 0.90f, metalness = 0.20f, excludeSpotLight = true)

        reflectorMat = GlMaterial(
            baseColorHex = 0xF7F2E8, roughness = 0.34f, metalness = 0.06f,
            emissiveHex = 0xFFE0AD, emissiveIntensity = 0f, doubleSided = true, excludeSpotLight = true, castShadow = false
        )
        bulbMat = GlMaterial(
            baseColorHex = 0xFFF8EB, roughness = 0.16f,
            emissiveHex = 0xFFD28C, emissiveIntensity = 0f, excludeSpotLight = true, castShadow = false
        )

        fun addStrut(parent: GlNode, a: Vec3, b: Vec3, radius: Float, mat: GlMaterial) {
            val dir = b - a
            val len = dir.length()
            if (len < 1e-4f) return
            val mid = (a + b) * 0.5f
            val q = Quat.fromUnitVectors(Vec3(0f, 1f, 0f), dir.normalized())
            parent.add(GlNode().apply {
                setPos(mid.x, mid.y, mid.z)
                quaternion = q
                addPart(GlMesh.createCylinder(radius, radius, len, 12), mat)
            })
        }

        fun addFlatBar(parent: GlNode, a: Vec3, b: Vec3, thick: Float, width: Float, sideVec: Vec3, mat: GlMaterial) {
            val dir = b - a
            val len = dir.length()
            if (len < 1e-4f) return
            val up = dir.normalized()
            val side = sideVec.normalized()
            val depth = side.cross(up).normalized()
            val mid = (a + b) * 0.5f
            parent.add(GlNode().apply {
                setPos(mid.x, mid.y, mid.z)
                quaternion = Quat.fromBasis(side, up, depth)
                addPart(GlMesh.createBox(thick, len, width), mat)
            })
        }

        fun addCoilSpringWithHooks(parent: GlNode, a: Vec3, b: Vec3, coils: Int, coilR: Float, wireR: Float, mat: GlMaterial) {
            val dir = b - a
            val len = dir.length()
            if (len < 1e-4f) return
            val mid = (a + b) * 0.5f
            val q = Quat.fromUnitVectors(Vec3(0f, 1f, 0f), dir.normalized())
            val lugMesh = GlMesh.createTorus(wireR * 2.5f, wireR * 0.85f, 6, 10)
            val springNode = GlNode("helical_spring").apply {
                setPos(mid.x, mid.y, mid.z)
                quaternion = q
                addPart(GlMesh.createCoilSpring(len, coils, coilR, wireR, radialSegs = 6), mat)
                add(GlNode().apply { setPos(0f, -len * 0.5f, 0f); addPart(lugMesh, brushedSteel) })
                add(GlNode().apply { setPos(0f, len * 0.5f, 0f); addPart(lugMesh, brushedSteel) })
            }
            parent.add(springNode)
        }

        fun addPivotKnob(parent: GlNode, pos: Vec3, radius: Float, thick: Float, includeWing: Boolean) {
            val g = GlNode("pivot_knob").apply { setPos(pos.x, pos.y, pos.z); parent.add(this) }
            val grooveMesh = GlMesh.createTorus(radius * 0.92f, 0.005f, 8, 24)
            g.add(GlNode().apply { setRotX(PI.toFloat() * 0.5f); addPart(GlMesh.createCylinder(radius, radius, thick, 24), matteBlack) })
            g.add(GlNode().apply { setPos(0f, 0f, thick * 0.42f); addPart(grooveMesh, brushedSteel) })
            g.add(GlNode().apply { setPos(0f, 0f, -thick * 0.42f); addPart(grooveMesh, brushedSteel) })
            g.add(GlNode().apply { setRotX(PI.toFloat() * 0.5f); addPart(GlMesh.createCylinder(radius * 0.34f, radius * 0.34f, thick + 0.042f, 16), brushedSteel) })
            if (includeWing) {
                g.add(GlNode().apply {
                    setPos(0f, 0f, thick * 0.5f + 0.024f); setRotX(PI.toFloat() * 0.5f)
                    addPart(GlMesh.createCylinder(radius * 0.62f, radius * 0.56f, 0.032f, 16), satinBlack)
                })
                g.add(GlNode().apply {
                    setPos(0f, 0f, thick * 0.5f + 0.034f)
                    addPart(GlMesh.createBox(radius * 1.45f, 0.022f, 0.026f), satinBlack)
                })
            }
        }

        // 1) Stepped cast-iron weighted pedestal base (smooth LatheGeometry) + accent ring
        val baseProfile = listOf(
            Vec2(0.00f, 0.000f),
            Vec2(0.46f, 0.000f),
            Vec2(0.47f, 0.016f),
            Vec2(0.455f, 0.048f),
            Vec2(0.415f, 0.068f),
            Vec2(0.365f, 0.072f),
            Vec2(0.35f, 0.095f),
            Vec2(0.28f, 0.115f),
            Vec2(0.115f, 0.122f),
            Vec2(0.102f, 0.150f),
            Vec2(0.095f, 0.215f),
            Vec2(0.00f, 0.215f)
        )
        lampRoot.add(GlNode("lamp_base_lathe").apply { addPart(GlMesh.createLathe(baseProfile, 40), matteBlack) })
        lampRoot.add(GlNode("lamp_base_ring").apply {
            setPos(0f, 0.073f, 0f); setRotX(PI.toFloat() * 0.5f)
            addPart(GlMesh.createTorus(0.358f, 0.0055f, 8, 40), satinBlack)
        })

        // Turret yaw group (local +X is forward, +Y is up, +Z is side — matches GitHub FK chain directly)
        val turretGroup = GlNode("lamp_turret_yaw").apply {
            setRotY(-lampFk.yawRad)
            lampRoot.add(this)
        }
        val localFwdX = Vec3(1f, 0f, 0f)
        val localSideZ = Vec3(0f, 0f, 1f)

        // Rear rubber strain-relief boot
        val rearEdge = localFwdX * -0.44f
        addStrut(turretGroup, rearEdge + Vec3(0f, 0.025f, 0f), rearEdge + Vec3(-0.08f, 0.022f, 0f), 0.016f, rubberCord)

        // Stamped twin vertical ear brackets rising from turret to shoulder pivot
        val earMesh = GlMesh.createBox(0.075f, 0.10f, 0.024f)
        for (sign in listOf(-1f, 1f)) {
            turretGroup.add(GlNode().apply {
                setPos(0f, 0.225f, sign * 0.056f)
                addPart(earMesh, satinBlack)
            })
        }

        // 2) Shoulder Joint (Link 1: L1, rotated around Z by shoulderPitchRad)
        val shoulderJoint = GlNode("lamp_shoulder").apply {
            setPos(0f, lampFk.turretHeight, 0f)
            setRotZ(lampFk.shoulderPitchRad)
            turretGroup.add(this)
        }
        val l1 = lampFk.lowerArmLength
        val lowerStart = Vec3(0f, 0f, 0f)
        val lowerEnd = Vec3(0f, l1, 0f)
        val lowerOffset = localSideZ * 0.064f
        val lowerFront = localFwdX * 0.032f
        val lowerRear = localFwdX * -0.032f

        addFlatBar(shoulderJoint, lowerStart + lowerOffset + lowerFront, lowerEnd + lowerOffset + lowerFront, 0.015f, 0.034f, localSideZ, matteBlack)
        addFlatBar(shoulderJoint, lowerStart - lowerOffset + lowerFront, lowerEnd - lowerOffset + lowerFront, 0.015f, 0.034f, localSideZ, matteBlack)
        addFlatBar(shoulderJoint, lowerStart + lowerOffset + lowerRear, lowerEnd + lowerOffset + lowerRear, 0.013f, 0.026f, localSideZ, satinBlack)
        addFlatBar(shoulderJoint, lowerStart - lowerOffset + lowerRear, lowerEnd - lowerOffset + lowerRear, 0.013f, 0.026f, localSideZ, satinBlack)

        for (frac in listOf(0.25f, 0.55f, 0.82f)) {
            val midPt = Vec3(lowerFront.x, l1 * frac, lowerFront.z)
            addStrut(shoulderJoint, midPt + lowerOffset, midPt - lowerOffset, 0.011f, brushedSteel)
        }
        for (sign in listOf(-1f, 1f)) {
            val sOff = localSideZ * (sign * 0.088f)
            val sA = Vec3(-0.035f, 0.075f, 0f) + sOff
            val sB = Vec3(-0.055f, l1 * 0.62f, 0f) + sOff
            addCoilSpringWithHooks(shoulderJoint, sA, sB, coils = 13, coilR = 0.024f, wireR = 0.0058f, mat = brushedSteel)
            addStrut(shoulderJoint, sA - localSideZ * (sign * 0.025f), sA, 0.009f, brushedSteel)
            addStrut(shoulderJoint, sB - localSideZ * (sign * 0.025f), sB, 0.009f, brushedSteel)
        }
        addPivotKnob(shoulderJoint, lowerStart, radius = 0.068f, thick = 0.15f, includeWing = false)

        // 3) Elbow Joint (Link 2: L2, rotated around Z by elbowPitchRad)
        val elbowJoint = GlNode("lamp_elbow").apply {
            setPos(0f, l1, 0f)
            setRotZ(lampFk.elbowPitchRad)
            shoulderJoint.add(this)
        }
        val l2 = lampFk.upperArmLength
        val upperStart = Vec3(0f, 0f, 0f)
        val upperEnd = Vec3(0f, l2, 0f)
        val upperOffset = localSideZ * 0.05f
        val upperTopShift = localFwdX * -0.048f

        addFlatBar(elbowJoint, upperStart + upperOffset, upperEnd + upperOffset, 0.015f, 0.030f, localSideZ, matteBlack)
        addFlatBar(elbowJoint, upperStart - upperOffset, upperEnd - upperOffset, 0.015f, 0.030f, localSideZ, matteBlack)
        addStrut(elbowJoint, upperStart + upperTopShift, upperEnd + upperTopShift, 0.012f, satinBlack)

        for (frac in listOf(0.28f, 0.62f, 0.85f)) {
            val midPt = Vec3(0f, l2 * frac, 0f)
            addStrut(elbowJoint, midPt + upperOffset, midPt - upperOffset, 0.012f, brushedSteel)
        }
        for (sign in listOf(-1f, 1f)) {
            val sOff = localSideZ * (sign * 0.072f)
            val uA = Vec3(0.072f, 0.015f, 0f) + sOff
            val uB = Vec3(0.036f, l2 * 0.50f, 0f) + sOff
            addCoilSpringWithHooks(elbowJoint, uA, uB, coils = 11, coilR = 0.019f, wireR = 0.0048f, mat = brushedSteel)
            addStrut(elbowJoint, uA - localSideZ * (sign * 0.02f), uA, 0.008f, brushedSteel)
            addStrut(elbowJoint, uB - localSideZ * (sign * 0.02f), uB, 0.008f, brushedSteel)
        }
        addPivotKnob(elbowJoint, upperStart, radius = 0.078f, thick = 0.165f, includeWing = true)

        // Braided black power cord routed smoothly through FK arm coordinates
        val fkBasePt = lampFk.localBasePivot
        val fkElbowPt = lampFk.localElbowPivot
        val fkWristPt = lampFk.localWristPivot
        val fkDir = lampFk.dirXZ
        val fkSide = lampFk.sideAxis
        val rearEdgeWorldLocal = fkDir * -0.44f
        val cordPts = listOf(
            rearEdgeWorldLocal + Vec3(0f, 0.022f, 0f),
            rearEdgeWorldLocal + fkDir * -0.18f + Vec3(0f, 0.018f, 0f),
            fkDir * -0.26f + Vec3(0f, 0.14f, 0f) + fkSide * 0.03f,
            fkBasePt + (fkElbowPt - fkBasePt) * 0.45f + fkDir * -0.08f + fkSide * 0.02f,
            fkElbowPt + fkDir * -0.11f + Vec3(0f, 0.03f, 0f),
            fkElbowPt + (fkWristPt - fkElbowPt) * 0.50f + Vec3(0f, -0.05f, 0f),
            fkWristPt + fkDir * -0.03f + Vec3(0f, -0.05f, 0f),
            fkWristPt + fkDir * 0.03f + Vec3(0f, 0.01f, 0f)
        )
        lampRoot.add(GlNode("braided_cord").apply { addPart(GlMesh.createTubeCatmullRom(cordPts, 40, 0.0095f, 7), rubberCord) })

        // 4) Wrist Joint (Link 3: rotated around Z by wristPitchRad) + TRUE HEMISPHERE SHADE + CAPSULE DOME
        val wristJoint = GlNode("lamp_wrist").apply {
            setPos(0f, l2, 0f)
            setRotZ(lampFk.wristPitchRad)
            elbowJoint.add(this)
        }
        addPivotKnob(wristJoint, Vec3(), radius = 0.052f, thick = 0.112f, includeWing = true)

        val shadeGroup = GlNode("lamp_head_shade").apply {
            setPos(0f, -lampFk.wristToMouthOffset, 0f)
            wristJoint.add(this)
        }
        val rMouth = 0.365f
        val hemiPts = ArrayList<Vec2>(23)
        val arcSegs = 22
        for (i in 0..arcSegs) {
            val theta = (i.toFloat() / arcSegs) * 1.204f
            hemiPts.add(Vec2(rMouth * cos(theta), rMouth * sin(theta)))
        }
        shadeGroup.add(GlNode("shade_outer").apply { addPart(GlMesh.createLathe(hemiPts, 44), matteBlack) })
        val innerPts = hemiPts.map { v -> Vec2((v.x - 0.01f).coerceAtLeast(0.01f), v.y - 0.005f) }.reversed()
        shadeGroup.add(GlNode("shade_inner").apply { addPart(GlMesh.createLathe(innerPts, 36), reflectorMat) })

        // Brushed steel rolled lip rim ring at mouth opening + socket cup + neck collar bezel
        shadeGroup.add(GlNode("shade_lip").apply {
            setPos(0f, 0f, 0f); setRotX(PI.toFloat() * 0.5f)
            addPart(GlMesh.createTorus(rMouth - 0.002f, 0.011f, 10, 44), brushedSteel)
        })
        shadeGroup.add(GlNode("inner_socket").apply {
            setPos(0f, 0.285f, 0f)
            addPart(GlMesh.createCylinder(0.052f, 0.068f, 0.11f, 18), brushedSteel)
        })
        shadeGroup.add(GlNode("neck_collar").apply {
            setPos(0f, 0.342f, 0f); setRotX(PI.toFloat() * 0.5f)
            addPart(GlMesh.createTorus(0.134f, 0.011f, 10, 32), brushedSteel)
        })

        // Smooth rounded capsule dome top housing
        val capR = 0.128f
        val capPts = ArrayList<Vec2>(18)
        capPts.add(Vec2(capR * 1.03f, 0.335f))
        capPts.add(Vec2(capR, 0.355f))
        capPts.add(Vec2(capR, 0.505f))
        for (i in 1..14) {
            val a = (i.toFloat() / 14f) * (PI.toFloat() * 0.5f)
            capPts.add(Vec2((capR * cos(a)).coerceAtLeast(0f), 0.505f + capR * sin(a)))
        }
        shadeGroup.add(GlNode("capsule_dome").apply { addPart(GlMesh.createLathe(capPts, 34), satinBlack) })

        // 12 radial ventilation louvers encircling capsule dome shoulder
        val ventTick = GlMesh.createBox(0.016f, 0.044f, 0.012f)
        for (i in 0 until 12) {
            val ang = (i.toFloat() / 12f) * PI.toFloat() * 2f
            shadeGroup.add(GlNode().apply {
                setPos(cos(ang) * (capR - 0.002f), 0.455f, sin(ang) * (capR - 0.002f))
                setRotY(-ang + PI.toFloat() * 0.5f)
                addPart(ventTick, ventSlotMat)
            })
        }

        // Top rotary switch collar + knob crowning the capsule dome
        shadeGroup.add(GlNode("switch_collar").apply {
            setPos(0f, 0.633f, 0f)
            addPart(GlMesh.createCylinder(0.028f, 0.032f, 0.018f, 16), brushedSteel)
        })
        shadeGroup.add(GlNode("switch_knob").apply {
            setPos(0f, 0.655f, 0f)
            addPart(GlMesh.createCylinder(0.022f, 0.020f, 0.042f, 16), matteBlack)
        })

        // Warm recessed bulb
        shadeGroup.add(GlNode("bulb").apply {
            setPos(0f, 0.165f, 0f)
            addPart(GlMesh.createSphere(0.088f, 18, 14), bulbMat)
        })

        // Continuous power cord connecting architect lamp strain-relief boot -> rear-left desk edge -> gap beside outlet -> under-desk Schuko plug
        val boot = origin + fkDir * (-0.52f * ls) + Vec3(0f, 0.022f * ls, 0f)
        val backDir = (fkDir * -1f).normalized()
        val deskRearZ = -BookMath.RoomDims.deskD * 0.5f
        val wallInteriorZ = BookMath.RoomDims.frontWallZ + BookMath.m(0.025f)
        val gapMidZ = (deskRearZ + wallInteriorZ) * 0.5f
        val cordRadius = 0.024f
        val tabletopCordY = cordRadius
        // Dead-center X between left desk leg inner face (-4.353) and outlet plate left edge (-4.099)
        val clearDropX = -4.226f
        val wallCordPts = listOf(
            boot,
            Vec3(
                boot.x + backDir.x * 0.26f,
                tabletopCordY + 0.012f,
                boot.z + backDir.z * 0.26f
            ),
            Vec3(minOf(boot.x - 0.14f, -4.44f), tabletopCordY, minOf(boot.z - 0.22f, -1.98f)),
            Vec3(-4.26f, tabletopCordY, deskRearZ + 0.24f),
            Vec3(clearDropX, tabletopCordY - 0.01f, deskRearZ - 0.045f),
            Vec3(clearDropX, -0.26f, gapMidZ),
            Vec3(clearDropX, -1.75f, gapMidZ),
            Vec3(clearDropX, -3.35f, gapMidZ),
            Vec3(-4.18f, outletPlugTipWorld.y - 0.34f, gapMidZ + 0.06f),
            Vec3(-3.98f, outletPlugTipWorld.y - 0.62f, outletPlugTipWorld.z - 0.12f),
            Vec3(outletPlugTipWorld.x + 0.02f, outletPlugTipWorld.y - 0.58f, outletPlugTipWorld.z),
            Vec3(outletPlugTipWorld.x, outletPlugTipWorld.y - 0.28f, outletPlugTipWorld.z),
            Vec3(outletPlugTipWorld.x, outletPlugTipWorld.y + 0.06f, outletPlugTipWorld.z)
        )
        propsRoot.add(GlNode("wall_cord").apply {
            addPart(GlMesh.createTubeCatmullRom(wallCordPts, 72, cordRadius, 8), rubberCord)
        })

        // Conic spot rig + soft spotlight pool + Fresnel beam cones
        val flashCfg = BookMath.getDeskLampFlashlightConfig(TimeOfDay.DAY)
        lampSpotRig = BookMath.computeDeskLampConicSpotRig(
            mouthCenterWorld = lampFk.worldMouthCenter,
            beamDirWorld = lampFk.beamDir,
            mouthRadiusWorld = lampFk.mouthRadiusWorld,
            deskY = 0.017f,
            divergenceRad = flashCfg.divergenceRad
        )

        val poolTex = GlTextureUtils.uploadBitmap(ProceduralTextures.createFlashlightPoolBitmap(84), repeat = false, nearest = true)
        ownedTextures.add(poolTex)
        spotPoolMat = GlMaterial(
            baseColorHex = 0xFFECCF, textureId = poolTex, alpha = 0f,
            unlit = true, isTransparent = true, isAdditive = true, polygonOffset = true,
            depthWrite = false, doubleSided = false, castShadow = false, receiveShadow = false
        )
        val conic = lampSpotRig.deskConic
        val poolMesh = GlMesh.createPlane(conic.radiusMajor * 2f, conic.radiusMinor * 2f)
        spotPoolNode = GlNode("spot_pool").apply {
            setPos(conic.centerX, 0.0172f, conic.centerZ)
            setEulerYXZ(-PI.toFloat() * 0.5f, -conic.azimuthRad, 0f)
            visible = false
            renderOrder = 3
            addPart(poolMesh, spotPoolMat)
            propsRoot.add(this)
        }

        val beamRaw = BookMath.computeCorotBeamConeGeometryData(
            mouthCenter = lampFk.worldMouthCenter,
            mouthAxisDir = lampFk.beamDir,
            mouthRadius = lampSpotRig.effectiveMouthRadiusWorld,
            coneApex = lampSpotRig.coneApexWorld,
            deskY = 0.017f,
            radialSegments = 32
        )
        beamConeMat = GlMaterial(
            baseColorHex = flashCfg.spotColorHex, isAdditiveBeam = true, beamInnerMode = false,
            beamOpacity = 0f, isTransparent = true, depthWrite = false, doubleSided = false, castShadow = false, receiveShadow = false
        )
        beamConeNode = GlNode("beam_cone").apply {
            visible = false
            renderOrder = 4
            addPart(GlMesh.fromRaw(beamRaw), beamConeMat)
            propsRoot.add(this)
        }

        val innerLen = (0.165f * ls).coerceAtLeast(0.08f)
        val innerMesh = GlMesh.createCylinder(0.002f, lampSpotRig.effectiveMouthRadiusWorld, innerLen, 24, openEnded = true)
        innerConeMat = GlMaterial(
            baseColorHex = flashCfg.spotColorHex, isAdditiveBeam = true, beamInnerMode = true,
            beamOpacity = 0f, isTransparent = true, depthWrite = false, doubleSided = false, castShadow = false, receiveShadow = false
        )
        val qInner = Quat.fromUnitVectors(Vec3(0f, -1f, 0f), lampFk.beamDir)
        val innerMid = lampFk.worldMouthCenter - lampFk.beamDir * (innerLen * 0.5f)
        innerConeNode = GlNode("inner_cone").apply {
            setPos(innerMid.x, innerMid.y, innerMid.z)
            quaternion = qInner
            visible = false
            renderOrder = 5
            addPart(innerMesh, innerConeMat)
            propsRoot.add(this)
        }
    }

    fun syncLighting(timeOfDay: TimeOfDay, deskLampOn: Boolean) {
        if (!::bulbMat.isInitialized) return
        val flash = BookMath.getDeskLampFlashlightConfig(timeOfDay)
        bulbMat.emissiveHex = if (deskLampOn) 0xFFE1AE else 0x1A1208
        bulbMat.emissiveIntensity = if (deskLampOn) flash.bulbEmissiveIntensity else 0.03f
        reflectorMat.emissiveIntensity = if (deskLampOn) flash.reflectorEmissiveIntensity else 0f

        spotPoolNode.visible = deskLampOn
        spotPoolMat.alpha = if (deskLampOn) flash.deskPoolOpacity else 0f
        spotPoolMat.baseColorHex = 0xFFECCF

        beamConeNode.visible = deskLampOn
        beamConeMat.beamOpacity = if (deskLampOn) flash.beamConeOpacity * 1.55f else 0f
        beamConeMat.baseColorHex = flash.spotColorHex

        innerConeNode.visible = deskLampOn
        innerConeMat.beamOpacity = if (deskLampOn) flash.innerConeOpacity * 1.55f else 0f
        innerConeMat.baseColorHex = flash.spotColorHex
    }

    fun release() {
        ownedTextures.forEach { GlTextureUtils.deleteTexture(it) }
        ownedTextures.clear()
        propsRoot.releaseMeshesRecursive()
        lampRoot.releaseMeshesRecursive()
    }
}
