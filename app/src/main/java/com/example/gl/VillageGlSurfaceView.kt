package com.example.gl

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import com.example.data.PrecipType
import kotlin.math.hypot

@SuppressLint("ViewConstructor")
class VillageGlSurfaceView(
    context: Context,
    onEntityTapped: (String) -> Unit,
    private val onPointerParallax: (nx: Float, ny: Float) -> Unit
) : GLSurfaceView(context) {

    private val renderer: VillageRenderer
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderMediaOverlay(false)

        renderer = VillageRenderer(onEntityTapped)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun updateEnvironment(
        nightFactor: Float,
        precipType: PrecipType,
        showClouds: Boolean
    ) {
        renderer.targetNightFactor = nightFactor
        renderer.targetPrecip = precipType
        renderer.targetShowClouds = showClouds
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        val nx = ((event.x / w) - 0.5f) * 2f
        val ny = ((event.y / h) - 0.5f) * 2f
        onPointerParallax(nx, ny)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                renderer.isDragging = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                lastX = event.x
                lastY = event.y
                renderer.camYaw -= dx * 0.007f
                renderer.camPitch = (renderer.camPitch + dy * 0.004f).coerceIn(0.22f, 0.70f)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                renderer.isDragging = false
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    val dist = hypot(event.x - downX, event.y - downY)
                    if (dist < 16f) {
                        val tapX = event.x
                        val tapY = event.y
                        queueEvent { renderer.handleTap(tapX, tapY) }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
