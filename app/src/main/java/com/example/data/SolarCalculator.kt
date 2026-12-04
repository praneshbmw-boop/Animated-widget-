package com.example.data

import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Computes local sunrise/sunset times and a smooth twilight factor [0f = full day, 1f = full night].
 * Uses Open-Meteo daily ISO timestamps when available, and falls back to astronomical NOAA solar
 * calculation from latitude/longitude so day/night transitions are always anchored to local sun times.
 */
object SolarCalculator {

    private const val TWILIGHT_HALF_WINDOW_MINUTES = 35f

    fun resolveSunSchedule(
        latitude: Double,
        longitude: Double,
        sunriseIso: String?,
        sunsetIso: String?,
        calendar: Calendar = Calendar.getInstance()
    ): SunSchedule {
        val parsedSunrise = parseIsoMinutesOfDay(sunriseIso)
        val parsedSunset = parseIsoMinutesOfDay(sunsetIso)
        if (parsedSunrise != null && parsedSunset != null && parsedSunset > parsedSunrise) {
            return SunSchedule(
                sunriseMinutes = parsedSunrise,
                sunsetMinutes = parsedSunset,
                sunriseFormatted = formatMinutes(parsedSunrise),
                sunsetFormatted = formatMinutes(parsedSunset)
            )
        }
        return computeAstronomicalSchedule(latitude, longitude, calendar)
    }

    /**
     * Returns 0f during bright day, 1f during deep night, and smoothly transitions across
     * +/- 35 minutes around local sunrise and sunset using cosine interpolation.
     */
    fun computeNightFactor(
        schedule: SunSchedule,
        calendar: Calendar = Calendar.getInstance()
    ): Float {
        val nowMinutes =
            calendar.get(Calendar.HOUR_OF_DAY) * 60f +
                calendar.get(Calendar.MINUTE) +
                calendar.get(Calendar.SECOND) / 60f

        val srStart = schedule.sunriseMinutes - TWILIGHT_HALF_WINDOW_MINUTES
        val srEnd = schedule.sunriseMinutes + TWILIGHT_HALF_WINDOW_MINUTES
        val ssStart = schedule.sunsetMinutes - TWILIGHT_HALF_WINDOW_MINUTES
        val ssEnd = schedule.sunsetMinutes + TWILIGHT_HALF_WINDOW_MINUTES

        return when {
            nowMinutes < srStart -> 1f
            nowMinutes <= srEnd -> {
                val t = ((nowMinutes - srStart) / (srEnd - srStart)).coerceIn(0f, 1f)
                1f - smoothstep(t)
            }
            nowMinutes < ssStart -> 0f
            nowMinutes <= ssEnd -> {
                val t = ((nowMinutes - ssStart) / (ssEnd - ssStart)).coerceIn(0f, 1f)
                smoothstep(t)
            }
            else -> 1f
        }
    }

    private fun smoothstep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun parseIsoMinutesOfDay(iso: String?): Float? {
        if (iso.isNullOrBlank()) return null
        val tIndex = iso.indexOf('T')
        if (tIndex < 0 || tIndex + 5 >= iso.length) return null
        val timePart = iso.substring(tIndex + 1)
        val parts = timePart.split(':')
        if (parts.size < 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].take(2).toIntOrNull() ?: return null
        return hour * 60f + minute
    }

    private fun computeAstronomicalSchedule(
        latitude: Double,
        longitude: Double,
        calendar: Calendar
    ): SunSchedule {
        val dayOfYear = calendar.get(Calendar.DAY_OF_YEAR)
        val tzOffsetHours =
            (calendar.get(Calendar.ZONE_OFFSET) + calendar.get(Calendar.DST_OFFSET)) / 3_600_000.0

        val rad = PI / 180.0
        val deg = 180.0 / PI

        // Fractional year in radians
        val gamma = (2.0 * PI / 365.0) * (dayOfYear - 1)
        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) -
                0.040849 * sin(2 * gamma)
            )
        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) -
            0.002697 * cos(3 * gamma) +
            0.00148 * sin(3 * gamma)

        val latRad = latitude * rad
        val cosHa = (cos(90.833 * rad) / (cos(latRad) * cos(decl)) - tan(latRad) * tan(decl))
            .coerceIn(-0.999, 0.999)
        val haDeg = acos(cosHa) * deg

        val sunriseUtc = 720.0 - 4.0 * (longitude + haDeg) - eqTime
        val sunsetUtc = 720.0 - 4.0 * (longitude - haDeg) - eqTime

        val sunriseLocal = (sunriseUtc + tzOffsetHours * 60.0).modMinutes()
        val sunsetLocal = (sunsetUtc + tzOffsetHours * 60.0).modMinutes()

        return SunSchedule(
            sunriseMinutes = sunriseLocal.toFloat(),
            sunsetMinutes = sunsetLocal.toFloat(),
            sunriseFormatted = formatMinutes(sunriseLocal.toFloat()),
            sunsetFormatted = formatMinutes(sunsetLocal.toFloat())
        )
    }

    private fun Double.modMinutes(): Double {
        val m = this % 1440.0
        return if (m < 0) m + 1440.0 else m
    }

    private fun formatMinutes(minutesOfDay: Float): String {
        val total = floor(minutesOfDay).toInt().coerceIn(0, 1439)
        val h24 = total / 60
        val min = total % 60
        val amPm = if (h24 >= 12) "PM" else "AM"
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        return String.format(Locale.getDefault(), "%d:%02d %s", h12, min, amPm)
    }
}
