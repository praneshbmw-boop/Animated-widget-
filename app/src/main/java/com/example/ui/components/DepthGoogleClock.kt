package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.ClockDisplayState
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.GoogleBlueDeep
import com.example.ui.theme.GoogleGreen
import com.example.ui.theme.GoogleGreenDeep
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.GoogleRedDeep
import com.example.ui.theme.GoogleYellow
import com.example.ui.theme.GoogleYellowDeep

@Composable
fun DepthGoogleClock(
    clock: ClockDisplayState,
    nightFactor: Float,
    parallaxX: Float,
    parallaxY: Float,
    modifier: Modifier = Modifier
) {
    val rotY by animateFloatAsState(
        targetValue = (parallaxX * 10f).coerceIn(-12f, 12f),
        animationSpec = spring(stiffness = 220f, dampingRatio = 0.75f),
        label = "clockTiltY"
    )
    val rotX by animateFloatAsState(
        targetValue = (-parallaxY * 8f + 5f).coerceIn(-10f, 14f),
        animationSpec = spring(stiffness = 220f, dampingRatio = 0.75f),
        label = "clockTiltX"
    )

    val cardColor by animateColorAsState(
        targetValue = lerp(Color(0x28FFFFFF), Color(0x520F172A), nightFactor),
        animationSpec = tween(450),
        label = "clockCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = lerp(Color(0x58FFFFFF), Color(0x24FFFFFF), nightFactor),
        animationSpec = tween(450),
        label = "clockCardBorder"
    )
    val subRowBg by animateColorAsState(
        targetValue = lerp(Color(0x5CFFFFFF), Color(0x8C0F172A), nightFactor),
        animationSpec = tween(450),
        label = "clockSubBg"
    )
    val subRowText by animateColorAsState(
        targetValue = lerp(Color(0xFF0F172A), Color(0xFFE2E8F0), nightFactor),
        animationSpec = tween(450),
        label = "clockSubText"
    )

    val density = LocalDensity.current.density

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val digitSize = if (maxWidth < 340.dp) 58.sp else 70.sp

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = cardColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .graphicsLayer {
                        rotationX = rotX
                        rotationY = rotY
                        cameraDistance = 14f * density
                    }
                    .testTag("depth_google_clock")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    ExtrudedDigit(
                        digit = clock.h1,
                        faceColor = GoogleBlue,
                        extrudeColor = GoogleBlueDeep,
                        fontSize = digitSize
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    ExtrudedDigit(
                        digit = clock.h2,
                        faceColor = GoogleRed,
                        extrudeColor = GoogleRedDeep,
                        fontSize = digitSize
                    )
                    PulsingColon(modifier = Modifier.padding(horizontal = 6.dp))
                    ExtrudedDigit(
                        digit = clock.m1,
                        faceColor = GoogleYellow,
                        extrudeColor = GoogleYellowDeep,
                        fontSize = digitSize
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    ExtrudedDigit(
                        digit = clock.m2,
                        faceColor = GoogleGreen,
                        extrudeColor = GoogleGreenDeep,
                        fontSize = digitSize
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = subRowBg
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = clock.dateLabel,
                        color = subRowText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.horizontalGradient(listOf(GoogleBlue, GoogleGreen)))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = clock.secondsBadge,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = clock.amPm,
                        color = subRowText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtrudedDigit(
    digit: String,
    faceColor: Color,
    extrudeColor: Color,
    fontSize: TextUnit
) {
    Box(contentAlignment = Alignment.Center) {
        // Soft ambient drop shadow
        Text(
            text = digit,
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            color = Color(0x36000000),
            modifier = Modifier.offset(x = 2.dp, y = 8.dp)
        )
        // Multi-layer 3D extrusion stack
        for (layer in 6 downTo 1) {
            val factor = layer / 6f
            val layerColor = lerp(faceColor, extrudeColor, factor)
            val offsetDp: Dp = (layer * 0.95f).dp
            Text(
                text = digit,
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                color = layerColor,
                modifier = Modifier.offset(x = (layer * 0.15f).dp, y = offsetDp)
            )
        }
        // Subtle bright top-left highlight edge
        Text(
            text = digit,
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            color = Color(0x66FFFFFF),
            modifier = Modifier.offset(x = (-0.6).dp, y = (-0.6).dp)
        )
        // Main vibrant Google-colored digit face
        Text(
            text = digit,
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            color = faceColor
        )
    }
}

@Composable
private fun PulsingColon(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "colonPulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "colonScale"
    )

    Column(
        modifier = modifier.scale(pulse),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ColonDot(faceColor = GoogleBlue, shadowColor = GoogleBlueDeep)
        ColonDot(faceColor = GoogleRed, shadowColor = GoogleRedDeep)
    }
}

@Composable
private fun ColonDot(faceColor: Color, shadowColor: Color) {
    Box(modifier = Modifier.size(11.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .offset(y = 2.5.dp)
                .clip(CircleShape)
                .background(shadowColor)
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(faceColor)
        )
    }
}
