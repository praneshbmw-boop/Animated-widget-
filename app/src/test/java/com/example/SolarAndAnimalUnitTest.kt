package com.example

import com.example.data.SolarCalculator
import com.example.gl.AnimalKind
import com.example.gl.VillageAnimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.math.hypot

class SolarAndAnimalUnitTest {

    @Test
    fun solarCalculator_smoothlyTransitionsAcrossSunriseAndSunset() {
        val schedule = SolarCalculator.resolveSunSchedule(
            latitude = 28.6139,
            longitude = 77.2090,
            sunriseIso = "2026-12-04T06:58",
            sunsetIso = "2026-12-04T17:26"
        )

        val preDawn = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 5)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val atSunrise = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 6)
            set(Calendar.MINUTE, 58)
            set(Calendar.SECOND, 0)
        }
        val midday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
        }
        val atSunset = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 17)
            set(Calendar.MINUTE, 26)
            set(Calendar.SECOND, 0)
        }
        val night = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 21)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }

        assertEquals(1f, SolarCalculator.computeNightFactor(schedule, preDawn), 0.001f)
        assertEquals(0.5f, SolarCalculator.computeNightFactor(schedule, atSunrise), 0.02f)
        assertEquals(0f, SolarCalculator.computeNightFactor(schedule, midday), 0.001f)
        assertEquals(0.5f, SolarCalculator.computeNightFactor(schedule, atSunset), 0.02f)
        assertEquals(1f, SolarCalculator.computeNightFactor(schedule, night), 0.001f)
    }

    @Test
    fun villageAnimal_walksAlongPathAndBouncesOnTap() {
        val cat = VillageAnimal(AnimalKind.CAT, 0xF97316, 0xFFF7ED, seed = 101)
        val startX = cat.position.x
        val startZ = cat.position.z

        repeat(20) {
            cat.update(0.05f)
        }

        val movedDist = hypot(cat.position.x - startX, cat.position.z - startZ)
        assertTrue("Expected cat to move along random path", movedDist > 0.1f)

        cat.triggerBounce()
        assertEquals(1f, cat.bounce, 0.001f)
        cat.update(0.05f)
        assertTrue("Expected tapped cat to leap upwards", cat.position.y > 0.25f)
    }
}
