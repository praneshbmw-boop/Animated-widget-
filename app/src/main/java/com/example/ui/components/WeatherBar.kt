package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SkyMode
import com.example.data.WeatherGlyph
import com.example.ui.VillageUiState
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.GoogleYellow
import kotlin.math.roundToInt

@Composable
fun WeatherBar(
    state: VillageUiState,
    onCycleMode: () -> Unit,
    onToggleUnit: () -> Unit,
    onRefreshWeather: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nightFactor = state.environment.nightFactor
    val containerColor by animateColorAsState(
        targetValue = lerp(Color(0x52FFFFFF), Color(0x780F172A), nightFactor),
        animationSpec = tween(450),
        label = "weatherBarBg"
    )
    val borderColor by animateColorAsState(
        targetValue = lerp(Color(0x88FFFFFF), Color(0x36FFFFFF), nightFactor),
        animationSpec = tween(450),
        label = "weatherBarBorder"
    )
    val contentColor by animateColorAsState(
        targetValue = lerp(Color(0xFF0F172A), Color(0xFFF8FAFC), nightFactor),
        animationSpec = tween(450),
        label = "weatherBarText"
    )
    val pillBgColor by animateColorAsState(
        targetValue = lerp(Color(0xB8FFFFFF), Color(0x33FFFFFF), nightFactor),
        animationSpec = tween(450),
        label = "modePillBg"
    )

    val tempValue = if (state.useFahrenheit) {
        ((state.weather.tempCelsius * 9f / 5f) + 32f).roundToInt()
    } else {
        state.weather.tempCelsius
    }
    val unitLabel = if (state.useFahrenheit) "°F" else "°C"

    val modeLabel = when (state.skyMode) {
        SkyMode.AUTO -> stringResource(R.string.mode_auto)
        SkyMode.SUNNY -> stringResource(R.string.mode_sunny)
        SkyMode.RAIN -> stringResource(R.string.mode_rain)
        SkyMode.SNOW -> stringResource(R.string.mode_snow)
        SkyMode.NIGHT -> stringResource(R.string.mode_night)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WeatherConditionIcon(
                    glyph = state.environment.displayGlyph,
                    modifier = Modifier.size(32.dp)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier
                            .clickable(onClick = onToggleUnit)
                            .testTag("weather_temp_toggle")
                    ) {
                        Text(
                            text = "$tempValue$unitLabel",
                            color = contentColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = state.environment.displayCondition,
                            color = contentColor.copy(alpha = 0.86f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.72f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = state.weather.city,
                            color = contentColor.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.WbTwilight,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${state.environment.sunSchedule.sunriseFormatted} · ${state.environment.sunSchedule.sunsetFormatted}",
                            color = contentColor.copy(alpha = 0.68f),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefreshWeather,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("refresh_weather_button")
                ) {
                    if (state.isRefreshingWeather) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = contentColor
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = stringResource(R.string.cd_refresh_weather),
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                FilledTonalButton(
                    onClick = onCycleMode,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = pillBgColor,
                        contentColor = contentColor
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sky_mode_button")
                ) {
                    Text(
                        text = modeLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherConditionIcon(glyph: WeatherGlyph, modifier: Modifier = Modifier) {
    val (icon, tint) = when (glyph) {
        WeatherGlyph.SUN -> Icons.Rounded.WbSunny to GoogleYellow
        WeatherGlyph.MOON -> Icons.Rounded.NightsStay to Color(0xFFFDE68A)
        WeatherGlyph.PARTLY_CLOUDY -> Icons.Rounded.Cloud to Color(0xFFFFFFFF)
        WeatherGlyph.CLOUDY -> Icons.Rounded.Cloud to Color(0xFFE2E8F0)
        WeatherGlyph.FOG -> Icons.Rounded.Grain to Color(0xFFCBD5E1)
        WeatherGlyph.RAIN -> Icons.Rounded.WaterDrop to GoogleBlue
        WeatherGlyph.SNOW -> Icons.Rounded.AcUnit to Color(0xFFE0F2FE)
        WeatherGlyph.THUNDER -> Icons.Rounded.Thunderstorm to Color(0xFFFACC15)
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(R.string.cd_weather_icon),
        tint = tint,
        modifier = modifier
    )
}
