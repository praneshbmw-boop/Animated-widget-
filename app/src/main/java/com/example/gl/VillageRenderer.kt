package com.example.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.PrecipType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class VillageRenderer(
    private val onEntityTapped: (String) -> Unit
) : GLSurfaceView.Renderer {

    // Target environment state (updated from Compose)
    @Volatile var targetNightFactor: Float = 0f
    @Volatile var targetPrecip: PrecipType = PrecipType.NONE
    @Volatile var targetShowClouds: Boolean = true

    // Smoothly interpolated visual state
    private var currentNightFactor: Float = 0f
    private var currentRainFactor: Float = 0f

    // Orbit camera state
    @Volatile var camYaw: Float = 0.28f
    @Volatile var camPitch: Float = 0.38f
    @Volatile var isDragging: Boolean = false
    private val camDist = 20.5f

    private var viewportWidth = 1
    private var viewportHeight = 1

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val invViewProjMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(16)

    // Shader handles
    private var meshProgram = 0
    private var uMvpHandle = 0
    private var uModelHandle = 0
    private var uLightDirHandle = 0
    private var uLightColorHandle = 0
    private var uAmbientTopHandle = 0
    private var uAmbientBotHandle = 0
    private var uFogColorHandle = 0
    private var uFogDensityHandle = 0
    private var uEmissiveHandle = 0
    private var uAlphaHandle = 0
    private var aPosHandle = 0
    private var aNormalHandle = 0
    private var aColorHandle = 0

    private var particleProgram = 0
    private var uPartVpHandle = 0
    private var uPartColorHandle = 0
    private var uPartSizeHandle = 0
    private var aPartPosHandle = 0

    private var skyProgram = 0
    private var uSkyTopHandle = 0
    private var uSkyMidHandle = 0
    private var uSkyBotHandle = 0
    private var aSkyPosHandle = 0
    private lateinit var skyQuadBuffer: FloatBuffer

    // Scene geometry & entities
    private lateinit var islandStaticMesh: MeshData
    private lateinit var windmillBladesMesh: MeshData
    private lateinit var lampPolesMesh: MeshData
    private lateinit var lampBulbsMesh: MeshData
    private lateinit var sunOrbMesh: MeshData
    private lateinit var smokeMesh: MeshData

    private val houses = mutableListOf<VillageHouse>()
    private val smokePuffs = mutableListOf<SmokePuff>()
    private val trees = mutableListOf<VillageTree>()
    private val villagers = mutableListOf<VillageVillager>()
    private val animals = mutableListOf<VillageAnimal>()
    private val cars = mutableListOf<VillageCar>()
    private val clouds = mutableListOf<VillageCloud>()
    private val weatherParticles = mutableListOf<WeatherParticle>()
    private lateinit var particleBuffer: FloatBuffer

    private val identityModel = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private var lastFrameNs = 0L
    private var elapsedSec = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        compileShaders()
        buildScene()
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 42f, aspect, 0.5f, 120f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs
        elapsedSec += dt

        // Smooth fade interpolation for sunrise/sunset, weather transitions & emissive window lights
        val fadeAlpha = 1f - exp(-dt * 2.6f)
        currentNightFactor += (targetNightFactor - currentNightFactor) * fadeAlpha
        val rainGoal = if (targetPrecip == PrecipType.RAIN) 1f else 0f
        currentRainFactor += (rainGoal - currentRainFactor) * fadeAlpha

        if (!isDragging) {
            camYaw += dt * 0.06f
        }

        val camX = sin(camYaw) * cos(camPitch) * camDist
        val camZ = cos(camYaw) * cos(camPitch) * camDist
        val camY = sin(camPitch) * camDist + 1.5f
        // Aim slightly upward (y = 3.6) so the village rests gracefully in the lower half of the screen
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, 3.6f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
        Matrix.invertM(invViewProjMatrix, 0, viewProjMatrix, 0)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        drawSkyGradient()

        // Compute smoothly faded lighting & fog colors
        val sunR = lerp3(1.00f, 0.88f, 0.58f, currentRainFactor, currentNightFactor)
        val sunG = lerp3(0.96f, 0.90f, 0.66f, currentRainFactor, currentNightFactor)
        val sunB = lerp3(0.84f, 0.94f, 0.96f, currentRainFactor, currentNightFactor)
        val sunIntensity = lerp3(1.12f, 0.68f, 0.36f, currentRainFactor, currentNightFactor)

        val ambTopR = lerp3(0.55f, 0.50f, 0.25f, currentRainFactor, currentNightFactor)
        val ambTopG = lerp3(0.62f, 0.54f, 0.30f, currentRainFactor, currentNightFactor)
        val ambTopB = lerp3(0.68f, 0.60f, 0.48f, currentRainFactor, currentNightFactor)

        val fogR = lerp3(0.86f, 0.58f, 0.11f, currentRainFactor, currentNightFactor)
        val fogG = lerp3(0.95f, 0.64f, 0.15f, currentRainFactor, currentNightFactor)
        val fogB = lerp3(1.00f, 0.72f, 0.27f, currentRainFactor, currentNightFactor)

        // Smoothly glowing windows, street lamps, and headlights as night deepens
        val windowEmissive = smoothGlow(0.10f, 1.35f, currentNightFactor, currentRainFactor * 0.35f)
        val lampEmissive = smoothGlow(0.08f, 1.65f, currentNightFactor, currentRainFactor * 0.25f)
        val headlightEmissive = smoothGlow(0.15f, 1.50f, currentNightFactor, currentRainFactor * 0.65f)

        GLES20.glUseProgram(meshProgram)
        GLES20.glUniform3f(uLightDirHandle, 0.52f, 0.76f, 0.40f)
        GLES20.glUniform3f(uLightColorHandle, sunR * sunIntensity, sunG * sunIntensity, sunB * sunIntensity)
        GLES20.glUniform3f(uAmbientTopHandle, ambTopR, ambTopG, ambTopB)
        GLES20.glUniform3f(uAmbientBotHandle, 0.22f * (1f - currentNightFactor * 0.55f), 0.30f * (1f - currentNightFactor * 0.55f), 0.20f)
        GLES20.glUniform3f(uFogColorHandle, fogR, fogG, fogB)
        GLES20.glUniform1f(uFogDensityHandle, 0.012f)

        // 1. Static Island, Plaza, Fountain, Bridge, River, Road, Stalls, Windmill Tower
        drawMesh(islandStaticMesh, identityModel, 0f, 1f)
        drawMesh(lampPolesMesh, identityModel, 0f, 1f)
        drawMesh(lampBulbsMesh, identityModel, lampEmissive, 1f)

        // 2. Spinning Windmill Blades
        val wmModel = FloatArray(16)
        Matrix.setIdentityM(wmModel, 0)
        Matrix.translateM(wmModel, 0, -5.8f, 0.15f, -5.0f)
        Matrix.rotateM(wmModel, 0, 37.2f, 0f, 1f, 0f)
        Matrix.translateM(wmModel, 0, 0f, 2.55f, 0.65f)
        Matrix.rotateM(wmModel, 0, -elapsedSec * 78f, 0f, 0f, 1f)
        drawMesh(windmillBladesMesh, wmModel, 0f, 1f)

        // 3. Houses (with smooth window lights + tap bounce)
        for (house in houses) {
            house.update(dt)
            house.draw(windowEmissive) { mesh, model, emissive ->
                drawMesh(mesh, model, emissive, 1f)
            }
        }

        // 4. Swaying Trees
        val treeModel = FloatArray(16)
        for (tree in trees) {
            Matrix.setIdentityM(treeModel, 0)
            Matrix.translateM(treeModel, 0, tree.x, 0.15f, tree.z)
            Matrix.rotateM(treeModel, 0, sin(elapsedSec * 1.6f + tree.phase) * 2.2f, 0f, 0f, 1f)
            Matrix.scaleM(treeModel, 0, tree.scale, tree.scale, tree.scale)
            drawMesh(tree.mesh, treeModel, 0f, 1f)
        }

        // 5. Articulated Villagers
        for (v in villagers) {
            v.update(dt, elapsedSec)
            v.draw(elapsedSec) { mesh, model, emissive ->
                drawMesh(mesh, model, emissive, 1f)
            }
        }

        // 6. Low-Poly Village Animals (Cats & Birds)
        for (animal in animals) {
            animal.update(dt)
            animal.draw(viewProjMatrix) { mesh, model, emissive ->
                drawMesh(mesh, model, emissive, 1f)
            }
        }

        // 7. Driving Cars
        for (car in cars) {
            car.update(dt)
            car.draw(headlightEmissive) { mesh, model, emissive ->
                drawMesh(mesh, model, emissive, 1f)
            }
        }

        // 8. Sun / Moon Orb
        val sunModel = FloatArray(16)
        Matrix.setIdentityM(sunModel, 0)
        // Subtle arc shift with day/night
        val sunArcY = 10.6f - sin(currentNightFactor * PI.toFloat()) * 1.4f
        Matrix.translateM(sunModel, 0, -7.0f, sunArcY, -10.5f)
        drawMesh(sunOrbMesh, sunModel, 0.95f - currentRainFactor * 0.4f, 1f)

        // 9. Drifting Clouds
        if (targetShowClouds || targetPrecip != PrecipType.NONE) {
            val cloudModel = FloatArray(16)
            for (c in clouds) {
                c.x += dt * c.speed
                if (c.x > 13f) c.x = -13f
                Matrix.setIdentityM(cloudModel, 0)
                Matrix.translateM(cloudModel, 0, c.x, c.y, c.z)
                drawMesh(c.mesh, cloudModel, 0.08f, 0.95f)
            }
        }

        // 10. Chimney Smoke Puffs (translucent, rising)
        val smokeModel = FloatArray(16)
        for (puff in smokePuffs) {
            puff.phase = (puff.phase + dt * 0.35f) % 1f
            val p = puff.phase
            val o = puff.origin
            Matrix.setIdentityM(smokeModel, 0)
            Matrix.translateM(
                smokeModel,
                0,
                o.x + sin(p * 6f) * 0.14f,
                o.y + p * 1.7f,
                o.z + p * 0.25f
            )
            val s = 0.6f + p * 1.35f
            Matrix.scaleM(smokeModel, 0, s, s, s)
            drawMesh(smokeMesh, smokeModel, 0.15f, (1f - p) * 0.55f)
        }

        // 11. Rain / Snow Particles
        if (targetPrecip != PrecipType.NONE) {
            drawParticles(dt)
        }
    }

    private fun drawMesh(mesh: MeshData, modelMatrix: FloatArray, emissive: Float, alpha: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelHandle, 1, false, modelMatrix, 0)
        GLES20.glUniform1f(uEmissiveHandle, emissive)
        GLES20.glUniform1f(uAlphaHandle, alpha)
        mesh.draw(aPosHandle, aNormalHandle, aColorHandle)
    }

    private fun drawParticles(dt: Float) {
        val isSnow = targetPrecip == PrecipType.SNOW
        val fallSpeed = if (isSnow) 2.2f else 11.0f

        particleBuffer.position(0)
        for (i in weatherParticles.indices) {
            val p = weatherParticles[i]
            p.y -= dt * fallSpeed
            if (isSnow) {
                p.x += sin(elapsedSec * 2f + p.phase) * dt * 0.45f
            }
            if (p.y < 0f) {
                p.y = 14.5f + (i % 5) * 0.4f
            }
            particleBuffer.put(p.x)
            particleBuffer.put(p.y)
            particleBuffer.put(p.z)
        }
        particleBuffer.position(0)

        GLES20.glUseProgram(particleProgram)
        GLES20.glUniformMatrix4fv(uPartVpHandle, 1, false, viewProjMatrix, 0)
        if (isSnow) {
            GLES20.glUniform4f(uPartColorHandle, 1f, 1f, 1f, 0.9f)
            GLES20.glUniform1f(uPartSizeHandle, 9.5f)
        } else {
            GLES20.glUniform4f(uPartColorHandle, 0.58f, 0.78f, 0.99f, 0.78f)
            GLES20.glUniform1f(uPartSizeHandle, 6.5f)
        }
        GLES20.glVertexAttribPointer(aPartPosHandle, 3, GLES20.GL_FLOAT, false, 12, particleBuffer)
        GLES20.glEnableVertexAttribArray(aPartPosHandle)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, weatherParticles.size)
    }

    fun handleTap(screenX: Float, screenY: Float) {
        if (viewportWidth <= 0 || viewportHeight <= 0) return
        val ndcX = (2f * screenX / viewportWidth) - 1f
        val ndcY = 1f - (2f * screenY / viewportHeight)

        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, invViewProjMatrix, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
        Matrix.multiplyMV(farWorld, 0, invViewProjMatrix, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)

        if (nearWorld[3] == 0f || farWorld[3] == 0f) return
        val ox = nearWorld[0] / nearWorld[3]
        val oy = nearWorld[1] / nearWorld[3]
        val oz = nearWorld[2] / nearWorld[3]

        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]

        var dx = fx - ox
        var dy = fy - oy
        var dz = fz - oz
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        dx /= len
        dy /= len
        dz /= len

        var bestT = Float.MAX_VALUE
        var hitAction: (() -> Unit)? = null
        var hitMessage: String? = null

        // Check Animals first (smaller & playful!)
        for (animal in animals) {
            val t = raySphereIntersect(ox, oy, oz, dx, dy, dz, animal.position.x, animal.position.y + 0.2f, animal.position.z, animal.hitRadius)
            if (t != null && t < bestT) {
                bestT = t
                hitAction = { animal.triggerBounce() }
                hitMessage = animal.tapMessage
            }
        }

        // Check Villagers
        for (v in villagers) {
            val t = raySphereIntersect(ox, oy, oz, dx, dy, dz, v.position.x, v.position.y + 0.45f, v.position.z, v.hitRadius)
            if (t != null && t < bestT) {
                bestT = t
                hitAction = { v.bounce = 1f }
                hitMessage = "Villager says hello!"
            }
        }

        // Check Houses
        for (h in houses) {
            val t = raySphereIntersect(ox, oy, oz, dx, dy, dz, h.x, 1.0f, h.z, h.hitRadius)
            if (t != null && t < bestT) {
                bestT = t
                hitAction = { h.bounce = 1f }
                hitMessage = "Cozy village cottage!"
            }
        }

        hitAction?.invoke()
        hitMessage?.let(onEntityTapped)
    }

    private fun raySphereIntersect(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        cx: Float, cy: Float, cz: Float,
        radius: Float
    ): Float? {
        val ocx = ox - cx
        val ocy = oy - cy
        val ocz = oz - cz
        val b = ocx * dx + ocy * dy + ocz * dz
        val c = ocx * ocx + ocy * ocy + ocz * ocz - radius * radius
        val disc = b * b - c
        if (disc < 0f) return null
        val t = -b - sqrt(disc)
        return if (t > 0f) t else null
    }

    private fun buildScene() {
        // Static island base, plaza, fountain, river, bridge, road, stalls, windmill tower
        islandStaticMesh = MeshBuilder().apply {
            // Earth base & grass island
            addCylinder(10.2f, 8.8f, 1.6f, 36, 0f, -0.85f, 0f, 0x7C5838)
            addCylinder(10.35f, 10.25f, 0.35f, 36, 0f, -0.02f, 0f, 0x67B854)

            // Central cobblestone plaza
            addCylinder(2.5f, 2.55f, 0.10f, 24, 0f, 0.14f, 0.5f, 0xD6CFC2)

            // Fountain
            addCylinder(0.85f, 0.95f, 0.35f, 16, 0f, 0.34f, 0.5f, 0xB0B8C2)
            addCylinder(0.70f, 0.70f, 0.38f, 16, 0f, 0.35f, 0.5f, 0x38BDF8)
            addCylinder(0.14f, 0.24f, 0.85f, 10, 0f, 0.72f, 0.5f, 0xB0B8C2)

            // River strip & arched bridge
            addBox(2.2f, 0.14f, 18.0f, 4.5f, 0.09f, 0f, 0x38BDF8)
            addBox(2.8f, 0.16f, 1.3f, 4.5f, 0.34f, 0.5f, 0x9C6644)
            addBox(2.8f, 0.25f, 0.08f, 4.5f, 0.54f, -0.05f, 0x9C6644)
            addBox(2.8f, 0.25f, 0.08f, 4.5f, 0.54f, 1.05f, 0x9C6644)

            // Circular road ring (centered at z=0.3)
            // Build ring segments around (0, 0.165, 0.3)
            val segs = 48
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val ir = 4.4f; val or = 5.5f
                val r = 0x52 / 255f; val g = 0x58 / 255f; val b = 0x66 / 255f
                addTriangle(c0 * ir, 0.165f, s0 * ir + 0.3f, c0 * or, 0.165f, s0 * or + 0.3f, c1 * or, 0.165f, s1 * or + 0.3f, 0f, 1f, 0f, r, g, b)
                addTriangle(c0 * ir, 0.165f, s0 * ir + 0.3f, c1 * or, 0.165f, s1 * or + 0.3f, c1 * ir, 0.165f, s1 * ir + 0.3f, 0f, 1f, 0f, r, g, b)
            }

            // Market Stalls
            addBox(1.1f, 0.5f, 0.6f, -1.9f, 0.40f, 1.5f, 0x9C6644)
            addBox(1.25f, 0.12f, 0.85f, -1.9f, 1.25f, 1.5f, 0xEA4335)
            addBox(1.1f, 0.5f, 0.6f, 1.9f, 0.40f, -0.9f, 0x9C6644)
            addBox(1.25f, 0.12f, 0.85f, 1.9f, 1.25f, -0.9f, 0xFBBC05)

            // Windmill Tower & Cap at (-5.8, 0.15, -5.0)
            addCylinder(0.55f, 0.90f, 2.8f, 12, -5.8f, 1.55f, -5.0f, 0xF8FAFC)
            addCone(0.75f, 0.85f, 12, -5.8f, 3.30f, -5.0f, 0f, 0xEA4335)
        }.build()

        windmillBladesMesh = MeshBuilder().apply {
            addBox(0.28f, 1.55f, 0.04f, 0f, 0.85f, 0f, 0xFEF3C7)
            addBox(0.28f, 1.55f, 0.04f, 0f, -0.85f, 0f, 0xFEF3C7)
            addBox(1.55f, 0.28f, 0.04f, 0.85f, 0f, 0f, 0xFEF3C7)
            addBox(1.55f, 0.28f, 0.04f, -0.85f, 0f, 0f, 0xFEF3C7)
        }.build()

        // Houses & Chimney Smoke
        houses.clear()
        smokePuffs.clear()
        houses += VillageHouse(-3.3f, -2.5f, 31f, 1.05f, 0xFFF1E6, 0xEA4335, true)
        houses += VillageHouse(0.3f, -3.5f, 3f, 1.15f, 0xEEF6FF, 0x4285F4, true)
        houses += VillageHouse(6.6f, -2.1f, -40f, 0.95f, 0xFEF9C3, 0x34A853, false)
        houses += VillageHouse(-6.5f, 1.1f, 68f, 1.00f, 0xFDE2E4, 0xFBBC05, true)
        houses += VillageHouse(-2.8f, 6.2f, 160f, 0.95f, 0xE2ECE9, 0xEA4335, false)
        houses += VillageHouse(6.6f, 3.2f, -108f, 1.05f, 0xFFF8E7, 0x4285F4, true)

        for (h in houses) {
            val origin = h.smokeOrigin ?: continue
            for (i in 0 until 4) {
                smokePuffs += SmokePuff(origin, i * 0.25f)
            }
        }
        smokeMesh = MeshBuilder().apply {
            addSphere(0.14f, 6, 8, 0f, 0f, 0f, 0xFFFFFF)
        }.build()

        // Street Lamps
        val lampCoords = listOf(-2.3f to -1.6f, 2.3f to 1.6f, 2.8f to -2.9f, -3.4f to 3.1f)
        lampPolesMesh = MeshBuilder().apply {
            for ((lx, lz) in lampCoords) {
                addCylinder(0.04f, 0.06f, 1.25f, 6, lx, 0.77f, lz, 0x334155)
            }
        }.build()
        lampBulbsMesh = MeshBuilder().apply {
            for ((lx, lz) in lampCoords) {
                addSphere(0.13f, 6, 8, lx, 1.45f, lz, 0xFEF08A)
            }
        }.build()

        // Trees
        trees.clear()
        val treeSpecs = listOf(
            Triple(-7.8f, -1.8f, 1.1f to true),
            Triple(-7.2f, -4.2f, 0.9f to false),
            Triple(-3.2f, -6.5f, 1.2f to false),
            Triple(2.8f, -6.5f, 1.0f to true),
            Triple(7.5f, -5.0f, 1.15f to false),
            Triple(8.3f, 0.5f, 0.95f to true),
            Triple(7.4f, 5.5f, 1.1f to false),
            Triple(2.2f, 7.6f, 1.0f to true),
            Triple(-5.2f, 5.6f, 1.2f to false),
            Triple(-7.8f, 3.6f, 0.9f to true),
            Triple(-1.5f, -1.4f, 0.8f to true),
            Triple(2.4f, 2.2f, 0.85f to false)
        )
        treeSpecs.forEachIndexed { idx, (tx, tz, pair) ->
            trees += VillageTree(tx, tz, pair.first, idx * 0.9f, pair.second)
        }

        // Articulated Villagers on 3 closed spline routes
        villagers.clear()
        val path1 = ClosedSplinePath(
            listOf(
                Vec3(-2.6f, 0.18f, 0.5f),
                Vec3(-1.4f, 0.18f, 2.7f),
                Vec3(2.0f, 0.18f, 2.2f),
                Vec3(6.2f, 0.18f, 0.5f),
                Vec3(2.2f, 0.18f, -2.0f),
                Vec3(-1.8f, 0.18f, -1.6f)
            )
        )
        val path2 = ClosedSplinePath(
            listOf(
                Vec3(-5.5f, 0.18f, 0.5f),
                Vec3(-3.8f, 0.18f, -3.8f),
                Vec3(0.5f, 0.18f, -5.6f),
                Vec3(5.8f, 0.18f, -3.2f),
                Vec3(3.2f, 0.18f, 0.5f),
                Vec3(0.2f, 0.18f, 4.8f),
                Vec3(-4.2f, 0.18f, 4.2f)
            )
        )
        val path3 = ClosedSplinePath(
            listOf(
                Vec3(-1.6f, 0.18f, -0.4f),
                Vec3(0.0f, 0.18f, -1.4f),
                Vec3(1.6f, 0.18f, 0.5f),
                Vec3(0.0f, 0.18f, 2.3f),
                Vec3(-1.7f, 0.18f, 1.3f)
            )
        )

        val shirtColors = listOf(0x4285F4, 0xEA4335, 0xFBBC05, 0x34A853, 0xA855F7, 0xEC4899, 0x06B6D4)
        val skinColors = listOf(0xFDE68A, 0xF3C6A5, 0xD99B66, 0x8D5524)
        val rng = Random(42)

        repeat(5) { i ->
            val sc = shirtColors[rng.nextInt(shirtColors.size)]
            villagers += VillageVillager(path1, 0.032f + rng.nextFloat() * 0.014f, i / 5f, sc, skinColors[rng.nextInt(skinColors.size)], if (rng.nextBoolean()) 0x1E293B else sc, rng.nextFloat() * 10f)
        }
        repeat(5) { i ->
            val sc = shirtColors[rng.nextInt(shirtColors.size)]
            villagers += VillageVillager(path2, 0.025f + rng.nextFloat() * 0.012f, i / 5f, sc, skinColors[rng.nextInt(skinColors.size)], if (rng.nextBoolean()) 0x1E293B else sc, rng.nextFloat() * 10f)
        }
        repeat(4) { i ->
            val sc = shirtColors[rng.nextInt(shirtColors.size)]
            villagers += VillageVillager(path3, 0.045f + rng.nextFloat() * 0.015f, i / 4f, sc, skinColors[rng.nextInt(skinColors.size)], if (rng.nextBoolean()) 0x1E293B else sc, rng.nextFloat() * 10f)
        }

        // Low-Poly Village Animals (Cats & Birds wandering along random paths)
        animals.clear()
        animals += VillageAnimal(AnimalKind.CAT, 0xF97316, 0xFFF7ED, seed = 101) // Ginger cat
        animals += VillageAnimal(AnimalKind.CAT, 0x334155, 0xF8FAFC, seed = 102) // Tuxedo cat
        animals += VillageAnimal(AnimalKind.CAT, 0xFDE68A, 0xD97706, seed = 103) // Cream tabby cat
        animals += VillageAnimal(AnimalKind.CAT, 0x94A3B8, 0xE2E8F0, seed = 104) // Silver cat
        animals += VillageAnimal(AnimalKind.BIRD, 0x4285F4, 0xE0F2FE, seed = 201) // Bluebird
        animals += VillageAnimal(AnimalKind.BIRD, 0xEA4335, 0xFEE2E2, seed = 202) // Cardinal
        animals += VillageAnimal(AnimalKind.BIRD, 0xFBBC05, 0xFEF9C3, seed = 203) // Canary

        // Driving Cars
        cars.clear()
        cars += VillageCar(0x4285F4, 0f, 0.36f)
        cars += VillageCar(0xEA4335, 2.2f, 0.36f)
        cars += VillageCar(0xFBBC05, 4.3f, 0.36f)

        // Sun / Moon & Clouds
        sunOrbMesh = MeshBuilder().apply {
            addSphere(1.0f, 10, 14, 0f, 0f, 0f, 0xFDE047)
        }.build()

        clouds.clear()
        for (i in 0 until 6) {
            clouds += VillageCloud(
                x = -10f + i * 4f,
                y = 8.2f + (i % 2) * 1.4f,
                z = -7f - (i % 3) * 2f,
                speed = 0.35f + (i % 3) * 0.12f
            )
        }

        // Weather Particles
        weatherParticles.clear()
        val pRng = Random(77)
        repeat(240) {
            weatherParticles += WeatherParticle(pRng)
        }
        particleBuffer = ByteBuffer
            .allocateDirect(weatherParticles.size * 3 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        val quadVerts = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, -1f,
            1f, 1f,
            -1f, 1f
        )
        skyQuadBuffer = ByteBuffer
            .allocateDirect(quadVerts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(quadVerts)
                position(0)
            }
    }

    private fun drawSkyGradient() {
        val topR = lerp3(0.220f, 0.392f, 0.043f, currentRainFactor, currentNightFactor)
        val topG = lerp3(0.741f, 0.455f, 0.063f, currentRainFactor, currentNightFactor)
        val topB = lerp3(0.973f, 0.545f, 0.149f, currentRainFactor, currentNightFactor)

        val midR = lerp3(0.490f, 0.580f, 0.102f, currentRainFactor, currentNightFactor)
        val midG = lerp3(0.827f, 0.639f, 0.153f, currentRainFactor, currentNightFactor)
        val midB = lerp3(0.988f, 0.722f, 0.286f, currentRainFactor, currentNightFactor)

        val botR = lerp3(0.878f, 0.796f, 0.169f, currentRainFactor, currentNightFactor)
        val botG = lerp3(0.949f, 0.835f, 0.247f, currentRainFactor, currentNightFactor)
        val botB = lerp3(0.996f, 0.882f, 0.420f, currentRainFactor, currentNightFactor)

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(skyProgram)
        GLES20.glUniform3f(uSkyTopHandle, topR, topG, topB)
        GLES20.glUniform3f(uSkyMidHandle, midR, midG, midB)
        GLES20.glUniform3f(uSkyBotHandle, botR, botG, botB)
        skyQuadBuffer.position(0)
        GLES20.glVertexAttribPointer(aSkyPosHandle, 2, GLES20.GL_FLOAT, false, 8, skyQuadBuffer)
        GLES20.glEnableVertexAttribArray(aSkyPosHandle)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun compileShaders() {
        val vs = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec3 aColor;
            varying vec3 vNormal;
            varying vec3 vColor;
            varying float vDist;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                gl_Position = uMvp * vec4(aPos, 1.0);
                vNormal = normalize(mat3(uModel) * aNormal);
                vColor = aColor;
                vDist = gl_Position.w;
            }
        """.trimIndent()

        val fs = """
            precision mediump float;
            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform vec3 uAmbientTop;
            uniform vec3 uAmbientBot;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform float uEmissive;
            uniform float uAlpha;
            varying vec3 vNormal;
            varying vec3 vColor;
            varying float vDist;
            void main() {
                vec3 n = normalize(vNormal);
                float diff = max(dot(n, normalize(uLightDir)), 0.0);
                float hemi = clamp(n.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 ambient = mix(uAmbientBot, uAmbientTop, hemi);
                vec3 lit = vColor * (ambient + uLightColor * diff) + vColor * uEmissive;
                float fogFactor = 1.0 - exp(-uFogDensity * uFogDensity * vDist * vDist);
                vec3 finalRgb = mix(lit, uFogColor, clamp(fogFactor, 0.0, 0.72));
                gl_FragColor = vec4(finalRgb, uAlpha);
            }
        """.trimIndent()

        meshProgram = linkProgram(vs, fs)
        uMvpHandle = GLES20.glGetUniformLocation(meshProgram, "uMvp")
        uModelHandle = GLES20.glGetUniformLocation(meshProgram, "uModel")
        uLightDirHandle = GLES20.glGetUniformLocation(meshProgram, "uLightDir")
        uLightColorHandle = GLES20.glGetUniformLocation(meshProgram, "uLightColor")
        uAmbientTopHandle = GLES20.glGetUniformLocation(meshProgram, "uAmbientTop")
        uAmbientBotHandle = GLES20.glGetUniformLocation(meshProgram, "uAmbientBot")
        uFogColorHandle = GLES20.glGetUniformLocation(meshProgram, "uFogColor")
        uFogDensityHandle = GLES20.glGetUniformLocation(meshProgram, "uFogDensity")
        uEmissiveHandle = GLES20.glGetUniformLocation(meshProgram, "uEmissive")
        uAlphaHandle = GLES20.glGetUniformLocation(meshProgram, "uAlpha")
        aPosHandle = GLES20.glGetAttribLocation(meshProgram, "aPos")
        aNormalHandle = GLES20.glGetAttribLocation(meshProgram, "aNormal")
        aColorHandle = GLES20.glGetAttribLocation(meshProgram, "aColor")

        val pVs = """
            uniform mat4 uPartVp;
            uniform float uPartSize;
            attribute vec3 aPartPos;
            void main() {
                gl_Position = uPartVp * vec4(aPartPos, 1.0);
                gl_PointSize = uPartSize;
            }
        """.trimIndent()
        val pFs = """
            precision mediump float;
            uniform vec4 uPartColor;
            void main() {
                vec2 c = gl_PointCoord - vec2(0.5);
                if (dot(c, c) > 0.25) discard;
                gl_FragColor = uPartColor;
            }
        """.trimIndent()

        particleProgram = linkProgram(pVs, pFs)
        uPartVpHandle = GLES20.glGetUniformLocation(particleProgram, "uPartVp")
        uPartColorHandle = GLES20.glGetUniformLocation(particleProgram, "uPartColor")
        uPartSizeHandle = GLES20.glGetUniformLocation(particleProgram, "uPartSize")
        aPartPosHandle = GLES20.glGetAttribLocation(particleProgram, "aPartPos")

        val skyVs = """
            attribute vec2 aSkyPos;
            varying float vY;
            void main() {
                gl_Position = vec4(aSkyPos, 0.999, 1.0);
                vY = aSkyPos.y * 0.5 + 0.5;
            }
        """.trimIndent()
        val skyFs = """
            precision mediump float;
            uniform vec3 uSkyTop;
            uniform vec3 uSkyMid;
            uniform vec3 uSkyBot;
            varying float vY;
            void main() {
                vec3 col = vY < 0.58
                    ? mix(uSkyBot, uSkyMid, vY / 0.58)
                    : mix(uSkyMid, uSkyTop, (vY - 0.58) / 0.42);
                gl_FragColor = vec4(col, 1.0);
            }
        """.trimIndent()
        skyProgram = linkProgram(skyVs, skyFs)
        uSkyTopHandle = GLES20.glGetUniformLocation(skyProgram, "uSkyTop")
        uSkyMidHandle = GLES20.glGetUniformLocation(skyProgram, "uSkyMid")
        uSkyBotHandle = GLES20.glGetUniformLocation(skyProgram, "uSkyBot")
        aSkyPosHandle = GLES20.glGetAttribLocation(skyProgram, "aSkyPos")
    }

    private fun linkProgram(vsSource: String, fsSource: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
        return GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

    private fun lerp3(day: Float, rain: Float, night: Float, rainFactor: Float, nightFactor: Float): Float {
        val dayOrRain = lerp(day, rain, rainFactor)
        return lerp(dayOrRain, night, nightFactor)
    }

    private fun smoothGlow(minGlow: Float, maxGlow: Float, nightFactor: Float, rainBoost: Float): Float {
        val t = (nightFactor + rainBoost).coerceIn(0f, 1f)
        return lerp(minGlow, maxGlow, t)
    }
}
