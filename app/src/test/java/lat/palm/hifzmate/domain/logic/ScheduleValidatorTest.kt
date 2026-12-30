package lat.palm.hifzmate.domain.logic

import java.time.Instant

import lat.palm.hifzmate.domain.model.*

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleValidatorTest {

    private fun schedule(
        id: Long = 1L,
        goalId: Long = 1L,
        label: String = "Hafalan",
        kind: ScheduleKind = ScheduleKind.CUSTOM_TIME,
        prayerKey: PrayerKey? = null,
        offsetMinutes: Int = 0,
        time: Int? = 480,
        duration: Int? = 30,
        enabled: Boolean = true
    ): ReminderSchedule {

        return ReminderSchedule(
            id = id,
            goalId = goalId,
            label = label,
            kind = kind,
            prayerKey = prayerKey,
            offsetMinutes = offsetMinutes,
            timeOfDayMinutes = time,
            endRule = EndRule.FIXED_MINUTES,
            endMinutes = duration,
            isEnabled = enabled,
            source = ScheduleSource.USER,
            deletedAt = null
        )
    }

    @Test
    fun validScheduleIsAccepted() {

        val result = ScheduleValidator.validate(
            schedule(),
            emptyList()
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun rejectEmptyLabel() {

        val result = ScheduleValidator.validate(
            schedule(label = ""),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.EMPTY_LABEL),
            result
        )
    }

    @Test
    fun rejectBlankLabel() {

        val result = ScheduleValidator.validate(
            schedule(label = "   "),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.EMPTY_LABEL),
            result
        )
    }

    @Test
    fun rejectNegativeTime() {

        val result = ScheduleValidator.validate(
            schedule(time = -1),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.INVALID_TIME),
            result
        )
    }

    @Test
    fun rejectTimeAboveLimit() {

        val result = ScheduleValidator.validate(
            schedule(time = 1440),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.INVALID_TIME),
            result
        )
    }

    @Test
    fun rejectMissingTime() {

        val result = ScheduleValidator.validate(
            schedule(time = null),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.INVALID_TIME),
            result
        )
    }

    @Test
    fun acceptMidnight() {

        val result = ScheduleValidator.validate(
            schedule(time = 0),
            emptyList()
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun acceptLastMinuteOfDay() {

        val result = ScheduleValidator.validate(
            schedule(time = 1439),
            emptyList()
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun rejectMissingDuration() {

        val result = ScheduleValidator.validate(
            schedule(duration = null),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.INVALID_DURATION),
            result
        )
    }

    @Test
    fun rejectZeroDuration() {

        val result = ScheduleValidator.validate(
            schedule(duration = 0),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.INVALID_DURATION),
            result
        )
    }

    @Test
    fun rejectDurationOutsideConfiguredRange() {

        val result = ScheduleValidator.validate(
            candidate = schedule(duration = 121),
            existingSchedules = emptyList(),
            durationRange = 5..120
        )

        assertEquals(
            Outcome.Failure(ScheduleError.INVALID_DURATION),
            result
        )
    }

    @Test
    fun acceptFifthActiveSchedule() {

        val existing = (1..4).map {

            schedule(
                id = it.toLong(),
                time = it * 60
            )
        }

        val result = ScheduleValidator.validate(
            schedule(id = 5L, time = 300),
            existing
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun rejectEighthActiveSchedule() {

        val existing = (1..7).map {

            schedule(
                id = it.toLong(),
                time = it * 60
            )
        }

        val result = ScheduleValidator.validate(
            schedule(id = 8L, time = 480),
            existing
        )

        assertEquals(
            Outcome.Failure(
                ScheduleError.MAX_ACTIVE_REACHED
            ),
            result
        )
    }

    @Test
    fun rejectDuplicateCustomSchedule() {

        val existing = listOf(
            schedule(id = 1L, time = 480)
        )

        val result = ScheduleValidator.validate(
            schedule(id = 2L, time = 480),
            existing
        )

        assertEquals(
            Outcome.Failure(
                ScheduleError.DUPLICATE_SCHEDULE
            ),
            result
        )
    }

    @Test
    fun rejectDuplicatePrayerSchedule() {

        val first = schedule(
            id = 1L,
            kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR,
            time = null
        )

        val second = first.copy(id = 2L)

        val result = ScheduleValidator.validate(
            second,
            listOf(first)
        )

        assertEquals(
            Outcome.Failure(
                ScheduleError.DUPLICATE_SCHEDULE
            ),
            result
        )
    }

    @Test
    fun acceptDifferentPrayerOffsets() {

        val first = schedule(
            id = 1L,
            kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR,
            time = null,
            offsetMinutes = 0
        )

        val second = first.copy(
            id = 2L,
            offsetMinutes = 15
        )

        val result = ScheduleValidator.validate(
            second,
            listOf(first)
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun editingDoesNotDuplicateItself() {

        val original = schedule(id = 1L)

        val result = ScheduleValidator.validate(
            candidate = original.copy(label = "Label baru"),
            existingSchedules = listOf(original),
            editingScheduleId = original.id
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun disabledSchedulesAreIgnored() {

        val existing = listOf(
            schedule(id = 1L, enabled = false)
        )

        val result = ScheduleValidator.validate(
            schedule(id = 2L),
            existing
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun deletedSchedulesAreIgnored() {

        val deleted = schedule(id = 1L).copy(
            deletedAt = Instant.EPOCH
        )

        val result = ScheduleValidator.validate(
            schedule(id = 2L),
            listOf(deleted)
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun schedulesFromOtherGoalsAreIgnored() {

        val existing = listOf(
            schedule(id = 1L, goalId = 2L)
        )

        val result = ScheduleValidator.validate(
            schedule(id = 2L, goalId = 1L),
            existing
        )

        assertEquals(Outcome.Success, result)
    }

    @Test
    fun rejectMissingPrayerKey() {

        val result = ScheduleValidator.validate(
            schedule(
                kind = ScheduleKind.PRAYER_BASED,
                prayerKey = null,
                time = null
            ),
            emptyList()
        )

        assertEquals(
            Outcome.Failure(ScheduleError.INVALID_TIME),
            result
        )
    }

    @Test
    fun allowDisablingLastActiveSchedule() {

        val original = schedule(id = 1L)

        val result = ScheduleValidator.validate(
            candidate = original.copy(isEnabled = false),
            existingSchedules = listOf(original),
            editingScheduleId = original.id
        )

        assertEquals(Outcome.Success, result)
    }
}