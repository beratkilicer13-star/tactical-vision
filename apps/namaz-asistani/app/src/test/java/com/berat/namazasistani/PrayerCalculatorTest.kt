package com.berat.namazasistani

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PrayerCalculatorTest {
    @Test
    fun returnsFiveChronologicalPrayerTimesForIstanbul() {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 28)
        }
        val result = PrayerCalculator.times(
            latitude = 41.0082,
            longitude = 28.9784,
            calendar = calendar,
            methodCode = "TURKEY",
            madhabCode = "HANAFI"
        )

        assertEquals(5, result.size)
        assertEquals(
            listOf("fajr", "dhuhr", "asr", "maghrib", "isha"),
            result.map { it.first }
        )
        assertTrue(
            result.zipWithNext().all { (first, second) -> first.second.before(second.second) }
        )
    }

    @Test
    fun turkeyMethodReturnsFiveOrderedPrayerTimes() {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 29)
        }
        val result = PrayerCalculator.times(38.4891, 43.3800, calendar, "TURKEY", "HANAFI")
        assertEquals(5, result.size)
        assertTrue(result.zipWithNext().all { (first, second) -> first.second.before(second.second) })
    }

    @Test
    fun shafiAndHanafiProduceValidAsrTimes() {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.JUNE)
            set(Calendar.DAY_OF_MONTH, 15)
        }
        val shafi = PrayerCalculator.times(41.0082, 28.9784, calendar, "MWL", "SHAFI")
        val hanafi = PrayerCalculator.times(41.0082, 28.9784, calendar, "MWL", "HANAFI")

        assertTrue(shafi[2].second.time <= hanafi[2].second.time)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidLatitude() {
        PrayerCalculator.times(91.0, 0.0, Calendar.getInstance(), "MWL", "HANAFI")
    }
}
