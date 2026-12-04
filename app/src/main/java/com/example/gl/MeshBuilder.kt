package com.example.gl

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float) {
        x = nx
        y = ny
        z = nz
    }
}

class MeshData(vertices: FloatArray) {
    val vertexCount: Int = vertices.size / FLOATS_PER_VERTEX
    val buffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(vertices)
            position(0)
        }

    fun draw(posHandle: Int, normalHandle: Int, colorHandle: Int) {
        buffer.position(0)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, buffer)
        GLES20.glEnableVertexAttribArray(posHandle)

        buffer.position(3)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, buffer)
        GLES20.glEnableVertexAttribArray(normalHandle)

        buffer.position(6)
        GLES20.glVertexAttribPointer(colorHandle, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, buffer)
        GLES20.glEnableVertexAttribArray(colorHandle)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    companion object {
        const val FLOATS_PER_VERTEX = 9 // pos(3), normal(3), color(3)
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

class MeshBuilder {
    private val data = ArrayList<Float>(1024)

    fun addTriangle(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        push(x1, y1, z1, nx, ny, nz, r, g, b)
        push(x2, y2, z2, nx, ny, nz, r, g, b)
        push(x3, y3, z3, nx, ny, nz, r, g, b)
    }

    private fun push(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        data.add(x)
        data.add(y)
        data.add(z)
        data.add(nx)
        data.add(ny)
        data.add(nz)
        data.add(r)
        data.add(g)
        data.add(b)
    }

    fun addBox(
        w: Float, h: Float, d: Float,
        ox: Float = 0f, oy: Float = 0f, oz: Float = 0f,
        colorHex: Int
    ) {
        val r = ((colorHex shr 16) and 0xFF) / 255f
        val g = ((colorHex shr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f

        val hw = w * 0.5f
        val hh = h * 0.5f
        val hd = d * 0.5f

        val x0 = ox - hw
        val x1 = ox + hw
        val y0 = oy - hh
        val y1 = oy + hh
        val z0 = oz - hd
        val z1 = oz + hd

        // Front (+Z)
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r, g, b)
        // Back (-Z)
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, r, g, b)
        // Right (+X)
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, r, g, b)
        // Left (-X)
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, r, g, b)
        // Top (+Y)
        addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, r, g, b)
        // Bottom (-Y)
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, r, g, b)
    }

    private fun addQuad(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        x4: Float, y4: Float, z4: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        addTriangle(x1, y1, z1, x2, y2, z2, x3, y3, z3, nx, ny, nz, r, g, b)
        addTriangle(x1, y1, z1, x3, y3, z3, x4, y4, z4, nx, ny, nz, r, g, b)
    }

    fun addCylinder(
        radiusTop: Float,
        radiusBottom: Float,
        height: Float,
        segments: Int,
        ox: Float = 0f,
        oy: Float = 0f,
        oz: Float = 0f,
        colorHex: Int
    ) {
        val r = ((colorHex shr 16) and 0xFF) / 255f
        val g = ((colorHex shr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f

        val hh = height * 0.5f
        val yTop = oy + hh
        val yBot = oy - hh

        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)

            val bx0 = ox + c0 * radiusBottom
            val bz0 = oz + s0 * radiusBottom
            val bx1 = ox + c1 * radiusBottom
            val bz1 = oz + s1 * radiusBottom

            val tx0 = ox + c0 * radiusTop
            val tz0 = oz + s0 * radiusTop
            val tx1 = ox + c1 * radiusTop
            val tz1 = oz + s1 * radiusTop

            val nx = cos((a0 + a1) * 0.5f)
            val nz = sin((a0 + a1) * 0.5f)
            val ny = (radiusBottom - radiusTop) / height.coerceAtLeast(0.01f)
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)

            // Side quad (CCW outside)
            addTriangle(bx0, yBot, bz0, tx0, yTop, tz0, tx1, yTop, tz1, nx / len, ny / len, nz / len, r, g, b)
            addTriangle(bx0, yBot, bz0, tx1, yTop, tz1, bx1, yBot, bz1, nx / len, ny / len, nz / len, r, g, b)

            // Top cap
            if (radiusTop > 0.001f) {
                addTriangle(ox, yTop, oz, tx1, yTop, tz1, tx0, yTop, tz0, 0f, 1f, 0f, r, g, b)
            }
            // Bottom cap
            if (radiusBottom > 0.001f) {
                addTriangle(ox, yBot, oz, bx0, yBot, bz0, bx1, yBot, bz1, 0f, -1f, 0f, r, g, b)
            }
        }
    }

    fun addCone(
        radius: Float,
        height: Float,
        segments: Int,
        ox: Float = 0f,
        oy: Float = 0f,
        oz: Float = 0f,
        rotY: Float = 0f,
        colorHex: Int
    ) {
        val r = ((colorHex shr 16) and 0xFF) / 255f
        val g = ((colorHex shr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f

        val hh = height * 0.5f
        val yTop = oy + hh
        val yBot = oy - hh

        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * PI.toFloat()) + rotY
            val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat()) + rotY

            val x0 = ox + cos(a0) * radius
            val z0 = oz + sin(a0) * radius
            val x1 = ox + cos(a1) * radius
            val z1 = oz + sin(a1) * radius

            val mid = (a0 + a1) * 0.5f
            val nx = cos(mid)
            val nz = sin(mid)
            val ny = radius / height.coerceAtLeast(0.01f)
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)

            addTriangle(x0, yBot, z0, ox, yTop, oz, x1, yBot, z1, nx / len, ny / len, nz / len, r, g, b)
            addTriangle(ox, yBot, oz, x0, yBot, z0, x1, yBot, z1, 0f, -1f, 0f, r, g, b)
        }
    }

    fun addSphere(
        radius: Float,
        stacks: Int = 8,
        slices: Int = 12,
        ox: Float = 0f,
        oy: Float = 0f,
        oz: Float = 0f,
        colorHex: Int
    ) {
        val r = ((colorHex shr 16) and 0xFF) / 255f
        val g = ((colorHex shr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f

        for (i in 0 until stacks) {
            val phi0 = (i.toFloat() / stacks) * PI.toFloat()
            val phi1 = ((i + 1).toFloat() / stacks) * PI.toFloat()
            for (j in 0 until slices) {
                val theta0 = (j.toFloat() / slices) * 2f * PI.toFloat()
                val theta1 = ((j + 1).toFloat() / slices) * 2f * PI.toFloat()

                val p00 = spherePoint(phi0, theta0)
                val p01 = spherePoint(phi0, theta1)
                val p10 = spherePoint(phi1, theta0)
                val p11 = spherePoint(phi1, theta1)

                val n1 = normAvg(p00, p10, p11)
                addTriangle(
                    ox + p00.x * radius, oy + p00.y * radius, oz + p00.z * radius,
                    ox + p10.x * radius, oy + p10.y * radius, oz + p10.z * radius,
                    ox + p11.x * radius, oy + p11.y * radius, oz + p11.z * radius,
                    n1.x, n1.y, n1.z, r, g, b
                )

                val n2 = normAvg(p00, p11, p01)
                addTriangle(
                    ox + p00.x * radius, oy + p00.y * radius, oz + p00.z * radius,
                    ox + p11.x * radius, oy + p11.y * radius, oz + p11.z * radius,
                    ox + p01.x * radius, oy + p01.y * radius, oz + p01.z * radius,
                    n2.x, n2.y, n2.z, r, g, b
                )
            }
        }
    }

    fun addRing(
        innerRadius: Float,
        outerRadius: Float,
        segments: Int,
        oy: Float = 0f,
        colorHex: Int
    ) {
        val r = ((colorHex shr 16) and 0xFF) / 255f
        val g = ((colorHex shr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f

        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)

            addTriangle(
                c0 * innerRadius, oy, s0 * innerRadius,
                c0 * outerRadius, oy, s0 * outerRadius,
                c1 * outerRadius, oy, s1 * outerRadius,
                0f, 1f, 0f, r, g, b
            )
            addTriangle(
                c0 * innerRadius, oy, s0 * innerRadius,
                c1 * outerRadius, oy, s1 * outerRadius,
                c1 * innerRadius, oy, s1 * innerRadius,
                0f, 1f, 0f, r, g, b
            )
        }
    }

    private fun spherePoint(phi: Float, theta: Float): Vec3 {
        val sinPhi = sin(phi)
        return Vec3(
            sinPhi * cos(theta),
            cos(phi),
            sinPhi * sin(theta)
        )
    }

    private fun normAvg(a: Vec3, b: Vec3, c: Vec3): Vec3 {
        val x = a.x + b.x + c.x
        val y = a.y + b.y + c.y
        val z = a.z + b.z + c.z
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(0.001f)
        return Vec3(x / len, y / len, z / len)
    }

    fun build(): MeshData = MeshData(data.toFloatArray())
}

/**
 * Closed Catmull-Rom spline curve for smooth villager, car, and animal navigation.
 */
class ClosedSplinePath(private val points: List<Vec3>) {
    fun sample(tRaw: Float, out: Vec3) {
        val n = points.size
        val tNorm = ((tRaw % 1f) + 1f) % 1f
        val scaled = tNorm * n
        val seg = scaled.toInt().coerceIn(0, n - 1)
        val u = scaled - seg

        val p0 = points[(seg - 1 + n) % n]
        val p1 = points[seg % n]
        val p2 = points[(seg + 1) % n]
        val p3 = points[(seg + 2) % n]

        val u2 = u * u
        val u3 = u2 * u

        out.x = 0.5f * ((2f * p1.x) + (-p0.x + p2.x) * u + (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * u2 + (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * u3)
        out.y = 0.5f * ((2f * p1.y) + (-p0.y + p2.y) * u + (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * u2 + (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * u3)
        out.z = 0.5f * ((2f * p1.z) + (-p0.z + p2.z) * u + (2f * p0.z - 5f * p1.z + 4f * p2.z - p3.z) * u2 + (-p0.z + 3f * p1.z - 3f * p2.z + p3.z) * u3)
    }
}
