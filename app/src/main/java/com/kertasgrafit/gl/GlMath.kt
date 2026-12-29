package com.kertasgrafit.gl

import com.kertasgrafit.engine.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object Mat4 {
    fun identity(): FloatArray = FloatArray(16).apply {
        this[0] = 1f; this[5] = 1f; this[10] = 1f; this[15] = 1f
    }

    fun setIdentity(m: FloatArray): FloatArray {
        m.fill(0f)
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
        return m
    }

    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) {
        val a00 = a[0]; val a01 = a[4]; val a02 = a[8]; val a03 = a[12]
        val a10 = a[1]; val a11 = a[5]; val a12 = a[9]; val a13 = a[13]
        val a20 = a[2]; val a21 = a[6]; val a22 = a[10]; val a23 = a[14]
        val a30 = a[3]; val a31 = a[7]; val a32 = a[11]; val a33 = a[15]

        for (col in 0 until 4) {
            val c = col * 4
            val b0 = b[c]; val b1 = b[c + 1]; val b2 = b[c + 2]; val b3 = b[c + 3]
            out[c] = a00 * b0 + a01 * b1 + a02 * b2 + a03 * b3
            out[c + 1] = a10 * b0 + a11 * b1 + a12 * b2 + a13 * b3
            out[c + 2] = a20 * b0 + a21 * b1 + a22 * b2 + a23 * b3
            out[c + 3] = a30 * b0 + a31 * b1 + a32 * b2 + a33 * b3
        }
    }

    fun composeFromQuat(
        out: FloatArray,
        px: Float, py: Float, pz: Float,
        qx: Float, qy: Float, qz: Float, qw: Float,
        sx: Float, sy: Float, sz: Float
    ) {
        val x2 = qx + qx; val y2 = qy + qy; val z2 = qz + qz
        val xx = qx * x2; val xy = qx * y2; val xz = qx * z2
        val yy = qy * y2; val yz = qy * z2; val zz = qz * z2
        val wx = qw * x2; val wy = qw * y2; val wz = qw * z2

        out[0] = (1f - (yy + zz)) * sx
        out[1] = (xy + wz) * sx
        out[2] = (xz - wy) * sx
        out[3] = 0f

        out[4] = (xy - wz) * sy
        out[5] = (1f - (xx + zz)) * sy
        out[6] = (yz + wx) * sy
        out[7] = 0f

        out[8] = (xz + wy) * sz
        out[9] = (yz - wx) * sz
        out[10] = (1f - (xx + yy)) * sz
        out[11] = 0f

        out[12] = px
        out[13] = py
        out[14] = pz
        out[15] = 1f
    }

    fun perspective(out: FloatArray, fovDeg: Float, aspect: Float, near: Float, far: Float) {
        val f = 1f / tan((fovDeg * 0.5f * PI.toFloat()) / 180f)
        val nf = 1f / (near - far)
        out.fill(0f)
        out[0] = f / max(0.1f, aspect)
        out[5] = f
        out[10] = (far + near) * nf
        out[11] = -1f
        out[14] = 2f * far * near * nf
    }

    fun ortho(out: FloatArray, left: Float, right: Float, bottom: Float, top: Float, near: Float, far: Float) {
        val lr = 1f / (left - right)
        val bt = 1f / (bottom - top)
        val nf = 1f / (near - far)
        out.fill(0f)
        out[0] = -2f * lr
        out[5] = -2f * bt
        out[10] = 2f * nf
        out[12] = (left + right) * lr
        out[13] = (top + bottom) * bt
        out[14] = (far + near) * nf
        out[15] = 1f
    }

    fun lookAt(out: FloatArray, eye: Vec3, center: Vec3, up: Vec3) {
        var zx = eye.x - center.x
        var zy = eye.y - center.y
        var zz = eye.z - center.z
        var zLen = sqrt(zx * zx + zy * zy + zz * zz)
        if (zLen < 1e-6f) {
            zz = 1f; zLen = 1f
        }
        zx /= zLen; zy /= zLen; zz /= zLen

        var xx = up.y * zz - up.z * zy
        var xy = up.z * zx - up.x * zz
        var xz = up.x * zy - up.y * zx
        var xLen = sqrt(xx * xx + xy * xy + xz * xz)
        if (xLen < 1e-6f) {
            xx = 1f; xy = 0f; xz = 0f
        } else {
            xx /= xLen; xy /= xLen; xz /= xLen
        }

        val yx = zy * xz - zz * xy
        val yy = zz * xx - zx * xz
        val yz = zx * xy - zy * xx

        out[0] = xx; out[4] = xy; out[8] = xz; out[12] = -(xx * eye.x + xy * eye.y + xz * eye.z)
        out[1] = yx; out[5] = yy; out[9] = yz; out[13] = -(yx * eye.x + yy * eye.y + yz * eye.z)
        out[2] = zx; out[6] = zy; out[10] = zz; out[14] = -(zx * eye.x + zy * eye.y + zz * eye.z)
        out[3] = 0f; out[7] = 0f; out[11] = 0f; out[15] = 1f
    }

    fun invert(out: FloatArray, m: FloatArray): Boolean {
        val m00 = m[0]; val m01 = m[1]; val m02 = m[2]; val m03 = m[3]
        val m10 = m[4]; val m11 = m[5]; val m12 = m[6]; val m13 = m[7]
        val m20 = m[8]; val m21 = m[9]; val m22 = m[10]; val m23 = m[11]
        val m30 = m[12]; val m31 = m[13]; val m32 = m[14]; val m33 = m[15]

        val b00 = m00 * m11 - m01 * m10
        val b01 = m00 * m12 - m02 * m10
        val b02 = m00 * m13 - m03 * m10
        val b03 = m01 * m12 - m02 * m11
        val b04 = m01 * m13 - m03 * m11
        val b05 = m02 * m13 - m03 * m12
        val b06 = m20 * m31 - m21 * m30
        val b07 = m20 * m32 - m22 * m30
        val b08 = m20 * m33 - m23 * m30
        val b09 = m21 * m32 - m22 * m31
        val b10 = m21 * m33 - m23 * m31
        val b11 = m22 * m33 - m23 * m32

        val det = b00 * b11 - b01 * b10 + b02 * b09 + b03 * b08 - b04 * b07 + b05 * b06
        if (abs(det) < 1e-12f) return false
        val invDet = 1f / det

        out[0] = (m11 * b11 - m12 * b10 + m13 * b09) * invDet
        out[1] = (m02 * b10 - m01 * b11 - m03 * b09) * invDet
        out[2] = (m31 * b05 - m32 * b04 + m33 * b03) * invDet
        out[3] = (m22 * b04 - m21 * b05 - m23 * b03) * invDet
        out[4] = (m12 * b08 - m10 * b11 - m13 * b07) * invDet
        out[5] = (m00 * b11 - m02 * b08 + m03 * b07) * invDet
        out[6] = (m32 * b02 - m30 * b05 - m33 * b01) * invDet
        out[7] = (m20 * b05 - m22 * b02 + m23 * b01) * invDet
        out[8] = (m10 * b10 - m11 * b08 + m13 * b06) * invDet
        out[9] = (m01 * b08 - m00 * b10 - m03 * b06) * invDet
        out[10] = (m30 * b04 - m31 * b02 + m33 * b00) * invDet
        out[11] = (m21 * b02 - m20 * b04 - m23 * b00) * invDet
        out[12] = (m11 * b07 - m10 * b09 - m12 * b06) * invDet
        out[13] = (m00 * b09 - m01 * b07 + m02 * b06) * invDet
        out[14] = (m31 * b01 - m30 * b03 - m32 * b00) * invDet
        out[15] = (m20 * b03 - m21 * b01 + m22 * b00) * invDet
        return true
    }

    fun extractNormalMat3(out9: FloatArray, m: FloatArray) {
        val c0x = m[0]; val c0y = m[1]; val c0z = m[2]
        val c1x = m[4]; val c1y = m[5]; val c1z = m[6]
        val c2x = m[8]; val c2y = m[9]; val c2z = m[10]

        val ic0x = c1y * c2z - c1z * c2y
        val ic0y = c1z * c2x - c1x * c2z
        val ic0z = c1x * c2y - c1y * c2x

        val det = c0x * ic0x + c0y * ic0y + c0z * ic0z
        if (abs(det) < 1e-10f) {
            out9.fill(0f); out9[0] = 1f; out9[4] = 1f; out9[8] = 1f
            return
        }
        val invDet = 1f / det

        out9[0] = ic0x * invDet
        out9[1] = ic0y * invDet
        out9[2] = ic0z * invDet

        out9[3] = (c2y * c0z - c2z * c0y) * invDet
        out9[4] = (c2z * c0x - c2x * c0z) * invDet
        out9[5] = (c2x * c0y - c2y * c0x) * invDet

        out9[6] = (c0y * c1z - c0z * c1y) * invDet
        out9[7] = (c0z * c1x - c0x * c1z) * invDet
        out9[8] = (c0x * c1y - c0y * c1x) * invDet
    }

    fun transformPoint(m: FloatArray, v: Vec3): Vec3 {
        val x = v.x; val y = v.y; val z = v.z
        val w = m[3] * x + m[7] * y + m[11] * z + m[15]
        val invW = if (abs(w) > 1e-7f) 1f / w else 1f
        return Vec3(
            (m[0] * x + m[4] * y + m[8] * z + m[12]) * invW,
            (m[1] * x + m[5] * y + m[9] * z + m[13]) * invW,
            (m[2] * x + m[6] * y + m[10] * z + m[14]) * invW
        )
    }

    fun transformDir(m: FloatArray, v: Vec3): Vec3 {
        return Vec3(
            m[0] * v.x + m[4] * v.y + m[8] * v.z,
            m[1] * v.x + m[5] * v.y + m[9] * v.z,
            m[2] * v.x + m[6] * v.y + m[10] * v.z
        ).normalized()
    }
}

data class Quat(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val w: Float = 1f) {
    operator fun times(q: Quat): Quat = Quat(
        w * q.x + x * q.w + y * q.z - z * q.y,
        w * q.y - x * q.z + y * q.w + z * q.x,
        w * q.z + x * q.y - y * q.x + z * q.w,
        w * q.w - x * q.x - y * q.y - z * q.z
    )

    fun rotateVec3(v: Vec3): Vec3 {
        val ux = x; val uy = y; val uz = z
        val s = w
        val uvx = uy * v.z - uz * v.y
        val uvy = uz * v.x - ux * v.z
        val uvz = ux * v.y - uy * v.x
        val uuvx = uy * uvz - uz * uvy
        val uuvy = uz * uvx - ux * uvz
        val uuvz = ux * uvy - uy * uvx
        return Vec3(
            v.x + (uvx * s + uuvx) * 2f,
            v.y + (uvy * s + uuvy) * 2f,
            v.z + (uvz * s + uuvz) * 2f
        )
    }

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)

        fun fromEulerXYZ(rx: Float, ry: Float, rz: Float): Quat {
            val c1 = cos(rx * 0.5f); val s1 = sin(rx * 0.5f)
            val c2 = cos(ry * 0.5f); val s2 = sin(ry * 0.5f)
            val c3 = cos(rz * 0.5f); val s3 = sin(rz * 0.5f)
            return Quat(
                s1 * c2 * c3 + c1 * s2 * s3,
                c1 * s2 * c3 - s1 * c2 * s3,
                c1 * c2 * s3 + s1 * s2 * c3,
                c1 * c2 * c3 - s1 * s2 * s3
            )
        }

        fun fromEulerYXZ(rx: Float, ry: Float, rz: Float): Quat {
            val c1 = cos(rx * 0.5f); val s1 = sin(rx * 0.5f)
            val c2 = cos(ry * 0.5f); val s2 = sin(ry * 0.5f)
            val c3 = cos(rz * 0.5f); val s3 = sin(rz * 0.5f)
            return Quat(
                s1 * c2 * c3 + c1 * s2 * s3,
                c1 * s2 * c3 - s1 * c2 * s3,
                c1 * c2 * s3 - s1 * s2 * c3,
                c1 * c2 * c3 + s1 * s2 * s3
            )
        }

        fun fromUnitVectors(from: Vec3, to: Vec3): Quat {
            val a = from.normalized()
            val b = to.normalized()
            val r = a.dot(b) + 1f
            if (r < 1e-6f) {
                val ortho = if (abs(a.x) > 0.1f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
                val axis = a.cross(ortho).normalized()
                return Quat(axis.x, axis.y, axis.z, 0f)
            }
            val cx = a.y * b.z - a.z * b.y
            val cy = a.z * b.x - a.x * b.z
            val cz = a.x * b.y - a.y * b.x
            val len = sqrt(cx * cx + cy * cy + cz * cz + r * r)
            return Quat(cx / len, cy / len, cz / len, r / len)
        }

        fun fromBasis(right: Vec3, up: Vec3, forward: Vec3): Quat {
            val m00 = right.x; val m01 = up.x; val m02 = forward.x
            val m10 = right.y; val m11 = up.y; val m12 = forward.y
            val m20 = right.z; val m21 = up.z; val m22 = forward.z
            val trace = m00 + m11 + m22
            return if (trace > 0f) {
                val s = 0.5f / sqrt(trace + 1f)
                Quat((m21 - m12) * s, (m02 - m20) * s, (m10 - m01) * s, 0.25f / s)
            } else if (m00 > m11 && m00 > m22) {
                val s = 2f * sqrt(1f + m00 - m11 - m22)
                Quat(0.25f * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s)
            } else if (m11 > m22) {
                val s = 2f * sqrt(1f + m11 - m00 - m22)
                Quat((m01 + m10) / s, 0.25f * s, (m12 + m21) / s, (m02 - m20) / s)
            } else {
                val s = 2f * sqrt(1f + m22 - m00 - m11)
                Quat((m02 + m20) / s, (m12 + m21) / s, 0.25f * s, (m10 - m01) / s)
            }
        }
    }
}

data class Ray(val origin: Vec3, val dir: Vec3) {
    fun intersectHorizontalPlane(planeY: Float, maxDist: Float = 80f): Vec3? {
        if (abs(dir.y) < 1e-4f) return null
        val t = (planeY - origin.y) / dir.y
        if (t <= 0f || t > maxDist) return null
        return origin + dir * t
    }

    fun intersectLocalBox(invWorldMat: FloatArray, halfW: Float, halfH: Float, halfD: Float): Float? {
        val lo = Mat4.transformPoint(invWorldMat, origin)
        val ld = Mat4.transformDir(invWorldMat, dir)
        var tMin = -Float.MAX_VALUE
        var tMax = Float.MAX_VALUE
        val axes = arrayOf(
            Triple(lo.x, ld.x, halfW),
            Triple(lo.y, ld.y, halfH),
            Triple(lo.z, ld.z, halfD)
        )
        for ((o, d, h) in axes) {
            if (abs(d) < 1e-6f) {
                if (o < -h || o > h) return null
            } else {
                var t1 = (-h - o) / d
                var t2 = (h - o) / d
                if (t1 > t2) {
                    val tmp = t1; t1 = t2; t2 = tmp
                }
                tMin = max(tMin, t1)
                tMax = min(tMax, t2)
                if (tMin > tMax) return null
            }
        }
        return if (tMax >= 0f) max(0f, tMin) else null
    }

    companion object {
        fun fromScreen(
            screenX: Float,
            screenY: Float,
            viewW: Float,
            viewH: Float,
            invViewProj: FloatArray
        ): Ray {
            val ndcX = (screenX / max(1f, viewW)) * 2f - 1f
            val ndcY = -(screenY / max(1f, viewH)) * 2f + 1f
            val nearPt = Mat4.transformPoint(invViewProj, Vec3(ndcX, ndcY, -1f))
            val farPt = Mat4.transformPoint(invViewProj, Vec3(ndcX, ndcY, 1f))
            return Ray(nearPt, (farPt - nearPt).normalized())
        }
    }
}

fun damp(current: Float, target: Float, lambda: Float, dt: Float): Float {
    val alpha = 1f - kotlin.math.exp(-lambda * dt)
    return current + (target - current) * alpha
}

fun writeHexToLinearRgb(hex: Int, out: FloatArray) {
    val r = ((hex shr 16) and 0xFF) / 255f
    val g = ((hex shr 8) and 0xFF) / 255f
    val b = (hex and 0xFF) / 255f
    out[0] = Math.pow(r.toDouble(), 2.2).toFloat()
    out[1] = Math.pow(g.toDouble(), 2.2).toFloat()
    out[2] = Math.pow(b.toDouble(), 2.2).toFloat()
}

fun writeHexToSrgb(hex: Int, out: FloatArray) {
    out[0] = ((hex shr 16) and 0xFF) / 255f
    out[1] = ((hex shr 8) and 0xFF) / 255f
    out[2] = (hex and 0xFF) / 255f
}

fun hexToLinearRgb(hex: Int): FloatArray = FloatArray(3).also { writeHexToLinearRgb(hex, it) }

fun hexToSrgb(hex: Int): FloatArray = FloatArray(3).also { writeHexToSrgb(hex, it) }

fun computePolarAngle(pos: Vec3, target: Vec3): Float {
    val d = pos - target
    val len = d.length()
    return if (len > 1e-5f) acos((d.y / len).coerceIn(-1f, 1f)) else 0.5f
}
