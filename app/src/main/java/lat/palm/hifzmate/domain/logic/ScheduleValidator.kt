package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.EndRule
import lat.palm.hifzmate.domain.model.Outcome
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.ScheduleError
import lat.palm.hifzmate.domain.model.ScheduleKind

object ScheduleValidator {

    /** 5 waktu salat + 2 jam bebas. */
    const val MAX_ACTIVE_SCHEDULES = 7

    fun validate(
        candidate: ReminderSchedule,
        existingSchedules: List<ReminderSchedule>,
        editingScheduleId: Long? = null,
        durationRange: IntRange? = null
    ): Outcome<ScheduleError> {

        if (candidate.label.isBlank()) {
            return Outcome.Failure(
                ScheduleError.EMPTY_LABEL
            )
        }

        when (candidate.kind) {

            ScheduleKind.CUSTOM_TIME -> {

                val time = candidate.timeOfDayMinutes

                if (time == null || time !in 0..1439) {
                    return Outcome.Failure(
                        ScheduleError.INVALID_TIME
                    )
                }

                if (candidate.endRule != EndRule.FIXED_MINUTES) {
                    return Outcome.Failure(
                        ScheduleError.INVALID_DURATION
                    )
                }
            }

            ScheduleKind.PRAYER_BASED -> {

                if (candidate.prayerKey == null) {
                    return Outcome.Failure(
                        ScheduleError.INVALID_TIME
                    )
                }
            }
        }

        if (candidate.endRule == EndRule.FIXED_MINUTES) {

            val duration = candidate.endMinutes

            if (duration == null || duration <= 0) {
                return Outcome.Failure(
                    ScheduleError.INVALID_DURATION
                )
            }

            if (
                durationRange != null &&
                duration !in durationRange
            ) {
                return Outcome.Failure(
                    ScheduleError.INVALID_DURATION
                )
            }
        }

        val activeSchedules = existingSchedules.filter {
            it.goalId == candidate.goalId &&
                    it.isEnabled &&
                    it.deletedAt == null &&
                    it.id != editingScheduleId
        }

        val candidateIsActive =
            candidate.isEnabled &&
                    candidate.deletedAt == null

        if (candidateIsActive) {

            if (activeSchedules.size >= MAX_ACTIVE_SCHEDULES) {
                return Outcome.Failure(
                    ScheduleError.MAX_ACTIVE_REACHED
                )
            }

            val duplicate = activeSchedules.any {
                isDuplicate(it, candidate)
            }

            if (duplicate) {
                return Outcome.Failure(
                    ScheduleError.DUPLICATE_SCHEDULE
                )
            }
        }

        return Outcome.Success
    }

    private fun isDuplicate(
        first: ReminderSchedule,
        second: ReminderSchedule
    ): Boolean {

        if (first.kind != second.kind) {
            return false
        }

        return when (first.kind) {

            ScheduleKind.CUSTOM_TIME -> {

                first.timeOfDayMinutes ==
                        second.timeOfDayMinutes
            }

            ScheduleKind.PRAYER_BASED -> {

                first.prayerKey == second.prayerKey &&
                        first.offsetMinutes == second.offsetMinutes
            }
        }
    }
}