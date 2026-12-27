package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.MethodParams
import lat.palm.hifzmate.domain.model.Outcome
import lat.palm.hifzmate.domain.model.PrayerTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MaghribAndFreeHourTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private val day = LocalDate.of(2026, 1, 5)

    private val location = GeoLocation(
        latitude = -6.9175,
        longitude = 107.6191,
        zoneId = zone,
        cityName = "Bandung"
    )

    private val fakePrayer = object : PrayerTimeCalculator {

        override fun calculate(
            date: LocalDate,
            location: GeoLocation,
            method: MethodParams
        ) = PrayerTimes(
            fajr = date.atTime(4, 30).atZone(zone).toInstant(),
            dhuhr = date.atTime(12, 0).atZone(zone).toInstant(),
            isha = date.atTime(19, 30).atZone(zone).toInstant(),
            maghrib = date.atTime(18, 0).atZone(zone).toInstant()
        )
    }

    @Test
    fun maghribWindowIsNinetyMinutes() {
        val slots = SlotBuilder(fakePrayer).build(
            schedules = listOf(TargetSchedules.maghrib().copy(id = 1L)),
            existing = emptyMap(),
            startDate = day,
            deadline = day,
            location = location,
            method = PrayerMethods.KEMENAG
        )

        val slot = slots.single()

        assertEquals(
            day.atTime(18, 0).atZone(zone).toInstant(),
            slot.scheduledAt
        )
        assertEquals(
            day.atTime(19, 30).atZone(zone).toInstant(),
            slot.windowEndAt
        )
    }

    @Test
    fun freeHourNeedsNoLocationAndLastsSixtyMinutes() {
        val slots = SlotBuilder(fakePrayer).build(
            schedules = listOf(TargetSchedules.freeHour(480).copy(id = 1L)),
            existing = emptyMap(),
            startDate = day,
            deadline = day.plusDays(1),
            location = null,
            method = null,
            zone = zone
        )

        assertEquals(2, slots.size)
        assertEquals(
            day.atTime(8, 0).atZone(zone).toInstant(),
            slots[0].scheduledAt
        )
        assertEquals(
            day.atTime(9, 0).atZone(zone).toInstant(),
            slots[0].windowEndAt
        )
    }

    @Test
    fun prayerScheduleWithoutLocationIsRejected() {
        try {
            SlotBuilder(fakePrayer).build(
                schedules = listOf(TargetSchedules.subuh().copy(id = 1L)),
                existing = emptyMap(),
                startDate = day,
                deadline = day,
                location = null,
                method = null
            )
            fail("Seharusnya gagal tanpa lokasi")
        } catch (e: IllegalArgumentException) {
            // diharapkan
        }
    }

    @Test
    fun astronomicalMaghribIsAtSunset() {
        val t = AstronomicalPrayerTimeCalculator()
            .calculate(day, location, PrayerMethods.KEMENAG)

        val maghrib = t.maghrib!!

        assertTrue(maghrib.isAfter(t.dhuhr))
        assertTrue(maghrib.isBefore(t.isha))
        assertTrue(maghrib.atZone(zone).hour in 17..18)
    }

    @Test
    fun factorySchedulesPassValidation() {
        val all = listOf(
            TargetSchedules.subuh(),
            TargetSchedules.maghrib(),
            TargetSchedules.freeHour(1230)
        )

        for (s in all) {
            assertEquals(
                Outcome.Success,
                ScheduleValidator.validate(s, emptyList())
            )
        }

        assertEquals("Jam 20:30", all[2].label)
        assertEquals(60, all[2].endMinutes)
        assertEquals(90, all[1].endMinutes)
    }

    @Test
    fun needsLocationOnlyForPrayerSchedules() {
        assertTrue(
            TargetSchedules.needsLocation(
                listOf(TargetSchedules.freeHour(480), TargetSchedules.maghrib())
            )
        )
        assertFalse(
            TargetSchedules.needsLocation(
                listOf(TargetSchedules.freeHour(480))
            )
        )
        assertFalse(
            TargetSchedules.needsLocation(
                listOf(TargetSchedules.subuh().copy(isEnabled = false))
            )
        )
    }
}
