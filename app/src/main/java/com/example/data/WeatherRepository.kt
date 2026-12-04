package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface OpenMeteoService {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,weather_code,is_day",
        @Query("daily") daily: String = "sunrise,sunset",
        @Query("timezone") timezone: String = "auto",
        @Query("forecast_days") forecastDays: Int = 1
    ): OpenMeteoResponse
}

interface ReverseGeocodeService {
    @GET("data/reverse-geocode-client")
    suspend fun reverseGeocode(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("localityLanguage") language: String = "en"
    ): ReverseGeocodeResponse
}

class WeatherRepository(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val meteoApi: OpenMeteoService = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoService::class.java)

    private val geoApi: ReverseGeocodeService = Retrofit.Builder()
        .baseUrl("https://api.bigdatacloud.net/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(ReverseGeocodeService::class.java)

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCachedSnapshot(): WeatherSnapshot {
        val temp = prefs.getInt(KEY_TEMP, 24)
        val cond = prefs.getString(KEY_COND, "Partly Cloudy") ?: "Partly Cloudy"
        val city = prefs.getString(KEY_CITY, "Local Village") ?: "Local Village"
        val lat = prefs.getFloat(KEY_LAT, 28.6139f).toDouble()
        val lon = prefs.getFloat(KEY_LON, 77.2090f).toDouble()
        val sunrise = prefs.getString(KEY_SUNRISE, null)
        val sunset = prefs.getString(KEY_SUNSET, null)
        return WeatherSnapshot(
            tempCelsius = temp,
            condition = cond,
            city = city,
            latitude = lat,
            longitude = lon,
            sunriseIso = sunrise,
            sunsetIso = sunset,
            isLiveLoaded = prefs.contains(KEY_TEMP)
        )
    }

    @SuppressLint("MissingPermission")
    fun resolveBestCoordinates(hasLocationPermission: Boolean): Pair<Double, Double> {
        if (hasLocationPermission) {
            try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                if (lm != null) {
                    val providers = listOf(
                        LocationManager.NETWORK_PROVIDER,
                        LocationManager.GPS_PROVIDER,
                        LocationManager.PASSIVE_PROVIDER
                    )
                    var best: Location? = null
                    for (provider in providers) {
                        if (lm.isProviderEnabled(provider)) {
                            val candidate = lm.getLastKnownLocation(provider)
                            if (candidate != null && (best == null || candidate.time > best.time)) {
                                best = candidate
                            }
                        }
                    }
                    if (best != null) {
                        return best.latitude to best.longitude
                    }
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        return 28.6139 to 77.2090
    }

    suspend fun fetchLiveWeather(lat: Double, lon: Double): WeatherSnapshot = withContext(Dispatchers.IO) {
        val cached = loadCachedSnapshot()
        try {
            val meteo = meteoApi.getForecast(latitude = lat, longitude = lon)
            val current = meteo.current
            val code = current?.weatherCode ?: 2
            val isDay = (current?.isDay ?: 1) == 1
            val mapped = mapWeatherCode(code, isDay)
            val sunrise = meteo.daily?.sunrise?.firstOrNull()
            val sunset = meteo.daily?.sunset?.firstOrNull()

            var city = "Your Area"
            try {
                val geo = geoApi.reverseGeocode(lat, lon)
                city = geo.city?.takeIf { it.isNotBlank() }
                    ?: geo.locality?.takeIf { it.isNotBlank() }
                    ?: geo.principalSubdivision?.takeIf { it.isNotBlank() }
                    ?: "Your Area"
            } catch (_: Exception) {
            }

            val snapshot = WeatherSnapshot(
                tempCelsius = kotlin.math.round(current?.temperature2m ?: 24.0).toInt(),
                condition = mapped.condition,
                glyph = mapped.glyph,
                precipType = mapped.precip,
                cloudy = mapped.cloudy,
                city = city,
                latitude = lat,
                longitude = lon,
                sunriseIso = sunrise,
                sunsetIso = sunset,
                isLiveLoaded = true
            )

            prefs.edit()
                .putInt(KEY_TEMP, snapshot.tempCelsius)
                .putString(KEY_COND, snapshot.condition)
                .putString(KEY_CITY, snapshot.city)
                .putFloat(KEY_LAT, lat.toFloat())
                .putFloat(KEY_LON, lon.toFloat())
                .putString(KEY_SUNRISE, sunrise)
                .putString(KEY_SUNSET, sunset)
                .apply()

            snapshot
        } catch (_: Exception) {
            cached.copy(latitude = lat, longitude = lon)
        }
    }

    private data class MappedCode(
        val condition: String,
        val glyph: WeatherGlyph,
        val precip: PrecipType,
        val cloudy: Boolean
    )

    private fun mapWeatherCode(code: Int, isDay: Boolean): MappedCode {
        return when {
            code == 0 -> MappedCode(
                condition = "Clear Sky",
                glyph = if (isDay) WeatherGlyph.SUN else WeatherGlyph.MOON,
                precip = PrecipType.NONE,
                cloudy = false
            )
            code <= 3 -> MappedCode(
                condition = "Partly Cloudy",
                glyph = if (isDay) WeatherGlyph.PARTLY_CLOUDY else WeatherGlyph.CLOUDY,
                precip = PrecipType.NONE,
                cloudy = true
            )
            code <= 48 -> MappedCode(
                condition = "Misty Fog",
                glyph = WeatherGlyph.FOG,
                precip = PrecipType.NONE,
                cloudy = true
            )
            code in 51..67 || code in 80..82 -> MappedCode(
                condition = "Rainy",
                glyph = WeatherGlyph.RAIN,
                precip = PrecipType.RAIN,
                cloudy = true
            )
            code in 71..77 || code in 85..86 -> MappedCode(
                condition = "Snowfall",
                glyph = WeatherGlyph.SNOW,
                precip = PrecipType.SNOW,
                cloudy = true
            )
            code >= 95 -> MappedCode(
                condition = "Thunderstorm",
                glyph = WeatherGlyph.THUNDER,
                precip = PrecipType.RAIN,
                cloudy = true
            )
            else -> MappedCode(
                condition = "Breezy",
                glyph = if (isDay) WeatherGlyph.PARTLY_CLOUDY else WeatherGlyph.MOON,
                precip = PrecipType.NONE,
                cloudy = true
            )
        }
    }

    companion object {
        const val PREFS_NAME = "village_widget_prefs"
        const val KEY_TEMP = "temp_c"
        const val KEY_COND = "condition"
        const val KEY_CITY = "city"
        const val KEY_LAT = "lat"
        const val KEY_LON = "lon"
        const val KEY_SUNRISE = "sunrise"
        const val KEY_SUNSET = "sunset"
    }
}
