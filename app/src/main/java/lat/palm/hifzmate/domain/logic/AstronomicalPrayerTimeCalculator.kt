package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.MethodParams
import lat.palm.hifzmate.domain.model.PrayerTimes

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToLong

class AstronomicalPrayerTimeCalculator :
    PrayerTimeCalculator {

    override fun calculate(
        date: LocalDate,
        location: GeoLocation,
        method: MethodParams
    ): PrayerTimes {

        require(location.latitude in -90.0..90.0)
        require(location.longitude in -180.0..180.0)

        val jd = SolarMath.julianDayNoon(date)

        val (decl, eqt) = SolarMath.solar(jd)

        val dhuhrUtc =
            12.0 - location.longitude / 15.0 - eqt

        val fajrOffset = SolarMath.hourAngle(
            method.fajrAngleDeg,
            location.latitude,
            decl
        )

        val ishaOffset = SolarMath.hourAngle(
            method.ishaAngleDeg,
            location.latitude,
            decl
        )

        require(fajrOffset.isFinite())
        require(ishaOffset.isFinite())

        val correction =
            method.ihtiyathMinutes / 60.0

        val fajrUtc =
            dhuhrUtc - fajrOffset + correction

        val correctedDhuhrUtc =
            dhuhrUtc + correction

        val ishaUtc =
            dhuhrUtc + ishaOffset + correction

        return PrayerTimes(
            fajr = toInstant(date, fajrUtc),
            dhuhr = toInstant(date, correctedDhuhrUtc),
            isha = toInstant(date, ishaUtc)
        )
    }

    private fun toInstant(
        date: LocalDate,
        utcHours: Double
    ): Instant {

        val seconds =
            (utcHours * 3600).roundToLong()

        return date
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .plusSeconds(seconds)
    }
}