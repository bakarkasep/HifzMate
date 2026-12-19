package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation

import java.time.LocalDate
import java.time.ZoneId

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTimeCalculatorTest {

    private val calculator =
        AstronomicalPrayerTimeCalculator()

    private val location = GeoLocation(
        latitude = -6.9175,
        longitude = 107.6191,
        zoneId = ZoneId.of("Asia/Jakarta"),
        cityName = "Bandung"
    )

    private val date = LocalDate.of(
        2026, 12, 15
    )

    @Test
    fun prayerTimesAreChronological() {

        val result = calculator.calculate(
            date,
            location,
            PrayerMethods.KEMENAG
        )

        assertTrue(
            result.fajr.isBefore(result.dhuhr)
        )

        assertTrue(
            result.dhuhr.isBefore(result.isha)
        )
    }

    @Test
    fun prayerTimesHaveReasonableHours() {

        val result = calculator.calculate(
            date,
            location,
            PrayerMethods.KEMENAG
        )

        val fajr = result.fajr
            .atZone(location.zoneId)

        val dhuhr = result.dhuhr
            .atZone(location.zoneId)

        val isha = result.isha
            .atZone(location.zoneId)

        assertTrue(fajr.hour in 3..6)
        assertTrue(dhuhr.hour in 11..13)
        assertTrue(isha.hour in 18..21)
    }

    @Test
    fun prayerTimesUseCorrectLocalDate() {

        val result = calculator.calculate(
            date,
            location,
            PrayerMethods.KEMENAG
        )

        assertEquals(
            date,
            result.fajr
                .atZone(location.zoneId)
                .toLocalDate()
        )

        assertEquals(
            date,
            result.dhuhr
                .atZone(location.zoneId)
                .toLocalDate()
        )

        assertEquals(
            date,
            result.isha
                .atZone(location.zoneId)
                .toLocalDate()
        )
    }

    @Test
    fun calculationIsDeterministic() {

        val first = calculator.calculate(
            date,
            location,
            PrayerMethods.KEMENAG
        )

        val second = calculator.calculate(
            date,
            location,
            PrayerMethods.KEMENAG
        )

        assertEquals(first, second)
    }

    @Test
    fun ihtiyathAddsTwoMinutes() {

        val withoutCorrection =
            PrayerMethods.KEMENAG.copy(
                ihtiyathMinutes = 0
            )

        val first = calculator.calculate(
            date,
            location,
            withoutCorrection
        )

        val second = calculator.calculate(
            date,
            location,
            PrayerMethods.KEMENAG
        )

        assertEquals(
            first.fajr.plusSeconds(120),
            second.fajr
        )

        assertEquals(
            first.dhuhr.plusSeconds(120),
            second.dhuhr
        )

        assertEquals(
            first.isha.plusSeconds(120),
            second.isha
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectInvalidLatitude() {

        calculator.calculate(
            date,
            location.copy(latitude = 100.0),
            PrayerMethods.KEMENAG
        )
    }
}