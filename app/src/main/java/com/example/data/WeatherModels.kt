package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class PrecipType { NONE, RAIN, SNOW }

enum class SkyMode(val labelResName: String) {
    AUTO("Auto"),
    SUNNY("Sunny"),
    RAIN("Rain"),
    SNOW("Snow"),
    NIGHT("Night")
}

enum class WeatherGlyph {
    SUN, MOON, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SNOW, THUNDER
}

data class SunSchedule(
    val sunriseMinutes: Float,
    val sunsetMinutes: Float,
    val sunriseFormatted: String,
    val sunsetFormatted: String
)

data class WeatherSnapshot(
    val tempCelsius: Int = 24,
    val condition: String = "Partly Cloudy",
    val glyph: WeatherGlyph = WeatherGlyph.PARTLY_CLOUDY,
    val precipType: PrecipType = PrecipType.NONE,
    val cloudy: Boolean = true,
    val city: String = "Local Village",
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
    val sunriseIso: String? = null,
    val sunsetIso: String? = null,
    val isLiveLoaded: Boolean = false
)

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
    val current: CurrentWeatherDto? = null,
    val daily: DailyWeatherDto? = null
)

@JsonClass(generateAdapter = true)
data class CurrentWeatherDto(
    @Json(name = "temperature_2m") val temperature2m: Double = 24.0,
    @Json(name = "weather_code") val weatherCode: Int = 2,
    @Json(name = "is_day") val isDay: Int = 1
)

@JsonClass(generateAdapter = true)
data class DailyWeatherDto(
    val sunrise: List<String> = emptyList(),
    val sunset: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ReverseGeocodeResponse(
    val city: String? = null,
    val locality: String? = null,
    val principalSubdivision: String? = null
)
