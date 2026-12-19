package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.*

import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotBuilderTest {

    private val prayer =
        FakePrayerTimeCalculator()

    private val builder =
        SlotBuilder(prayer)

    private val date =
        LocalDate.of(2026, 12, 15)

    private val location = GeoLocation(
        latitude = -6.9175,
        longitude = 107.6191,
        zoneId = ZoneId.of("Asia/Jakarta"),
        cityName = "Bandung"
    )

    private val fajrSchedule = ReminderSchedule(
        id = 1L,
        goalId = 1L,
        label = "Subuh",
        kind = ScheduleKind.PRAYER_BASED,
        prayerKey = PrayerKey.FAJR,
        offsetMinutes = 0,
        timeOfDayMinutes = null,
        endRule = EndRule.UNTIL_DHUHR,
        endMinutes = null,
        isEnabled = true,
        source = ScheduleSource.DEFAULT,
        deletedAt = null
    )

    private val ishaSchedule = ReminderSchedule(
        id = 2L,
        goalId = 1L,
        label = "Isya",
        kind = ScheduleKind.PRAYER_BASED,
        prayerKey = PrayerKey.ISHA,
        offsetMinutes = 0,
        timeOfDayMinutes = null,
        endRule = EndRule.END_OF_DAY,
        endMinutes = null,
        isEnabled = true,
        source = ScheduleSource.DEFAULT,
        deletedAt = null
    )

    private val customSchedule = ReminderSchedule(
        id = 3L,
        goalId = 1L,
        label = "Hafalan Siang",
        kind = ScheduleKind.CUSTOM_TIME,
        prayerKey = null,
        offsetMinutes = 0,
        timeOfDayMinutes = 14 * 60,
        endRule = EndRule.FIXED_MINUTES,
        endMinutes = 60,
        isEnabled = true,
        source = ScheduleSource.USER,
        deletedAt = null
    )

    private fun instantAt(
        hour: Int,
        minute: Int
    ): Instant {

        return date
            .atTime(hour, minute)
            .atZone(location.zoneId)
            .toInstant()
    }

    private fun build(
        schedules: List<ReminderSchedule>,
        deadline: LocalDate = date,
        existing: Map<Pair<LocalDate, Long>,
                ExistingSession> = emptyMap()
    ): List<SessionSlot> {

        return builder.build(
            schedules = schedules,
            existing = existing,
            startDate = date,
            deadline = deadline,
            location = location,
            method = PrayerMethods.KEMENAG
        )
    }

    @Test
    fun buildSlotsForThreeDays() {

        val slots = build(
            schedules = listOf(
                fajrSchedule,
                ishaSchedule
            ),
            deadline = date.plusDays(2)
        )

        assertEquals(6, slots.size)

        assertEquals(
            date.plusDays(2),
            slots.last().date
        )

        assertEquals(3, prayer.callCount)
    }

    @Test
    fun fajrEndsAtDhuhr() {

        val slot = build(
            listOf(fajrSchedule)
        ).single()

        assertEquals(
            instantAt(4, 30),
            slot.scheduledAt
        )

        assertEquals(
            instantAt(12, 0),
            slot.windowEndAt
        )
    }

    @Test
    fun ishaEndsAtEndOfDay() {

        val slot = build(
            listOf(ishaSchedule)
        ).single()

        assertEquals(
            instantAt(19, 30),
            slot.scheduledAt
        )

        assertEquals(
            instantAt(23, 59),
            slot.windowEndAt
        )
    }

    @Test
    fun prayerOffsetIsApplied() {

        val schedule = fajrSchedule.copy(
            offsetMinutes = 15
        )

        val slot = build(
            listOf(schedule)
        ).single()

        assertEquals(
            instantAt(4, 45),
            slot.scheduledAt
        )
    }

    @Test
    fun customScheduleUsesFixedDuration() {

        val slot = build(
            listOf(customSchedule)
        ).single()

        assertEquals(
            instantAt(14, 0),
            slot.scheduledAt
        )

        assertEquals(
            instantAt(15, 0),
            slot.windowEndAt
        )

        assertEquals(0, prayer.callCount)
    }

    @Test
    fun customScheduleIsClippedAtEndOfDay() {

        val schedule = customSchedule.copy(
            timeOfDayMinutes = 23 * 60 + 30,
            endMinutes = 60
        )

        val slot = build(
            listOf(schedule)
        ).single()

        assertEquals(
            instantAt(23, 59),
            slot.windowEndAt
        )
    }

    @Test
    fun existingSessionKeepsOriginalTimes() {

        val existingSession = ExistingSession(
            id = 100L,
            status = SessionStatus.NOTIFIED,
            createdAt = instantAt(3, 0),
            scheduledAt = instantAt(4, 0),
            windowEndAt = instantAt(11, 30)
        )

        val slot = build(
            schedules = listOf(fajrSchedule),
            existing = mapOf(
                (date to fajrSchedule.id)
                        to existingSession
            )
        ).single()

        assertEquals(
            existingSession.scheduledAt,
            slot.scheduledAt
        )

        assertEquals(
            existingSession.windowEndAt,
            slot.windowEndAt
        )

        assertEquals(
            existingSession,
            slot.existing
        )
    }

    @Test
    fun disabledSchedulesAreIgnored() {

        val schedule = fajrSchedule.copy(
            isEnabled = false
        )

        val slots = build(
            listOf(schedule)
        )

        assertTrue(slots.isEmpty())
    }

    @Test
    fun deletedSchedulesAreIgnored() {

        val schedule = fajrSchedule.copy(
            deletedAt = instantAt(3, 0)
        )

        val slots = build(
            listOf(schedule)
        )

        assertTrue(slots.isEmpty())
    }

    @Test
    fun emptySchedulesProduceNoSlots() {

        val slots = build(
            emptyList()
        )

        assertTrue(slots.isEmpty())

        assertEquals(0, prayer.callCount)
    }
}