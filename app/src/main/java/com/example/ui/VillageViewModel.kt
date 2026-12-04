package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PrecipType
import com.example.data.SkyMode
import com.example.data.SolarCalculator
import com.example.data.SunSchedule
import com.example.data.WeatherGlyph
import com.example.data.WeatherRepository
import com.example.data.WeatherSnapshot
import com.example.widget.VillageAppWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ClockDisplayState(
    val h1: String = "1",
    val h2: String = "2",
    val m1: String = "0",
    val m2: String = "0",
    val secondsBadge: String = "00s",
    val amPm: String = "PM",
    val dateLabel: String = "Fri, Dec 4"
)

data class EnvironmentVisualState(
    val nightFactor: Float = 0f,
    val precipType: PrecipType = PrecipType.NONE,
    val showClouds: Boolean = true,
    val displayGlyph: WeatherGlyph = WeatherGlyph.PARTLY_CLOUDY,
    val displayCondition: String = "Partly Cloudy",
    val sunSchedule: SunSchedule = SolarCalculator.resolveSunSchedule(28.6139, 77.2090, null, null)
)

data class VillageUiState(
    val clock: ClockDisplayState = ClockDisplayState(),
    val weather: WeatherSnapshot = WeatherSnapshot(),
    val skyMode: SkyMode = SkyMode.AUTO,
    val useFahrenheit: Boolean = false,
    val environment: EnvironmentVisualState = EnvironmentVisualState(),
    val reactionMessage: String? = null,
    val isRefreshingWeather: Boolean = false
)

class VillageViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WeatherRepository(application)
    private val _uiState = MutableStateFlow(
        VillageUiState(weather = repository.loadCachedSnapshot())
    )
    val uiState: StateFlow<VillageUiState> = _uiState.asStateFlow()

    private val dateFormatter = SimpleDateFormat("EEE, MMM d", Locale.getDefault())

    init {
        recomputeClockAndEnvironment()
        startClockLoop()
        refreshWeather(hasLocationPermission = false)
    }

    private fun startClockLoop() {
        viewModelScope.launch {
            while (true) {
                recomputeClockAndEnvironment()
                delay(1000L)
            }
        }
    }

    private fun recomputeClockAndEnvironment() {
        val cal = Calendar.getInstance()
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        val hStr = hour12.toString().padStart(2, '0')
        val mStr = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
        val sStr = cal.get(Calendar.SECOND).toString().padStart(2, '0')

        val clockState = ClockDisplayState(
            h1 = hStr[0].toString(),
            h2 = hStr[1].toString(),
            m1 = mStr[0].toString(),
            m2 = mStr[1].toString(),
            secondsBadge = "${sStr}s",
            amPm = amPm,
            dateLabel = dateFormatter.format(cal.time)
        )

        _uiState.update { current ->
            current.copy(
                clock = clockState,
                environment = computeEnvironment(current.weather, current.skyMode, cal)
            )
        }
    }

    private fun computeEnvironment(
        weather: WeatherSnapshot,
        mode: SkyMode,
        cal: Calendar = Calendar.getInstance()
    ): EnvironmentVisualState {
        val schedule = SolarCalculator.resolveSunSchedule(
            latitude = weather.latitude,
            longitude = weather.longitude,
            sunriseIso = weather.sunriseIso,
            sunsetIso = weather.sunsetIso,
            calendar = cal
        )
        val autoNightFactor = SolarCalculator.computeNightFactor(schedule, cal)

        return when (mode) {
            SkyMode.AUTO -> {
                val glyph = if (autoNightFactor > 0.55f && weather.glyph == WeatherGlyph.SUN) {
                    WeatherGlyph.MOON
                } else {
                    weather.glyph
                }
                EnvironmentVisualState(
                    nightFactor = autoNightFactor,
                    precipType = weather.precipType,
                    showClouds = weather.cloudy || weather.precipType != PrecipType.NONE,
                    displayGlyph = glyph,
                    displayCondition = weather.condition,
                    sunSchedule = schedule
                )
            }
            SkyMode.SUNNY -> EnvironmentVisualState(
                nightFactor = 0f,
                precipType = PrecipType.NONE,
                showClouds = false,
                displayGlyph = WeatherGlyph.SUN,
                displayCondition = "Sunny Preview",
                sunSchedule = schedule
            )
            SkyMode.RAIN -> EnvironmentVisualState(
                nightFactor = 0.08f,
                precipType = PrecipType.RAIN,
                showClouds = true,
                displayGlyph = WeatherGlyph.RAIN,
                displayCondition = "Rain Preview",
                sunSchedule = schedule
            )
            SkyMode.SNOW -> EnvironmentVisualState(
                nightFactor = 0.05f,
                precipType = PrecipType.SNOW,
                showClouds = true,
                displayGlyph = WeatherGlyph.SNOW,
                displayCondition = "Snow Preview",
                sunSchedule = schedule
            )
            SkyMode.NIGHT -> EnvironmentVisualState(
                nightFactor = 1f,
                precipType = PrecipType.NONE,
                showClouds = false,
                displayGlyph = WeatherGlyph.MOON,
                displayCondition = "Night Preview",
                sunSchedule = schedule
            )
        }
    }

    fun cycleSkyMode() {
        _uiState.update { current ->
            val modes = SkyMode.entries
            val next = modes[(modes.indexOf(current.skyMode) + 1) % modes.size]
            current.copy(
                skyMode = next,
                environment = computeEnvironment(current.weather, next)
            )
        }
    }

    fun toggleTemperatureUnit() {
        _uiState.update { it.copy(useFahrenheit = !it.useFahrenheit) }
    }

    fun refreshWeather(hasLocationPermission: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingWeather = true) }
            val (lat, lon) = repository.resolveBestCoordinates(hasLocationPermission)
            val snapshot = repository.fetchLiveWeather(lat, lon)
            _uiState.update { current ->
                current.copy(
                    weather = snapshot,
                    environment = computeEnvironment(snapshot, current.skyMode),
                    isRefreshingWeather = false
                )
            }
            notifyAppWidget()
        }
    }

    fun onSceneEntityTapped(message: String) {
        _uiState.update { it.copy(reactionMessage = message) }
        viewModelScope.launch {
            delay(1800L)
            _uiState.update { current ->
                if (current.reactionMessage == message) current.copy(reactionMessage = null) else current
            }
        }
    }

    private fun notifyAppWidget() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, VillageAppWidgetProvider::class.java).apply {
            action = VillageAppWidgetProvider.ACTION_REFRESH_WIDGET
        }
        ctx.sendBroadcast(intent)
    }
}
