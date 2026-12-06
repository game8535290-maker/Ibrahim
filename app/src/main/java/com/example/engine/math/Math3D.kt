package com.example.engine.math

import android.opengl.Matrix
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthSq(): Float = x * x + y * y + z * z
    fun xzDistTo(o: Vec3): Float {
        val dx = x - o.x
        val dz = z - o.z
        return sqrt(dx * dx + dz * dz)
    }

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-5f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 1f)
    }

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.z * 0f + (y * o.z - z * o.y),
        z * o.x - x * o.z,
        x * o.y - y * o.x
    ).let {
        Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    }
}

class Mat4Buffer {
    val data = FloatArray(16)

    fun setIdentity(): Mat4Buffer {
        Matrix.setIdentityM(data, 0)
        return this
    }

    fun translate(x: Float, y: Float, z: Float): Mat4Buffer {
        Matrix.translateM(data, 0, x, y, z)
        return this
    }

    fun rotateYDeg(deg: Float): Mat4Buffer {
        Matrix.rotateM(data, 0, deg, 0f, 1f, 0f)
        return this
    }

    fun rotateXDeg(deg: Float): Mat4Buffer {
        Matrix.rotateM(data, 0, deg, 1f, 0f, 0f)
        return this
    }

    fun rotateZDeg(deg: Float): Mat4Buffer {
        Matrix.rotateM(data, 0, deg, 0f, 0f, 1f)
        return this
    }

    fun scale(sx: Float, sy: Float, sz: Float): Mat4Buffer {
        Matrix.scaleM(data, 0, sx, sy, sz)
        return this
    }

    fun multiplyFrom(a: FloatArray, b: FloatArray): Mat4Buffer {
        Matrix.multiplyMM(data, 0, a, 0, b, 0)
        return this
    }
}

fun parseHexColor(hex: String): FloatArray {
    val clean = hex.removePrefix("#")
    if (clean.length != 6) return floatArrayOf(0.88f, 0.11f, 0.28f)
    return try {
        val r = clean.substring(0, 2).toInt(16) / 255f
        val g = clean.substring(2, 4).toInt(16) / 255f
        val b = clean.substring(4, 6).toInt(16) / 255f
        floatArrayOf(r, g, b)
    } catch (_: Exception) {
        floatArrayOf(0.88f, 0.11f, 0.28f)
    }
}

fun forwardVecFromYaw(yawRad: Float): Vec3 = Vec3(sin(yawRad), 0f, cos(yawRad))
fun rightVecFromYaw(yawRad: Float): Vec3 = Vec3(cos(yawRad), 0f, -sin(yawRad))
fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)
fun clamp(v: Float, minV: Float, maxV: Float): Float = v.coerceIn(minV, maxV)
