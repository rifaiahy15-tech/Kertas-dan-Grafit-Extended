package com.kertasgrafit.gl

import android.opengl.GLES30
import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.engine.Vec2
import com.kertasgrafit.engine.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class SubMeshRange(val indexOffset: Int, val indexCount: Int, val materialIndex: Int)

class GlMesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    val indices: ShortArray,
    val subRanges: List<SubMeshRange> = listOf(SubMeshRange(0, indices.size, 0)),
    private val dynamicPositions: Boolean = false
) {
    private var vaoId = 0
    private var vboPosId = 0
    private var vboNormId = 0
    private var vboUvId = 0
    private var iboId = 0
    private var uploaded = false

    private var dynPosBuf: FloatBuffer? = null
    private var dynNormBuf: FloatBuffer? = null

    private fun ensureUploaded() {
        if (uploaded) return
        uploaded = true

        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        vaoId = vaos[0]

        val bufs = IntArray(4)
        GLES30.glGenBuffers(4, bufs, 0)
        vboPosId = bufs[0]
        vboNormId = bufs[1]
        vboUvId = bufs[2]
        iboId = bufs[3]

        GLES30.glBindVertexArray(vaoId)

        val posBuf = toFloatBuffer(positions)
        val normBuf = toFloatBuffer(normals)
        val uvBuf = toFloatBuffer(uvs)
        val idxBuf = toShortBuffer(indices)
        if (dynamicPositions) {
            dynPosBuf = posBuf
            dynNormBuf = normBuf
        }

        val usage = if (dynamicPositions) GLES30.GL_DYNAMIC_DRAW else GLES30.GL_STATIC_DRAW

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboPosId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, positions.size * 4, posBuf, usage)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboNormId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, normals.size * 4, normBuf, usage)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 0, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboUvId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, uvs.size * 4, uvBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 0, 0)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboId)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, idxBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindVertexArray(0)
    }

    fun updateDynamicPositionsNormals(newPos: FloatArray, newNorm: FloatArray) {
        newPos.copyInto(positions)
        newNorm.copyInto(normals)
        if (!uploaded) return
        val pb = dynPosBuf ?: toFloatBuffer(positions).also { dynPosBuf = it }
        val nb = dynNormBuf ?: toFloatBuffer(normals).also { dynNormBuf = it }
        pb.clear(); pb.put(positions); pb.flip()
        nb.clear(); nb.put(normals); nb.flip()

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboPosId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, positions.size * 4, pb)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboNormId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, normals.size * 4, nb)
    }

    fun drawAll() {
        ensureUploaded()
        if (lastBoundVao != vaoId) {
            GLES30.glBindVertexArray(vaoId)
            lastBoundVao = vaoId
        }
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indices.size, GLES30.GL_UNSIGNED_SHORT, 0)
    }

    fun drawSubRange(range: SubMeshRange) {
        ensureUploaded()
        if (lastBoundVao != vaoId) {
            GLES30.glBindVertexArray(vaoId)
            lastBoundVao = vaoId
        }
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, range.indexCount, GLES30.GL_UNSIGNED_SHORT, range.indexOffset * 2)
    }

    fun release() {
        if (!uploaded) return
        uploaded = false
        if (lastBoundVao == vaoId) {
            GLES30.glBindVertexArray(0)
            lastBoundVao = -1
        }
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(4, intArrayOf(vboPosId, vboNormId, vboUvId, iboId), 0)
        vaoId = 0
    }

    companion object {
        @Volatile
        private var lastBoundVao: Int = -1

        fun resetBindCache() {
            lastBoundVao = -1
        }

        private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(arr); position(0)
            }

        private fun toShortBuffer(arr: ShortArray): ShortBuffer =
            ByteBuffer.allocateDirect(arr.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                put(arr); position(0)
            }

        fun fromRaw(raw: BookMath.RawMeshArrays, dynamic: Boolean = false): GlMesh =
            GlMesh(raw.positions, raw.normals, raw.uvs, raw.indices, dynamicPositions = dynamic)

        fun createPlane(
            w: Float,
            h: Float,
            segX: Int = 1,
            segY: Int = 1,
            dynamic: Boolean = false
        ): GlMesh {
            val gx = max(1, segX)
            val gy = max(1, segY)
            val cols = gx + 1
            val rows = gy + 1
            val vCount = cols * rows
            val pos = FloatArray(vCount * 3)
            val norm = FloatArray(vCount * 3)
            val uvs = FloatArray(vCount * 2)
            val idx = ShortArray(gx * gy * 6)

            var vi = 0
            for (iy in 0 until rows) {
                val fy = iy.toFloat() / gy
                val y = (0.5f - fy) * h
                for (ix in 0 until cols) {
                    val fx = ix.toFloat() / gx
                    val x = (fx - 0.5f) * w
                    pos[vi * 3] = x
                    pos[vi * 3 + 1] = y
                    pos[vi * 3 + 2] = 0f
                    norm[vi * 3] = 0f
                    norm[vi * 3 + 1] = 0f
                    norm[vi * 3 + 2] = 1f
                    uvs[vi * 2] = fx
                    uvs[vi * 2 + 1] = fy // v=0 at top (+y), v=1 at bottom (-y) matching GLUtils Bitmap top-down
                    vi++
                }
            }
            var ii = 0
            for (iy in 0 until gy) {
                for (ix in 0 until gx) {
                    val a = iy * cols + ix
                    val b = (iy + 1) * cols + ix
                    val c = (iy + 1) * cols + (ix + 1)
                    val d = iy * cols + (ix + 1)
                    idx[ii++] = a.toShort(); idx[ii++] = b.toShort(); idx[ii++] = d.toShort()
                    idx[ii++] = b.toShort(); idx[ii++] = c.toShort(); idx[ii++] = d.toShort()
                }
            }
            return GlMesh(pos, norm, uvs, idx, dynamicPositions = dynamic)
        }

        fun createBox(
            w: Float,
            h: Float,
            d: Float,
            perFaceGroups: Boolean = false,
            openEnded: Boolean = false
        ): GlMesh {
            val hw = w * 0.5f; val hh = h * 0.5f; val hd = d * 0.5f
            val faceCount = if (openEnded) 4 else 6
            val pos = FloatArray(faceCount * 4 * 3)
            val norm = FloatArray(faceCount * 4 * 3)
            val uvs = FloatArray(faceCount * 4 * 2)
            val idx = ShortArray(faceCount * 6)
            val ranges = ArrayList<SubMeshRange>(faceCount)

            var vOff = 0
            var iOff = 0
            fun addFace(
                nx: Float, ny: Float, nz: Float,
                p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3,
                matIdx: Int
            ) {
                val pts = arrayOf(p0, p1, p2, p3)
                val uvCoords = floatArrayOf(0f, 0f, 0f, 1f, 1f, 1f, 1f, 0f)
                for (k in 0 until 4) {
                    val vi = vOff + k
                    pos[vi * 3] = pts[k].x; pos[vi * 3 + 1] = pts[k].y; pos[vi * 3 + 2] = pts[k].z
                    norm[vi * 3] = nx; norm[vi * 3 + 1] = ny; norm[vi * 3 + 2] = nz
                    uvs[vi * 2] = uvCoords[k * 2]; uvs[vi * 2 + 1] = uvCoords[k * 2 + 1]
                }
                idx[iOff] = vOff.toShort()
                idx[iOff + 1] = (vOff + 1).toShort()
                idx[iOff + 2] = (vOff + 2).toShort()
                idx[iOff + 3] = vOff.toShort()
                idx[iOff + 4] = (vOff + 2).toShort()
                idx[iOff + 5] = (vOff + 3).toShort()
                ranges.add(SubMeshRange(iOff, 6, matIdx))
                vOff += 4
                iOff += 6
            }

            // Three.js material slot order: 0:+X, 1:-X, 2:+Y, 3:-Y, 4:+Z, 5:-Z
            addFace(1f, 0f, 0f, Vec3(hw, hh, hd), Vec3(hw, -hh, hd), Vec3(hw, -hh, -hd), Vec3(hw, hh, -hd), 0)
            addFace(-1f, 0f, 0f, Vec3(-hw, hh, -hd), Vec3(-hw, -hh, -hd), Vec3(-hw, -hh, hd), Vec3(-hw, hh, hd), 1)
            if (!openEnded) {
                addFace(0f, 1f, 0f, Vec3(-hw, hh, -hd), Vec3(-hw, hh, hd), Vec3(hw, hh, hd), Vec3(hw, hh, -hd), 2)
                addFace(0f, -1f, 0f, Vec3(-hw, -hh, hd), Vec3(-hw, -hh, -hd), Vec3(hw, -hh, -hd), Vec3(hw, -hh, hd), 3)
            }
            addFace(0f, 0f, 1f, Vec3(-hw, hh, hd), Vec3(-hw, -hh, hd), Vec3(hw, -hh, hd), Vec3(hw, hh, hd), 4)
            addFace(0f, 0f, -1f, Vec3(hw, hh, -hd), Vec3(hw, -hh, -hd), Vec3(-hw, -hh, -hd), Vec3(-hw, hh, -hd), 5)

            return GlMesh(
                pos, norm, uvs, idx,
                subRanges = if (perFaceGroups) ranges else listOf(SubMeshRange(0, idx.size, 0))
            )
        }

        fun createCylinder(
            rTop: Float,
            rBot: Float,
            height: Float,
            radialSegs: Int = 16,
            openEnded: Boolean = false,
            thetaStart: Float = 0f,
            thetaLength: Float = PI.toFloat() * 2f
        ): GlMesh {
            val segs = max(3, radialSegs)
            val halfH = height * 0.5f
            val slope = (rBot - rTop) / max(1e-5f, height)
            val posList = ArrayList<Float>()
            val normList = ArrayList<Float>()
            val uvList = ArrayList<Float>()
            val idxList = ArrayList<Short>()

            fun pushVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
                posList.add(x); posList.add(y); posList.add(z)
                normList.add(nx); normList.add(ny); normList.add(nz)
                uvList.add(u); uvList.add(v)
            }

            // Side surface (Three.js angle: x = r*sin(t), z = r*cos(t))
            val sideStart = 0
            for (yRow in 0..1) {
                val v = yRow.toFloat()
                val y = halfH - yRow * height
                val r = rTop + (rBot - rTop) * yRow
                for (ix in 0..segs) {
                    val u = ix.toFloat() / segs
                    val theta = thetaStart + u * thetaLength
                    val s = sin(theta)
                    val c = cos(theta)
                    val len = sqrt(s * s + slope * slope + c * c).coerceAtLeast(1e-5f)
                    pushVert(r * s, y, r * c, s / len, slope / len, c / len, u, v)
                }
            }
            val rowLen = segs + 1
            for (ix in 0 until segs) {
                val a = sideStart + ix
                val b = sideStart + rowLen + ix
                val c = sideStart + rowLen + ix + 1
                val d = sideStart + ix + 1
                idxList.add(a.toShort()); idxList.add(b.toShort()); idxList.add(d.toShort())
                idxList.add(b.toShort()); idxList.add(c.toShort()); idxList.add(d.toShort())
            }

            if (!openEnded) {
                if (rTop > 1e-5f) {
                    val centerIdx = posList.size / 3
                    pushVert(0f, halfH, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
                    for (ix in 0..segs) {
                        val theta = thetaStart + (ix.toFloat() / segs) * thetaLength
                        val s = sin(theta); val c = cos(theta)
                        pushVert(rTop * s, halfH, rTop * c, 0f, 1f, 0f, s * 0.5f + 0.5f, c * 0.5f + 0.5f)
                    }
                    for (ix in 0 until segs) {
                        idxList.add(centerIdx.toShort())
                        idxList.add((centerIdx + 1 + ix).toShort())
                        idxList.add((centerIdx + 2 + ix).toShort())
                    }
                }
                if (rBot > 1e-5f) {
                    val centerIdx = posList.size / 3
                    pushVert(0f, -halfH, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
                    for (ix in 0..segs) {
                        val theta = thetaStart + (ix.toFloat() / segs) * thetaLength
                        val s = sin(theta); val c = cos(theta)
                        pushVert(rBot * s, -halfH, rBot * c, 0f, -1f, 0f, s * 0.5f + 0.5f, c * 0.5f + 0.5f)
                    }
                    for (ix in 0 until segs) {
                        idxList.add(centerIdx.toShort())
                        idxList.add((centerIdx + 2 + ix).toShort())
                        idxList.add((centerIdx + 1 + ix).toShort())
                    }
                }
            }

            return GlMesh(posList.toFloatArray(), normList.toFloatArray(), uvList.toFloatArray(), idxList.toShortArray())
        }

        fun createCone(r: Float, h: Float, segs: Int = 12): GlMesh = createCylinder(0f, r, h, segs)

        fun createSphere(radius: Float, widthSegs: Int = 18, heightSegs: Int = 14): GlMesh {
            val ws = max(6, widthSegs); val hs = max(4, heightSegs)
            val cols = ws + 1; val rows = hs + 1
            val pos = FloatArray(cols * rows * 3)
            val norm = FloatArray(cols * rows * 3)
            val uvs = FloatArray(cols * rows * 2)
            val idx = ArrayList<Short>()
            var vi = 0
            for (iy in 0..hs) {
                val v = iy.toFloat() / hs
                val phi = v * PI.toFloat()
                val sinP = sin(phi); val cosP = cos(phi)
                for (ix in 0..ws) {
                    val u = ix.toFloat() / ws
                    val theta = u * PI.toFloat() * 2f
                    val nx = -cos(theta) * sinP
                    val ny = cosP
                    val nz = sin(theta) * sinP
                    pos[vi * 3] = radius * nx; pos[vi * 3 + 1] = radius * ny; pos[vi * 3 + 2] = radius * nz
                    norm[vi * 3] = nx; norm[vi * 3 + 1] = ny; norm[vi * 3 + 2] = nz
                    uvs[vi * 2] = u; uvs[vi * 2 + 1] = v
                    vi++
                }
            }
            for (iy in 0 until hs) {
                for (ix in 0 until ws) {
                    val a = iy * cols + ix
                    val b = (iy + 1) * cols + ix
                    val c = (iy + 1) * cols + (ix + 1)
                    val d = iy * cols + (ix + 1)
                    if (iy > 0) {
                        idx.add(a.toShort()); idx.add(b.toShort()); idx.add(d.toShort())
                    }
                    if (iy < hs - 1) {
                        idx.add(b.toShort()); idx.add(c.toShort()); idx.add(d.toShort())
                    }
                }
            }
            return GlMesh(pos, norm, uvs, idx.toShortArray())
        }

        fun createCircle(radius: Float, segs: Int = 24): GlMesh {
            val n = max(3, segs)
            val pos = FloatArray((n + 2) * 3)
            val norm = FloatArray((n + 2) * 3)
            val uvs = FloatArray((n + 2) * 2)
            val idx = ShortArray(n * 3)
            norm[2] = 1f; uvs[0] = 0.5f; uvs[1] = 0.5f
            for (i in 0..n) {
                val vi = i + 1
                val a = (i.toFloat() / n) * PI.toFloat() * 2f
                val c = cos(a); val s = sin(a)
                pos[vi * 3] = radius * c; pos[vi * 3 + 1] = radius * s
                norm[vi * 3 + 2] = 1f
                uvs[vi * 2] = c * 0.5f + 0.5f; uvs[vi * 2 + 1] = -s * 0.5f + 0.5f
                if (i < n) {
                    idx[i * 3] = 0
                    idx[i * 3 + 1] = (i + 1).toShort()
                    idx[i * 3 + 2] = (i + 2).toShort()
                }
            }
            return GlMesh(pos, norm, uvs, idx)
        }

        fun createRing(innerR: Float, outerR: Float, segs: Int = 24): GlMesh {
            val n = max(3, segs)
            val vertCount = (n + 1) * 2
            val pos = FloatArray(vertCount * 3)
            val norm = FloatArray(vertCount * 3)
            val uvs = FloatArray(vertCount * 2)
            val idx = ShortArray(n * 6)
            for (i in 0..n) {
                val a = (i.toFloat() / n) * PI.toFloat() * 2f
                val c = cos(a); val s = sin(a)
                val v0 = i * 2
                val v1 = v0 + 1
                pos[v0 * 3] = innerR * c; pos[v0 * 3 + 1] = innerR * s
                pos[v1 * 3] = outerR * c; pos[v1 * 3 + 1] = outerR * s
                norm[v0 * 3 + 2] = 1f; norm[v1 * 3 + 2] = 1f
                uvs[v0 * 2] = 0f; uvs[v0 * 2 + 1] = i.toFloat() / n
                uvs[v1 * 2] = 1f; uvs[v1 * 2 + 1] = i.toFloat() / n
                if (i < n) {
                    val b = i * 6
                    idx[b] = v0.toShort(); idx[b + 1] = v1.toShort(); idx[b + 2] = (v0 + 2).toShort()
                    idx[b + 3] = v1.toShort(); idx[b + 4] = (v1 + 2).toShort(); idx[b + 5] = (v0 + 2).toShort()
                }
            }
            return GlMesh(pos, norm, uvs, idx)
        }

        fun createTorus(
            radius: Float,
            tube: Float,
            radialSegs: Int = 10,
            tubularSegs: Int = 24,
            arc: Float = PI.toFloat() * 2f
        ): GlMesh {
            val rs = max(3, radialSegs); val ts = max(3, tubularSegs)
            val cols = ts + 1; val rows = rs + 1
            val pos = FloatArray(cols * rows * 3)
            val norm = FloatArray(cols * rows * 3)
            val uvs = FloatArray(cols * rows * 2)
            val idx = ShortArray(rs * ts * 6)
            var vi = 0
            for (j in 0..rs) {
                val v = (j.toFloat() / rs) * PI.toFloat() * 2f
                val cv = cos(v); val sv = sin(v)
                for (i in 0..ts) {
                    val u = (i.toFloat() / ts) * arc
                    val cu = cos(u); val su = sin(u)
                    val px = (radius + tube * cv) * cu
                    val py = (radius + tube * cv) * su
                    val pz = tube * sv
                    val cx = radius * cu; val cy = radius * su
                    val nx = px - cx; val ny = py - cy; val nz = pz
                    val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    pos[vi * 3] = px; pos[vi * 3 + 1] = py; pos[vi * 3 + 2] = pz
                    norm[vi * 3] = nx / len; norm[vi * 3 + 1] = ny / len; norm[vi * 3 + 2] = nz / len
                    uvs[vi * 2] = i.toFloat() / ts; uvs[vi * 2 + 1] = j.toFloat() / rs
                    vi++
                }
            }
            var ii = 0
            for (j in 0 until rs) {
                for (i in 0 until ts) {
                    val a = j * cols + i
                    val b = (j + 1) * cols + i
                    val c = (j + 1) * cols + i + 1
                    val d = j * cols + i + 1
                    idx[ii++] = a.toShort(); idx[ii++] = d.toShort(); idx[ii++] = b.toShort()
                    idx[ii++] = d.toShort(); idx[ii++] = c.toShort(); idx[ii++] = b.toShort()
                }
            }
            return GlMesh(pos, norm, uvs, idx)
        }

        fun createLathe(points: List<Vec2>, segs: Int = 36): GlMesh {
            val s = max(6, segs)
            val cols = s + 1
            val rows = points.size
            val pos = FloatArray(cols * rows * 3)
            val norm = FloatArray(cols * rows * 3)
            val uvs = FloatArray(cols * rows * 2)
            val idx = ShortArray(s * (rows - 1) * 6)

            val segNorms = Array(rows) { j ->
                val p0 = points[max(0, j - 1)]
                val p1 = points[min(rows - 1, j + 1)]
                val dx = p1.x - p0.x; val dy = p1.y - p0.y
                val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-5f)
                Vec2(dy / len, -dx / len)
            }
            var vi = 0
            for (j in 0 until rows) {
                val r = points[j].x; val y = points[j].y
                val sn = segNorms[j]
                for (i in 0..s) {
                    val u = i.toFloat() / s
                    val phi = u * PI.toFloat() * 2f
                    val sp = sin(phi); val cp = cos(phi)
                    pos[vi * 3] = r * sp; pos[vi * 3 + 1] = y; pos[vi * 3 + 2] = r * cp
                    norm[vi * 3] = sn.x * sp; norm[vi * 3 + 1] = sn.y; norm[vi * 3 + 2] = sn.x * cp
                    uvs[vi * 2] = u; uvs[vi * 2 + 1] = j.toFloat() / max(1, rows - 1)
                    vi++
                }
            }
            var ii = 0
            for (j in 0 until rows - 1) {
                for (i in 0 until s) {
                    val a = j * cols + i
                    val b = (j + 1) * cols + i
                    val c = (j + 1) * cols + i + 1
                    val d = j * cols + i + 1
                    idx[ii++] = a.toShort(); idx[ii++] = d.toShort(); idx[ii++] = b.toShort()
                    idx[ii++] = d.toShort(); idx[ii++] = c.toShort(); idx[ii++] = b.toShort()
                }
            }
            return GlMesh(pos, norm, uvs, idx)
        }

        fun createTubeCatmullRom(
            controlPts: List<Vec3>,
            tubularSegs: Int = 36,
            radius: Float = 0.01f,
            radialSegs: Int = 7
        ): GlMesh {
            val sampled = sampleCatmullRom(controlPts, tubularSegs)
            val rows = sampled.size
            val rs = max(4, radialSegs)
            val cols = rs + 1
            val pos = FloatArray(rows * cols * 3)
            val norm = FloatArray(rows * cols * 3)
            val uvs = FloatArray(rows * cols * 2)
            val idx = ShortArray((rows - 1) * rs * 6)

            var prevNormal = Vec3(0f, 1f, 0f)
            var vi = 0
            for (i in 0 until rows) {
                val p = sampled[i]
                val tang = when {
                    i == 0 -> (sampled[1] - p).normalized()
                    i == rows - 1 -> (p - sampled[i - 1]).normalized()
                    else -> (sampled[i + 1] - sampled[i - 1]).normalized()
                }
                var n = prevNormal - tang * prevNormal.dot(tang)
                if (n.length() < 1e-4f) {
                    val ref = if (kotlin.math.abs(tang.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
                    n = tang.cross(ref).normalized()
                } else {
                    n = n.normalized()
                }
                prevNormal = n
                val b = tang.cross(n).normalized()

                for (j in 0..rs) {
                    val th = (j.toFloat() / rs) * PI.toFloat() * 2f
                    val radial = n * cos(th) + b * sin(th)
                    val vp = p + radial * radius
                    pos[vi * 3] = vp.x; pos[vi * 3 + 1] = vp.y; pos[vi * 3 + 2] = vp.z
                    norm[vi * 3] = radial.x; norm[vi * 3 + 1] = radial.y; norm[vi * 3 + 2] = radial.z
                    uvs[vi * 2] = i.toFloat() / max(1, rows - 1); uvs[vi * 2 + 1] = j.toFloat() / rs
                    vi++
                }
            }
            var ii = 0
            for (i in 0 until rows - 1) {
                for (j in 0 until rs) {
                    val a = i * cols + j
                    val b = (i + 1) * cols + j
                    val c = (i + 1) * cols + j + 1
                    val d = i * cols + j + 1
                    idx[ii++] = a.toShort(); idx[ii++] = d.toShort(); idx[ii++] = b.toShort()
                    idx[ii++] = d.toShort(); idx[ii++] = c.toShort(); idx[ii++] = b.toShort()
                }
            }
            return GlMesh(pos, norm, uvs, idx)
        }

        private fun sampleCatmullRom(pts: List<Vec3>, segs: Int): List<Vec3> {
            if (pts.size < 2) return pts
            val padded = ArrayList<Vec3>(pts.size + 2)
            padded.add(pts.first() * 2f - pts[1])
            padded.addAll(pts)
            padded.add(pts.last() * 2f - pts[pts.size - 2])
            val spans = pts.size - 1
            return List(segs + 1) { step ->
                val u = (step.toFloat() / segs) * spans
                val seg = u.toInt().coerceIn(0, spans - 1)
                val t = u - seg
                val p0 = padded[seg]; val p1 = padded[seg + 1]; val p2 = padded[seg + 2]; val p3 = padded[seg + 3]
                val t2 = t * t; val t3 = t2 * t
                Vec3(
                    0.5f * ((2f * p1.x) + (-p0.x + p2.x) * t + (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 + (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3),
                    0.5f * ((2f * p1.y) + (-p0.y + p2.y) * t + (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 + (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3),
                    0.5f * ((2f * p1.z) + (-p0.z + p2.z) * t + (2f * p0.z - 5f * p1.z + 4f * p2.z - p3.z) * t2 + (-p0.z + 3f * p1.z - 3f * p2.z + p3.z) * t3)
                )
            }
        }

        fun createCoilSpring(
            length: Float,
            coils: Int,
            coilR: Float,
            wireR: Float,
            radialSegs: Int = 6
        ): GlMesh {
            val bodyLen = length * 0.78f
            val steps = coils * 6
            val pts = ArrayList<Vec3>(steps + 5)
            pts.add(Vec3(0f, -length * 0.5f, 0f))
            pts.add(Vec3(0f, -bodyLen * 0.5f, 0f))
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val ang = t * coils * PI.toFloat() * 2f
                val r = if (i == 0 || i == steps) coilR * 0.35f else coilR
                pts.add(Vec3(cos(ang) * r, (t - 0.5f) * bodyLen, sin(ang) * r))
            }
            pts.add(Vec3(0f, bodyLen * 0.5f, 0f))
            pts.add(Vec3(0f, length * 0.5f, 0f))
            return createTubeCatmullRom(pts, tubularSegs = steps + 12, radius = wireR, radialSegs = radialSegs)
        }

        fun createFlatRibbon(
            controlPts: List<Vec3>,
            width: Float,
            thickness: Float = 0.005f,
            tubularSegs: Int = 24,
            radialSegs: Int = 8
        ): GlMesh {
            val sampled = sampleCatmullRom(controlPts, tubularSegs)
            val rows = sampled.size
            val rs = max(6, radialSegs)
            val cols = rs + 1
            val rx = width * 0.5f
            val ry = thickness * 0.5f
            val pos = FloatArray(rows * cols * 3)
            val norm = FloatArray(rows * cols * 3)
            val uvs = FloatArray(rows * cols * 2)
            val idx = ShortArray((rows - 1) * rs * 6)
            val worldUp = Vec3(0f, 1f, 0f)

            var vi = 0
            for (i in 0 until rows) {
                val p = sampled[i]
                val tang = when {
                    i == 0 -> (sampled[1] - p).normalized()
                    i == rows - 1 -> (p - sampled[i - 1]).normalized()
                    else -> (sampled[i + 1] - sampled[i - 1]).normalized()
                }
                var side = worldUp.cross(tang)
                side = if (side.length() < 1e-4f) Vec3(1f, 0f, 0f) else side.normalized()
                val up2 = tang.cross(side).normalized()
                for (j in 0..rs) {
                    val th = (j.toFloat() / rs) * PI.toFloat() * 2f
                    val ct = cos(th)
                    val st = sin(th)
                    val vp = p + side * (rx * ct) + up2 * (ry * st)
                    val nRaw = side * (ct / rx.coerceAtLeast(1e-4f)) + up2 * (st / ry.coerceAtLeast(1e-4f))
                    val nUnit = nRaw.normalized()
                    pos[vi * 3] = vp.x; pos[vi * 3 + 1] = vp.y; pos[vi * 3 + 2] = vp.z
                    norm[vi * 3] = nUnit.x; norm[vi * 3 + 1] = nUnit.y; norm[vi * 3 + 2] = nUnit.z
                    uvs[vi * 2] = i.toFloat() / max(1, rows - 1)
                    uvs[vi * 2 + 1] = j.toFloat() / rs
                    vi++
                }
            }
            var ii = 0
            for (i in 0 until rows - 1) {
                for (j in 0 until rs) {
                    val a = i * cols + j
                    val b = (i + 1) * cols + j
                    val c = (i + 1) * cols + j + 1
                    val d = i * cols + j + 1
                    idx[ii++] = a.toShort(); idx[ii++] = d.toShort(); idx[ii++] = b.toShort()
                    idx[ii++] = d.toShort(); idx[ii++] = c.toShort(); idx[ii++] = b.toShort()
                }
            }
            return GlMesh(pos, norm, uvs, idx)
        }

        fun createDodecahedron(radius: Float): GlMesh = createSphere(radius, 5, 4)

        fun bakeTransform(mesh: GlMesh, rotEulerXYZ: Vec3 = Vec3(), translate: Vec3 = Vec3(), scale: Vec3 = Vec3(1f, 1f, 1f)): GlMesh {
            val q = Quat.fromEulerXYZ(rotEulerXYZ.x, rotEulerXYZ.y, rotEulerXYZ.z)
            val m = FloatArray(16)
            Mat4.composeFromQuat(m, translate.x, translate.y, translate.z, q.x, q.y, q.z, q.w, scale.x, scale.y, scale.z)
            val nMat = FloatArray(9)
            Mat4.extractNormalMat3(nMat, m)
            val count = mesh.positions.size / 3
            val pOut = FloatArray(mesh.positions.size)
            val nOut = FloatArray(mesh.normals.size)
            for (i in 0 until count) {
                val p = Mat4.transformPoint(m, Vec3(mesh.positions[i * 3], mesh.positions[i * 3 + 1], mesh.positions[i * 3 + 2]))
                pOut[i * 3] = p.x; pOut[i * 3 + 1] = p.y; pOut[i * 3 + 2] = p.z
                val nx = mesh.normals[i * 3]; val ny = mesh.normals[i * 3 + 1]; val nz = mesh.normals[i * 3 + 2]
                val tnx = nMat[0] * nx + nMat[3] * ny + nMat[6] * nz
                val tny = nMat[1] * nx + nMat[4] * ny + nMat[7] * nz
                val tnz = nMat[2] * nx + nMat[5] * ny + nMat[8] * nz
                val nl = sqrt(tnx * tnx + tny * tny + tnz * tnz).coerceAtLeast(1e-5f)
                nOut[i * 3] = tnx / nl; nOut[i * 3 + 1] = tny / nl; nOut[i * 3 + 2] = tnz / nl
            }
            return GlMesh(pOut, nOut, mesh.uvs.copyOf(), mesh.indices.copyOf(), mesh.subRanges, dynamicPositions = false)
        }
    }
}
