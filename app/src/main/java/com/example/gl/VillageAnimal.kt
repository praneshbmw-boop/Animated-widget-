package com.example.gl

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class AnimalKind { CAT, BIRD }

/**
 * Small low-poly village animal (Cat or Bird) that walks/hops along randomized paths
 * across the village island with articulated walk animations and tap-to-bounce interactivity.
 */
class VillageAnimal(
    val kind: AnimalKind,
    val primaryColorHex: Int,
    val accentColorHex: Int,
    seed: Int
) {
    private val rng = Random(seed)

    val position = Vec3(0f, 0.18f, 0f)
    var yawDeg: Float = 0f
        private set
    var bounce: Float = 0f
        private set

    private val targetWaypoint = Vec3()
    private var walkPhase: Float = rng.nextFloat() * 10f
    private var speed: Float = if (kind == AnimalKind.CAT) {
        0.75f + rng.nextFloat() * 0.35f
    } else {
        1.05f + rng.nextFloat() * 0.45f
    }
    private var pauseTimer: Float = 0f

    // Shared per-instance low-poly meshes
    private val bodyMesh: MeshData
    private val limbLeftMesh: MeshData
    private val limbRightMesh: MeshData
    private val tailOrWingLeftMesh: MeshData
    private val wingRightMesh: MeshData?

    val hitRadius: Float = 0.55f
    val tapMessage: String
        get() = if (kind == AnimalKind.CAT) "Meow! Cozy village cat" else "Chirp! Happy village bird"

    init {
        val start = randomSafeVillagePoint()
        position.set(start.x, 0.18f, start.z)
        pickNextTarget()

        if (kind == AnimalKind.CAT) {
            bodyMesh = MeshBuilder().apply {
                // Body
                addBox(0.20f, 0.14f, 0.34f, 0f, 0.17f, 0f, primaryColorHex)
                // Chest patch
                addBox(0.16f, 0.11f, 0.05f, 0f, 0.16f, 0.16f, accentColorHex)
                // Head
                addBox(0.17f, 0.15f, 0.16f, 0f, 0.29f, 0.19f, primaryColorHex)
                // Nose
                addBox(0.05f, 0.04f, 0.03f, 0f, 0.27f, 0.28f, 0xF472B6)
                // Pointy ears
                addCone(0.045f, 0.08f, 4, -0.055f, 0.40f, 0.19f, 0.78f, primaryColorHex)
                addCone(0.045f, 0.08f, 4, 0.055f, 0.40f, 0.19f, 0.78f, primaryColorHex)
            }.build()

            // Articulated leg pairs (pivoted at hip y = 0.13)
            limbLeftMesh = MeshBuilder().apply {
                addBox(0.055f, 0.13f, 0.055f, 0f, -0.065f, 0f, accentColorHex)
            }.build()
            limbRightMesh = MeshBuilder().apply {
                addBox(0.055f, 0.13f, 0.055f, 0f, -0.065f, 0f, accentColorHex)
            }.build()

            // Tail (pivoted at rear y = 0.22, z = -0.17)
            tailOrWingLeftMesh = MeshBuilder().apply {
                addBox(0.045f, 0.18f, 0.045f, 0f, 0.09f, -0.03f, primaryColorHex)
            }.build()
            wingRightMesh = null
        } else {
            // BIRD
            bodyMesh = MeshBuilder().apply {
                // Plump body
                addBox(0.14f, 0.12f, 0.19f, 0f, 0.14f, 0f, primaryColorHex)
                // Belly
                addBox(0.12f, 0.07f, 0.15f, 0f, 0.11f, 0.01f, accentColorHex)
                // Head
                addBox(0.11f, 0.10f, 0.11f, 0f, 0.23f, 0.08f, primaryColorHex)
                // Beak
                addCone(0.035f, 0.08f, 4, 0f, 0.22f, 0.16f, 0f, 0xFB923C)
                // Tail feathers
                addBox(0.08f, 0.04f, 0.10f, 0f, 0.17f, -0.12f, accentColorHex)
            }.build()

            // Little legs
            limbLeftMesh = MeshBuilder().apply {
                addBox(0.03f, 0.09f, 0.03f, 0f, -0.045f, 0f, 0xF59E0B)
            }.build()
            limbRightMesh = MeshBuilder().apply {
                addBox(0.03f, 0.09f, 0.03f, 0f, -0.045f, 0f, 0xF59E0B)
            }.build()

            // Flapping wings
            tailOrWingLeftMesh = MeshBuilder().apply {
                addBox(0.11f, 0.025f, 0.12f, -0.055f, 0f, 0f, accentColorHex)
            }.build()
            wingRightMesh = MeshBuilder().apply {
                addBox(0.11f, 0.025f, 0.12f, 0.055f, 0f, 0f, accentColorHex)
            }.build()
        }
    }

    fun triggerBounce() {
        bounce = 1f
        pauseTimer = 0f
    }

    fun update(dt: Float) {
        if (bounce > 0f) {
            bounce = (bounce - dt * 2.5f).coerceAtLeast(0f)
        }

        if (pauseTimer > 0f) {
            pauseTimer -= dt
            walkPhase += dt * 2.2f
            return
        }

        val dx = targetWaypoint.x - position.x
        val dz = targetWaypoint.z - position.z
        val dist = hypot(dx, dz)

        if (dist < 0.35f) {
            if (rng.nextFloat() < 0.45f) {
                pauseTimer = 0.8f + rng.nextFloat() * 1.4f
            }
            pickNextTarget()
        } else {
            val step = (speed * dt).coerceAtMost(dist)
            position.x += (dx / dist) * step
            position.z += (dz / dist) * step

            val desiredYaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
            yawDeg = lerpAngleDeg(yawDeg, desiredYaw, (dt * 7f).coerceIn(0f, 1f))
            walkPhase += dt * (if (kind == AnimalKind.CAT) 11f else 15f)
        }

        // Gentle bridge boost if crossing river strip around x = 4.5
        val bridgeBoost = (1f - abs(position.x - 4.5f) / 1.4f).coerceAtLeast(0f) * 0.22f
        val tapJump = sin(bounce * PI.toFloat()) * (if (kind == AnimalKind.BIRD) 0.72f else 0.52f)
        val walkBob = if (pauseTimer > 0f) {
            0f
        } else if (kind == AnimalKind.BIRD) {
            abs(sin(walkPhase)) * 0.09f
        } else {
            abs(sin(walkPhase)) * 0.025f
        }
        position.y = 0.17f + bridgeBoost + walkBob + tapJump
    }

    fun draw(
        viewProj: FloatArray,
        drawMesh: (MeshData, FloatArray, Float) -> Unit
    ) {
        val model = FloatArray(16)
        val partModel = FloatArray(16)

        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, position.x, position.y, position.z)
        Matrix.rotateM(model, 0, yawDeg, 0f, 1f, 0f)
        if (bounce > 0f && kind == AnimalKind.CAT) {
            Matrix.rotateM(model, 0, bounce * 360f, 0f, 1f, 0f)
        }

        drawMesh(bodyMesh, model, 0f)

        val isMoving = pauseTimer <= 0f
        val swing = if (isMoving) sin(walkPhase) * 32f else 0f

        if (kind == AnimalKind.CAT) {
            // 4 legs: front-left, back-right swing together; front-right, back-left opposite
            val legs = listOf(
                Triple(-0.065f, 0.11f, swing),
                Triple(0.065f, -0.11f, swing),
                Triple(0.065f, 0.11f, -swing),
                Triple(-0.065f, -0.11f, -swing)
            )
            legs.forEachIndexed { idx, (lx, lz, rotX) ->
                Matrix.setIdentityM(partModel, 0)
                Matrix.translateM(partModel, 0, lx, 0.13f, lz)
                Matrix.rotateM(partModel, 0, rotX, 1f, 0f, 0f)
                Matrix.multiplyMM(partModel, 0, model, 0, partModel.copyOf(), 0)
                drawMesh(if (idx % 2 == 0) limbLeftMesh else limbRightMesh, partModel, 0f)
            }

            // Wagging tail
            val tailSway = sin(walkPhase * 0.7f) * 24f
            Matrix.setIdentityM(partModel, 0)
            Matrix.translateM(partModel, 0, 0f, 0.22f, -0.17f)
            Matrix.rotateM(partModel, 0, -25f, 1f, 0f, 0f)
            Matrix.rotateM(partModel, 0, tailSway, 0f, 0f, 1f)
            Matrix.multiplyMM(partModel, 0, model, 0, partModel.copyOf(), 0)
            drawMesh(tailOrWingLeftMesh, partModel, 0f)
        } else {
            // Bird hopping legs
            val legTilt = if (isMoving) sin(walkPhase) * 20f else 0f
            for ((lx, sign) in listOf(-0.04f to 1f, 0.04f to -1f)) {
                Matrix.setIdentityM(partModel, 0)
                Matrix.translateM(partModel, 0, lx, 0.09f, 0f)
                Matrix.rotateM(partModel, 0, legTilt * sign, 1f, 0f, 0f)
                Matrix.multiplyMM(partModel, 0, model, 0, partModel.copyOf(), 0)
                drawMesh(if (sign > 0f) limbLeftMesh else limbRightMesh, partModel, 0f)
            }

            // Bird flapping wings (faster during tap jump!)
            val flapAmp = if (bounce > 0f) 52f else if (isMoving) 24f else 6f
            val flapAngle = sin(walkPhase * 1.6f) * flapAmp

            Matrix.setIdentityM(partModel, 0)
            Matrix.translateM(partModel, 0, -0.07f, 0.17f, 0f)
            Matrix.rotateM(partModel, 0, flapAngle, 0f, 0f, 1f)
            Matrix.multiplyMM(partModel, 0, model, 0, partModel.copyOf(), 0)
            drawMesh(tailOrWingLeftMesh, partModel, 0f)

            wingRightMesh?.let { rightWing ->
                Matrix.setIdentityM(partModel, 0)
                Matrix.translateM(partModel, 0, 0.07f, 0.17f, 0f)
                Matrix.rotateM(partModel, 0, -flapAngle, 0f, 0f, 1f)
                Matrix.multiplyMM(partModel, 0, model, 0, partModel.copyOf(), 0)
                drawMesh(rightWing, partModel, 0f)
            }
        }
    }

    private fun pickNextTarget() {
        val next = randomSafeVillagePoint()
        targetWaypoint.set(next.x, 0.17f, next.z)
    }

    private fun randomSafeVillagePoint(): Vec3 {
        repeat(12) {
            val angle = rng.nextFloat() * 2f * PI.toFloat()
            val radius = 1.6f + rng.nextFloat() * 6.0f
            val x = cos(angle) * radius
            val z = sin(angle) * radius
            val nearFountain = hypot(x, z - 0.5f) < 1.35f
            val inRiverOffBridge = abs(x - 4.5f) < 1.25f && abs(z - 0.5f) > 0.7f
            if (!nearFountain && !inRiverOffBridge) {
                return Vec3(x, 0.17f, z)
            }
        }
        return Vec3(-1.5f, 0.17f, 1.8f)
    }

    private fun lerpAngleDeg(from: Float, to: Float, t: Float): Float {
        var diff = (to - from) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return from + diff * t
    }
}
