package com.example.gl

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class VillageHouse(
    val x: Float,
    val z: Float,
    val rotYDeg: Float,
    val scale: Float,
    wallColor: Int,
    roofColor: Int,
    hasChimney: Boolean
) {
    val wallAndRoofMesh: MeshData
    val windowsMesh: MeshData
    val smokeOrigin: Vec3? = if (hasChimney) {
        val rad = Math.toRadians(rotYDeg.toDouble())
        val cx = 0.45 * scale
        val cz = -0.35 * scale
        val wx = (cx * cos(rad) + cz * sin(rad)).toFloat()
        val wz = (-cx * sin(rad) + cz * cos(rad)).toFloat()
        Vec3(x + wx, 0.15f + 2.3f * scale, z + wz)
    } else null

    var bounce: Float = 0f
    val hitRadius: Float = 1.25f * scale

    init {
        wallAndRoofMesh = MeshBuilder().apply {
            addBox(1.7f, 1.35f, 1.5f, 0f, 0.68f, 0f, wallColor)
            addCone(1.42f, 1.05f, 4, 0f, 1.85f, 0f, (PI / 4.0).toFloat(), roofColor)
            addBox(0.38f, 0.62f, 0.08f, 0f, 0.31f, 0.76f, 0x6F4518)
            if (hasChimney) {
                addBox(0.28f, 0.65f, 0.28f, 0.45f, 1.9f, -0.35f, 0x994A3B)
            }
        }.build()

        windowsMesh = MeshBuilder().apply {
            addBox(0.32f, 0.32f, 0.06f, -0.48f, 0.78f, 0.76f, 0xFEF08A)
            addBox(0.32f, 0.32f, 0.06f, 0.48f, 0.78f, 0.76f, 0xFEF08A)
            addBox(0.06f, 0.32f, 0.32f, 0.86f, 0.78f, 0f, 0xFEF08A)
            addBox(0.06f, 0.32f, 0.32f, -0.86f, 0.78f, 0f, 0xFEF08A)
        }.build()
    }

    fun update(dt: Float) {
        if (bounce > 0f) {
            bounce = (bounce - dt * 3.0f).coerceAtLeast(0f)
        }
    }

    fun draw(windowEmissive: Float, drawMesh: (MeshData, FloatArray, Float) -> Unit) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, 0.15f, z)
        Matrix.rotateM(model, 0, rotYDeg, 0f, 1f, 0f)
        val sy = scale * (1f + sin(bounce * PI.toFloat()) * 0.16f)
        Matrix.scaleM(model, 0, scale, sy, scale)

        drawMesh(wallAndRoofMesh, model, 0f)
        drawMesh(windowsMesh, model, windowEmissive)
    }
}

class SmokePuff(val origin: Vec3, var phase: Float)

class VillageTree(val x: Float, val z: Float, val scale: Float, val phase: Float, rounded: Boolean) {
    val mesh: MeshData = MeshBuilder().apply {
        addCylinder(0.11f, 0.16f, 0.75f, 7, 0f, 0.37f, 0f, 0x9C6644)
        if (rounded) {
            addSphere(0.62f, 5, 7, 0f, 1.08f, 0f, 0x34A853)
        } else {
            addCone(0.62f, 1.0f, 7, 0f, 1.05f, 0f, 0f, 0x2E8B57)
            addCone(0.45f, 0.8f, 7, 0f, 1.55f, 0f, 0.3f, 0x34A853)
        }
    }.build()
}

class VillageVillager(
    private val path: ClosedSplinePath,
    private val speed: Float,
    startOffset: Float,
    shirtColor: Int,
    skinColor: Int,
    hatColor: Int,
    private var stridePhase: Float
) {
    private var t = startOffset
    val position = Vec3()
    private val nextPos = Vec3()
    private var yawDeg = 0f
    var bounce: Float = 0f
    val hitRadius: Float = 0.65f

    private val torsoAndHeadMesh = MeshBuilder().apply {
        addBox(0.30f, 0.34f, 0.18f, 0f, 0.45f, 0f, shirtColor)
        addBox(0.24f, 0.24f, 0.24f, 0f, 0.76f, 0f, skinColor)
        addBox(0.26f, 0.09f, 0.26f, 0f, 0.90f, 0f, hatColor)
    }.build()

    private val legMesh = MeshBuilder().apply {
        addBox(0.11f, 0.28f, 0.11f, 0f, -0.14f, 0f, 0x334155)
    }.build()

    private val armMesh = MeshBuilder().apply {
        addBox(0.09f, 0.28f, 0.09f, 0f, -0.11f, 0f, shirtColor)
    }.build()

    fun update(dt: Float, elapsed: Float) {
        t = (t + dt * speed) % 1f
        path.sample(t, position)
        path.sample((t + 0.01f) % 1f, nextPos)

        val bridgeBoost = (1f - abs(position.x - 4.5f) / 1.4f).coerceAtLeast(0f) * 0.22f
        if (bounce > 0f) bounce = (bounce - dt * 2.8f).coerceAtLeast(0f)
        val tapJump = sin(bounce * PI.toFloat()) * 0.62f

        val stride = elapsed * 9f + stridePhase
        val walkBob = abs(sin(stride)) * 0.04f

        position.y += bridgeBoost + walkBob + tapJump
        yawDeg = Math.toDegrees(atan2((nextPos.x - position.x).toDouble(), (nextPos.z - position.z).toDouble())).toFloat()
    }

    fun draw(elapsed: Float, drawMesh: (MeshData, FloatArray, Float) -> Unit) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, position.x, position.y, position.z)
        Matrix.rotateM(model, 0, yawDeg, 0f, 1f, 0f)
        drawMesh(torsoAndHeadMesh, model, 0f)

        val stride = elapsed * 9f + stridePhase
        val swing = sin(stride) * 38f

        val part = FloatArray(16)
        // Left & Right Legs
        drawLimb(model, part, -0.08f, 0.28f, swing, legMesh, drawMesh)
        drawLimb(model, part, 0.08f, 0.28f, -swing, legMesh, drawMesh)
        // Left & Right Arms
        drawLimb(model, part, -0.21f, 0.58f, -swing * 0.85f, armMesh, drawMesh)
        drawLimb(model, part, 0.21f, 0.58f, swing * 0.85f, armMesh, drawMesh)
    }

    private fun drawLimb(
        parentModel: FloatArray,
        tmp: FloatArray,
        ox: Float,
        oy: Float,
        rotXDeg: Float,
        mesh: MeshData,
        drawMesh: (MeshData, FloatArray, Float) -> Unit
    ) {
        val local = FloatArray(16)
        Matrix.setIdentityM(local, 0)
        Matrix.translateM(local, 0, ox, oy, 0f)
        Matrix.rotateM(local, 0, rotXDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(tmp, 0, parentModel, 0, local, 0)
        drawMesh(mesh, tmp, 0f)
    }
}

class VillageCar(
    colorHex: Int,
    private var angle: Float,
    private val speed: Float,
    private val radius: Float = 4.95f
) {
    private val bodyMesh = MeshBuilder().apply {
        addBox(0.56f, 0.30f, 0.96f, 0f, 0.24f, 0f, colorHex)
        addBox(0.48f, 0.24f, 0.52f, 0f, 0.48f, -0.05f, 0xE2E8F0)
        // Wheels
        addBox(0.10f, 0.20f, 0.20f, -0.28f, 0.11f, 0.28f, 0x1E293B)
        addBox(0.10f, 0.20f, 0.20f, 0.28f, 0.11f, 0.28f, 0x1E293B)
        addBox(0.10f, 0.20f, 0.20f, -0.28f, 0.11f, -0.28f, 0x1E293B)
        addBox(0.10f, 0.20f, 0.20f, 0.28f, 0.11f, -0.28f, 0x1E293B)
    }.build()

    private val headlightsMesh = MeshBuilder().apply {
        addBox(0.11f, 0.09f, 0.04f, -0.18f, 0.24f, 0.49f, 0xFEF08A)
        addBox(0.11f, 0.09f, 0.04f, 0.18f, 0.24f, 0.49f, 0xFEF08A)
    }.build()

    private val pos = Vec3()
    private var yawDeg = 0f

    fun update(dt: Float) {
        angle += dt * speed
        val cx = cos(angle) * radius
        val cz = sin(angle) * radius + 0.3f
        val nx = cos(angle + 0.05f) * radius
        val nz = sin(angle + 0.05f) * radius + 0.3f
        val bridgeBoost = (1f - abs(cx - 4.5f) / 1.5f).coerceAtLeast(0f) * 0.20f
        pos.set(cx, 0.16f + bridgeBoost, cz)
        yawDeg = Math.toDegrees(atan2((nx - cx).toDouble(), (nz - cz).toDouble())).toFloat()
    }

    fun draw(headlightEmissive: Float, drawMesh: (MeshData, FloatArray, Float) -> Unit) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, pos.x, pos.y, pos.z)
        Matrix.rotateM(model, 0, yawDeg, 0f, 1f, 0f)
        drawMesh(bodyMesh, model, 0f)
        drawMesh(headlightsMesh, model, headlightEmissive)
    }
}

class VillageCloud(var x: Float, val y: Float, val z: Float, val speed: Float) {
    val mesh: MeshData = MeshBuilder().apply {
        addSphere(0.65f, 6, 8, -0.72f, 0f, 0f, 0xFFFFFF)
        addSphere(0.86f, 6, 8, 0f, 0.2f, 0f, 0xFFFFFF)
        addSphere(0.65f, 6, 8, 0.72f, 0f, 0f, 0xFFFFFF)
    }.build()
}

class WeatherParticle(val rng: Random) {
    var x = (rng.nextFloat() - 0.5f) * 20f
    var y = rng.nextFloat() * 14f
    var z = (rng.nextFloat() - 0.5f) * 16f
    val phase = rng.nextFloat() * 10f
}
