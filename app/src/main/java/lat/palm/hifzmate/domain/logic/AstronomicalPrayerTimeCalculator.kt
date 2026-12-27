package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.MethodParams
import lat.palm.hifzmate.domain.model.PrayerTimes

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToLong

// Sudut matahari terbenam (refraksi + jari-jari piringan matahari)
private const val SUNSET_ANGLE_DEG = 0.833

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

        val sunsetOffset = SolarMath.hourAngle(
            SUNSET_ANGLE_DEG,
            location.latitude,
            decl
        )

        require(fajrOffset.isFinite())
        require(sunsetOffset.isFinite())
        require(ishaOffset.isFinite())

        val correction =
            method.ihtiyathMinutes / 60.0

        val fajrUtc =
            dhuhrUtc - fajrOffset + correction +
                    method.fajrCorrectionMinutes / 60.0

        val correctedDhuhrUtc =
            dhuhrUtc + correction +
                    method.dhuhrCorrectionMinutes / 60.0

        val ishaUtc =
            dhuhrUtc + ishaOffset + correction +
                    method.ishaCorrectionMinutes / 60.0

        val maghribUtc =
            dhuhrUtc + sunsetOffset + correction +
                    method.maghribCorrectionMinutes / 60.0

        return PrayerTimes(
            fajr = toInstant(date, fajrUtc),
            dhuhr = toInstant(date, correctedDhuhrUtc),
            isha = toInstant(date, ishaUtc),
            maghrib = toInstant(date, maghribUtc)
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