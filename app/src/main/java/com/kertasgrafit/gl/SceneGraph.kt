package com.kertasgrafit.gl

import com.kertasgrafit.engine.Vec2
import com.kertasgrafit.engine.Vec3
import kotlin.math.abs

class GlMaterial(
    var baseColorHex: Int = 0xFFFFFF,
    var emissiveHex: Int = 0x000000,
    var emissiveIntensity: Float = 0f,
    var roughness: Float = 0.6f,
    var metalness: Float = 0.0f,
    var specularStrength: Float = 1.0f,
    var alpha: Float = 1.0f,
    var textureId: Int = 0,
    var texRepeat: Vec2 = Vec2(1f, 1f),
    var texRot180: Boolean = false,
    var texFlipU: Boolean = false,
    var unlit: Boolean = false,
    var disableFog: Boolean = false,
    var excludeSpotLight: Boolean = false,
    var receiveShadow: Boolean = true,
    var castShadow: Boolean = true,
    var doubleSided: Boolean = false,
    var depthWrite: Boolean = true,
    var isTransparent: Boolean = false,
    var isAdditive: Boolean = false,
    var polygonOffset: Boolean = false,
    var isAdditiveBeam: Boolean = false,
    var beamInnerMode: Boolean = false,
    var beamOpacity: Float = 0.05f
) {
    fun copy(): GlMaterial = GlMaterial(
        baseColorHex = baseColorHex,
        emissiveHex = emissiveHex,
        emissiveIntensity = emissiveIntensity,
        roughness = roughness,
        metalness = metalness,
        specularStrength = specularStrength,
        alpha = alpha,
        textureId = textureId,
        texRepeat = texRepeat,
        texRot180 = texRot180,
        texFlipU = texFlipU,
        unlit = unlit,
        disableFog = disableFog,
        excludeSpotLight = excludeSpotLight,
        receiveShadow = receiveShadow,
        castShadow = castShadow,
        doubleSided = doubleSided,
        depthWrite = depthWrite,
        isTransparent = isTransparent,
        isAdditive = isAdditive,
        polygonOffset = polygonOffset,
        isAdditiveBeam = isAdditiveBeam,
        beamInnerMode = beamInnerMode,
        beamOpacity = beamOpacity
    )
}

data class LocalBounds(val halfW: Float, val halfH: Float, val halfD: Float, val center: Vec3)

class Frustum {
    // 6 normalized planes: left, right, bottom, top, near, far (a, b, c, d)
    private val planes = FloatArray(24)

    fun setFromViewProj(m: FloatArray) {
        setPlane(0, m[3] + m[0], m[7] + m[4], m[11] + m[8], m[15] + m[12])   // Left
        setPlane(1, m[3] - m[0], m[7] - m[4], m[11] - m[8], m[15] - m[12])   // Right
        setPlane(2, m[3] + m[1], m[7] + m[5], m[11] + m[9], m[15] + m[13])   // Bottom
        setPlane(3, m[3] - m[1], m[7] - m[5], m[11] - m[9], m[15] - m[13])   // Top
        setPlane(4, m[3] + m[2], m[7] + m[6], m[11] + m[10], m[15] + m[14])  // Near
        setPlane(5, m[3] - m[2], m[7] - m[6], m[11] - m[10], m[15] - m[14])  // Far
    }

    private fun setPlane(idx: Int, a: Float, b: Float, c: Float, d: Float) {
        val len = kotlin.math.sqrt((a * a + b * b + c * c).toDouble()).toFloat()
        val inv = if (len > 1e-6f) 1f / len else 1f
        val off = idx * 4
        planes[off] = a * inv
        planes[off + 1] = b * inv
        planes[off + 2] = c * inv
        planes[off + 3] = d * inv
    }

    fun intersectsAabb(
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        pad: Float = 0.15f
    ): Boolean {
        val x0 = minX - pad; val y0 = minY - pad; val z0 = minZ - pad
        val x1 = maxX + pad; val y1 = maxY + pad; val z1 = maxZ + pad
        var i = 0
        while (i < 24) {
            val a = planes[i]
            val b = planes[i + 1]
            val c = planes[i + 2]
            val d = planes[i + 3]
            val px = if (a >= 0f) x1 else x0
            val py = if (b >= 0f) y1 else y0
            val pz = if (c >= 0f) z1 else z0
            if (a * px + b * py + c * pz + d < 0f) return false
            i += 4
        }
        return true
    }
}

class GlPart(
    val mesh: GlMesh,
    val materials: List<GlMaterial>,
    var localBounds: LocalBounds? = null
) {
    constructor(mesh: GlMesh, material: GlMaterial) : this(mesh, listOf(material))

    var worldBoundsValid: Boolean = false
    var worldMinX: Float = 0f
    var worldMinY: Float = 0f
    var worldMinZ: Float = 0f
    var worldMaxX: Float = 0f
    var worldMaxY: Float = 0f
    var worldMaxZ: Float = 0f

    fun updateWorldBounds(m: FloatArray) {
        val b = getOrComputeBounds()
        // Fast exact transformed AABB using center + |linear 3x3| * half-extents (Arvo's method)
        val cx = b.center.x; val cy = b.center.y; val cz = b.center.z
        val hx = b.halfW; val hy = b.halfH; val hz = b.halfD
        val wcx = m[0] * cx + m[4] * cy + m[8] * cz + m[12]
        val wcy = m[1] * cx + m[5] * cy + m[9] * cz + m[13]
        val wcz = m[2] * cx + m[6] * cy + m[10] * cz + m[14]
        val whx = abs(m[0]) * hx + abs(m[4]) * hy + abs(m[8]) * hz
        val why = abs(m[1]) * hx + abs(m[5]) * hy + abs(m[9]) * hz
        val whz = abs(m[2]) * hx + abs(m[6]) * hy + abs(m[10]) * hz
        worldMinX = wcx - whx; worldMaxX = wcx + whx
        worldMinY = wcy - why; worldMaxY = wcy + why
        worldMinZ = wcz - whz; worldMaxZ = wcz + whz
        worldBoundsValid = true
    }

    fun getOrComputeBounds(): LocalBounds {
        localBounds?.let { return it }
        val p = mesh.positions
        if (p.isEmpty()) {
            return LocalBounds(0.01f, 0.01f, 0.01f, Vec3()).also { localBounds = it }
        }
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        var i = 0
        while (i < p.size) {
            val x = p[i]; val y = p[i + 1]; val z = p[i + 2]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            i += 3
        }
        val b = LocalBounds(
            halfW = kotlin.math.max(0.005f, (maxX - minX) * 0.5f),
            halfH = kotlin.math.max(0.005f, (maxY - minY) * 0.5f),
            halfD = kotlin.math.max(0.005f, (maxZ - minZ) * 0.5f),
            center = Vec3((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f)
        )
        localBounds = b
        return b
    }
}

class DrawableItem(
    val worldMatrix: FloatArray,
    val normalMatrix: FloatArray,
    val mesh: GlMesh,
    val range: SubMeshRange,
    val material: GlMaterial,
    val renderOrder: Int = 0
)

data class RaycastHit(
    val node: GlNode,
    val tag: String,
    val distance: Float,
    val worldPoint: Vec3,
    val localPoint: Vec3,
    val uv: Vec2? = null
)

class GlNode(val name: String = "") {
    var position: Vec3 = Vec3()
        set(value) {
            if (field != value) {
                field = value
                worldDirty = true
            }
        }
    var quaternion: Quat = Quat.IDENTITY
        set(value) {
            if (field != value) {
                field = value
                worldDirty = true
            }
        }
    var scale: Vec3 = Vec3(1f, 1f, 1f)
        set(value) {
            if (field != value) {
                field = value
                worldDirty = true
            }
        }
    var visible: Boolean = true
    var skipFrustumCull: Boolean = false
    var renderOrder: Int = 0
    var hitTag: String? = null
    var hitHalfExtents: Vec3? = null

    private var worldDirty: Boolean = true

    val parts = ArrayList<GlPart>()
    val children = ArrayList<GlNode>()

    val localMatrix = Mat4.identity()
    val worldMatrix = Mat4.identity()
    val normalMatrix = FloatArray(9).apply { this[0] = 1f; this[4] = 1f; this[8] = 1f }
    val invWorldMatrix = Mat4.identity()

    fun markTransformDirty() {
        worldDirty = true
    }

    fun setPos(x: Float, y: Float, z: Float) {
        if (position.x != x || position.y != y || position.z != z) {
            position = Vec3(x, y, z)
        }
    }

    fun setScale(sx: Float, sy: Float = sx, sz: Float = sx) {
        if (scale.x != sx || scale.y != sy || scale.z != sz) {
            scale = Vec3(sx, sy, sz)
        }
    }

    fun setEulerXYZ(rx: Float, ry: Float, rz: Float) {
        quaternion = Quat.fromEulerXYZ(rx, ry, rz)
    }

    fun setEulerYXZ(rx: Float, ry: Float, rz: Float) {
        quaternion = Quat.fromEulerYXZ(rx, ry, rz)
    }

    fun setRotX(rx: Float) {
        quaternion = Quat.fromEulerXYZ(rx, 0f, 0f)
    }

    fun setRotY(ry: Float) {
        quaternion = Quat.fromEulerXYZ(0f, ry, 0f)
    }

    fun setRotZ(rz: Float) {
        quaternion = Quat.fromEulerXYZ(0f, 0f, rz)
    }

    fun add(child: GlNode): GlNode {
        child.worldDirty = true
        children.add(child)
        return child
    }

    fun addPart(mesh: GlMesh, material: GlMaterial): GlPart {
        val part = GlPart(mesh, material)
        parts.add(part)
        worldDirty = true
        return part
    }

    fun addPart(mesh: GlMesh, materials: List<GlMaterial>): GlPart {
        val part = GlPart(mesh, materials)
        parts.add(part)
        worldDirty = true
        return part
    }

    fun clearChildren() {
        children.clear()
        worldDirty = true
    }

    fun updateWorldMatrices(
        parentWorld: FloatArray? = null,
        parentVisible: Boolean = true,
        parentDirty: Boolean = false
    ) {
        if (!visible || !parentVisible) return
        val mustUpdate = worldDirty || parentDirty
        if (mustUpdate) {
            Mat4.composeFromQuat(
                localMatrix,
                position.x, position.y, position.z,
                quaternion.x, quaternion.y, quaternion.z, quaternion.w,
                scale.x, scale.y, scale.z
            )
            if (parentWorld != null) {
                Mat4.multiply(worldMatrix, parentWorld, localMatrix)
            } else {
                localMatrix.copyInto(worldMatrix)
            }
            Mat4.extractNormalMat3(normalMatrix, worldMatrix)
            for (pIdx in 0 until parts.size) {
                parts[pIdx].updateWorldBounds(worldMatrix)
            }
            worldDirty = false
        } else {
            for (pIdx in 0 until parts.size) {
                val part = parts[pIdx]
                if (!part.worldBoundsValid) part.updateWorldBounds(worldMatrix)
            }
        }
        for (i in 0 until children.size) {
            children[i].updateWorldMatrices(worldMatrix, true, mustUpdate)
        }
    }

    fun collectDrawables(
        opaqueOut: MutableList<DrawableItem>,
        transparentOut: MutableList<DrawableItem>,
        beamOut: MutableList<DrawableItem>,
        shadowOut: MutableList<DrawableItem>?,
        cameraFrustum: Frustum? = null,
        shadowFrustum: Frustum? = null
    ) {
        if (!visible) return
        for (pIdx in 0 until parts.size) {
            val part = parts[pIdx]
            val ranges = part.mesh.subRanges
            if (ranges.isEmpty()) continue
            val inCam = skipFrustumCull || cameraFrustum == null || !part.worldBoundsValid ||
                cameraFrustum.intersectsAabb(
                    part.worldMinX, part.worldMinY, part.worldMinZ,
                    part.worldMaxX, part.worldMaxY, part.worldMaxZ,
                    pad = 0.18f
                )
            val needShadowCheck = shadowOut != null
            if (!inCam && !needShadowCheck) continue
            val inShadow = needShadowCheck && (skipFrustumCull || shadowFrustum == null || !part.worldBoundsValid ||
                shadowFrustum.intersectsAabb(
                    part.worldMinX, part.worldMinY, part.worldMinZ,
                    part.worldMaxX, part.worldMaxY, part.worldMaxZ,
                    pad = 0.25f
                ))
            if (!inCam && !inShadow) continue

            for (rIdx in 0 until ranges.size) {
                val range = ranges[rIdx]
                val mat = if (range.materialIndex < part.materials.size) {
                    part.materials[range.materialIndex]
                } else {
                    part.materials[0]
                }
                if (mat.alpha <= 0.001f) continue
                val item = DrawableItem(worldMatrix, normalMatrix, part.mesh, range, mat, renderOrder)
                if (inShadow && mat.castShadow && !mat.isAdditiveBeam && !mat.isTransparent) {
                    shadowOut!!.add(item)
                }
                if (inCam) {
                    when {
                        mat.isAdditiveBeam -> beamOut.add(item)
                        mat.isTransparent || mat.alpha < 0.999f -> transparentOut.add(item)
                        else -> opaqueOut.add(item)
                    }
                }
            }
        }
        for (cIdx in 0 until children.size) {
            children[cIdx].collectDrawables(opaqueOut, transparentOut, beamOut, shadowOut, cameraFrustum, shadowFrustum)
        }
    }

    fun raycastTagged(ray: Ray, allowedTags: Set<String>, outHits: MutableList<RaycastHit>) {
        if (!visible) return
        val tag = hitTag
        if (tag != null && tag in allowedTags) {
            val hasInverse = Mat4.invert(invWorldMatrix, worldMatrix)
            if (hasInverse) {
                val ext = hitHalfExtents
                val bounds = if (ext != null) {
                    LocalBounds(ext.x, ext.y, ext.z, Vec3())
                } else if (parts.isNotEmpty()) {
                    parts[0].getOrComputeBounds()
                } else null

                if (bounds != null) {
                    val t = ray.intersectLocalBox(
                        invWorldMatrix,
                        bounds.halfW,
                        bounds.halfH,
                        bounds.halfD
                    )
                    if (t != null) {
                        val worldPt = ray.origin + ray.dir * t
                        val localPt = Mat4.transformPoint(invWorldMatrix, worldPt)
                        // Plane UV mapping when acting on XY plane (createPlane)
                        val u = (localPt.x / (bounds.halfW * 2f) + 0.5f).coerceIn(0f, 1f)
                        val v = (0.5f - localPt.y / (bounds.halfH * 2f)).coerceIn(0f, 1f)
                        outHits.add(RaycastHit(this, tag, t, worldPt, localPt, Vec2(u, v)))
                    }
                }
            }
        }
        for (i in 0 until children.size) {
            children[i].raycastTagged(ray, allowedTags, outHits)
        }
    }

    fun releaseMeshesRecursive() {
        for (part in parts) {
            part.mesh.release()
        }
        for (child in children) {
            child.releaseMeshesRecursive()
        }
    }
}

fun raycastNodes(ray: Ray, roots: List<GlNode>, tags: Set<String>): RaycastHit? {
    val hits = ArrayList<RaycastHit>(8)
    for (root in roots) {
        root.raycastTagged(ray, tags, hits)
    }
    if (hits.isEmpty()) return null
    var best = hits[0]
    for (i in 1 until hits.size) {
        if (hits[i].distance < best.distance) best = hits[i]
    }
    return best
}

fun raycastBestPlaneUv(ray: Ray, pageNode: GlNode, pageW: Float, pageH: Float): RaycastHit? {
    if (!pageNode.visible) return null
    if (!Mat4.invert(pageNode.invWorldMatrix, pageNode.worldMatrix)) return null
    val lo = Mat4.transformPoint(pageNode.invWorldMatrix, ray.origin)
    val ld = Mat4.transformDir(pageNode.invWorldMatrix, ray.dir)
    if (abs(ld.z) < 1e-5f) return null
    val t = -lo.z / ld.z
    if (t <= 0f) return null
    val lx = lo.x + ld.x * t
    val ly = lo.y + ld.y * t
    val hw = pageW * 0.5f
    val hh = pageH * 0.5f
    if (lx < -hw || lx > hw || ly < -hh || ly > hh) return null
    val worldPt = Mat4.transformPoint(pageNode.worldMatrix, Vec3(lx, ly, 0f))
    val worldDist = worldPt.distanceTo(ray.origin)
    val u = (lx / pageW + 0.5f).coerceIn(0f, 1f)
    val v = (0.5f - ly / pageH).coerceIn(0f, 1f)
    return RaycastHit(pageNode, pageNode.hitTag ?: "page", worldDist, worldPt, Vec3(lx, ly, 0f), Vec2(u, v))
}
