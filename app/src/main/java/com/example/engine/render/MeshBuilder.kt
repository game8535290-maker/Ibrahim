package com.example.engine.render

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GlMesh(
    private val vboId: Int,
    private val vertexCount: Int
) {
    fun draw() {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        val stride = 11 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, stride, 8 * 4)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }

    fun release() {
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
    }
}

class MeshBuilder {
    private val floats = ArrayList<Float>(4096)

    fun addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float
    ) {
        floats.add(x); floats.add(y); floats.add(z)
        floats.add(nx); floats.add(ny); floats.add(nz)
        floats.add(u); floats.add(v)
        floats.add(r); floats.add(g); floats.add(b)
    }

    fun addQuad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float,
        uScale: Float = 1f,
        vScale: Float = 1f
    ) {
        addVertex(x0, y0, z0, nx, ny, nz, 0f, 0f, r, g, b)
        addVertex(x1, y1, z1, nx, ny, nz, uScale, 0f, r, g, b)
        addVertex(x2, y2, z2, nx, ny, nz, uScale, vScale, r, g, b)

        addVertex(x0, y0, z0, nx, ny, nz, 0f, 0f, r, g, b)
        addVertex(x2, y2, z2, nx, ny, nz, uScale, vScale, r, g, b)
        addVertex(x3, y3, z3, nx, ny, nz, 0f, vScale, r, g, b)
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        // Front (+Z)
        addQuad(cx - hx, cy - hy, cz + hz, cx + hx, cy - hy, cz + hz, cx + hx, cy + hy, cz + hz, cx - hx, cy + hy, cz + hz, 0f, 0f, 1f, r, g, b)
        // Back (-Z)
        addQuad(cx + hx, cy - hy, cz - hz, cx - hx, cy - hy, cz - hz, cx - hx, cy + hy, cz - hz, cx + hx, cy + hy, cz - hz, 0f, 0f, -1f, r, g, b)
        // Left (-X)
        addQuad(cx - hx, cy - hy, cz - hz, cx - hx, cy - hy, cz + hz, cx - hx, cy + hy, cz + hz, cx - hx, cy + hy, cz - hz, -1f, 0f, 0f, r, g, b)
        // Right (+X)
        addQuad(cx + hx, cy - hy, cz + hz, cx + hx, cy - hy, cz - hz, cx + hx, cy + hy, cz - hz, cx + hx, cy + hy, cz + hz, 1f, 0f, 0f, r, g, b)
        // Top (+Y)
        addQuad(cx - hx, cy + hy, cz + hz, cx + hx, cy + hy, cz + hz, cx + hx, cy + hy, cz - hz, cx - hx, cy + hy, cz - hz, 0f, 1f, 0f, r, g, b)
        // Bottom (-Y)
        addQuad(cx - hx, cy - hy, cz - hz, cx + hx, cy - hy, cz - hz, cx + hx, cy - hy, cz + hz, cx - hx, cy - hy, cz + hz, 0f, -1f, 0f, r, g, b)
    }

    fun addSlopedBox(
        cx: Float, cy: Float, cz: Float,
        bottomW: Float, topW: Float,
        height: Float,
        bottomLen: Float, topLen: Float,
        zShiftTop: Float,
        r: Float, g: Float, b: Float
    ) {
        val bhw = bottomW * 0.5f
        val thw = topW * 0.5f
        val bhl = bottomLen * 0.5f
        val thl = topLen * 0.5f
        val y0 = cy
        val y1 = cy + height

        // Front (+Z)
        addQuad(cx - bhw, y0, cz + bhl, cx + bhw, y0, cz + bhl, cx + thw, y1, cz + thl + zShiftTop, cx - thw, y1, cz + thl + zShiftTop, 0f, 0.5f, 0.86f, r, g, b)
        // Back (-Z)
        addQuad(cx + bhw, y0, cz - bhl, cx - bhw, y0, cz - bhl, cx - thw, y1, cz - thl + zShiftTop, cx + thw, y1, cz - thl + zShiftTop, 0f, 0.5f, -0.86f, r, g, b)
        // Left (-X)
        addQuad(cx - bhw, y0, cz - bhl, cx - bhw, y0, cz + bhl, cx - thw, y1, cz + thl + zShiftTop, cx - thw, y1, cz - thl + zShiftTop, -0.9f, 0.42f, 0f, r, g, b)
        // Right (+X)
        addQuad(cx + bhw, y0, cz + bhl, cx + bhw, y0, cz - bhl, cx + thw, y1, cz - thl + zShiftTop, cx + thw, y1, cz + thl + zShiftTop, 0.9f, 0.42f, 0f, r, g, b)
        // Roof (+Y)
        addQuad(cx - thw, y1, cz + thl + zShiftTop, cx + thw, y1, cz + thl + zShiftTop, cx + thw, y1, cz - thl + zShiftTop, cx - thw, y1, cz - thl + zShiftTop, 0f, 1f, 0f, r, g, b)
    }

    fun addCylinderX(
        cx: Float, cy: Float, cz: Float,
        radius: Float, width: Float,
        segments: Int,
        r: Float, g: Float, b: Float
    ) {
        val hw = width * 0.5f
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val y0 = cy + cos(a0) * radius
            val z0 = cz + sin(a0) * radius
            val y1 = cy + cos(a1) * radius
            val z1 = cz + sin(a1) * radius
            val ny = cos((a0 + a1) * 0.5f)
            val nz = sin((a0 + a1) * 0.5f)

            addQuad(cx - hw, y0, z0, cx + hw, y0, z0, cx + hw, y1, z1, cx - hw, y1, z1, 0f, ny, nz, r, g, b)

            // End caps
            addVertex(cx + hw, cy, cz, 1f, 0f, 0f, 0.5f, 0.5f, r * 0.92f, g * 0.92f, b * 0.92f)
            addVertex(cx + hw, y1, z1, 1f, 0f, 0f, 1f, 0.5f, r * 0.92f, g * 0.92f, b * 0.92f)
            addVertex(cx + hw, y0, z0, 1f, 0f, 0f, 0f, 0.5f, r * 0.92f, g * 0.92f, b * 0.92f)

            addVertex(cx - hw, cy, cz, -1f, 0f, 0f, 0.5f, 0.5f, r * 0.92f, g * 0.92f, b * 0.92f)
            addVertex(cx - hw, y0, z0, -1f, 0f, 0f, 0f, 0.5f, r * 0.92f, g * 0.92f, b * 0.92f)
            addVertex(cx - hw, y1, z1, -1f, 0f, 0f, 1f, 0.5f, r * 0.92f, g * 0.92f, b * 0.92f)
        }
    }

    fun addCylinderY(
        cx: Float, cy: Float, cz: Float,
        radiusBottom: Float, radiusTop: Float, height: Float,
        segments: Int,
        r: Float, g: Float, b: Float
    ) {
        val y0 = cy
        val y1 = cy + height
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val x0b = cx + cos(a0) * radiusBottom
            val z0b = cz + sin(a0) * radiusBottom
            val x1b = cx + cos(a1) * radiusBottom
            val z1b = cz + sin(a1) * radiusBottom
            val x0t = cx + cos(a0) * radiusTop
            val z0t = cz + sin(a0) * radiusTop
            val x1t = cx + cos(a1) * radiusTop
            val z1t = cz + sin(a1) * radiusTop
            val nx = cos((a0 + a1) * 0.5f)
            val nz = sin((a0 + a1) * 0.5f)
            addQuad(x0b, y0, z0b, x1b, y0, z1b, x1t, y1, z1t, x0t, y1, z0t, nx, 0.15f, nz, r, g, b)
        }
    }

    fun build(): GlMesh {
        val arr = floats.toFloatArray()
        val buf: FloatBuffer = ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(arr)
        buf.position(0)
        val vboIds = IntArray(1)
        GLES30.glGenBuffers(1, vboIds, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, arr.size * 4, buf, GLES30.GL_STATIC_DRAW)
        return GlMesh(vboIds[0], arr.size / 11)
    }
}
