package com.berat.namazasistani

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.util.Calendar
import java.util.Date

object PrayerCalculator {
    val prayerKeys = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")

    fun parameters(methodCode: String, madhabCode: String) = when (methodCode) {
        "TURKEY", "TURKEY_APPROX" -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters.apply {
            // Turkish/Diyanet-style angle calculation: 18° Fajr and 17° Isha.
            fajrAngle = 18.0
            ishaAngle = 17.0
        }
        "EGYPT" -> CalculationMethod.EGYPTIAN.parameters
        "KARACHI" -> CalculationMethod.KARACHI.parameters
        "UMM_AL_QURA" -> CalculationMethod.UMM_AL_QURA.parameters
        "DUBAI" -> CalculationMethod.DUBAI.parameters
        "QATAR" -> CalculationMethod.QATAR.parameters
        "KUWAIT" -> CalculationMethod.KUWAIT.parameters
        "MOONSIGHT" -> CalculationMethod.MOON_SIGHTING_COMMITTEE.parameters
        "SINGAPORE" -> CalculationMethod.SINGAPORE.parameters
        "NORTH_AMERICA" -> CalculationMethod.NORTH_AMERICA.parameters
        else -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
    }.apply {
        madhab = if (madhabCode == "SHAFI") Madhab.SHAFI else Madhab.HANAFI
        highLatitudeRule = HighLatitudeRule.MIDDLE_OF_THE_NIGHT
    }

    fun times(
        latitude: Double,
        longitude: Double,
        calendar: Calendar,
        methodCode: String,
        madhabCode: String
    ): List<Pair<String, Date>> {
        require(latitude.isFinite() && latitude in -90.0..90.0) { "Latitude is outside its valid range" }
        require(longitude.isFinite() && longitude in -180.0..180.0) { "Longitude is outside its valid range" }

        // Adhan expects local Gregorian date components; its returned Date values represent UTC instants.
        val localDate = calendar.clone() as Calendar
        val dateComponents = DateComponents(
            localDate.get(Calendar.YEAR),
            localDate.get(Calendar.MONTH) + 1,
            localDate.get(Calendar.DAY_OF_MONTH)
        )
        val prayerTimes = PrayerTimes(
            Coordinates(latitude, longitude),
            dateComponents,
            parameters(methodCode, madhabCode)
        )

        val rawTimes = listOf(
            "fajr" to prayerTimes.fajr,
            "dhuhr" to prayerTimes.dhuhr,
            "asr" to prayerTimes.asr,
            "maghrib" to prayerTimes.maghrib,
            "isha" to prayerTimes.isha
        )
        if (rawTimes.any { it.second == null }) {
            throw IllegalStateException("Prayer times are unavailable for this date and location")
        }
        return rawTimes.map { (key, time) -> key to requireNotNull(time) }
    }
}
