package lat.palm.hifzmate.domain.model

import java.time.Instant

sealed interface GoalPlanResult {

    data class Ready(
        val range: RangeResult.Valid,
        val ayahs: List<QuranAyah>,
        val remaining: List<Verse>,
        val skippedAyahIds: List<Int>,
        val schedules: List<ReminderSchedule>,
        val availableSlotCount: Int,
        val plan: Plan.Scheduled,
        val calculatedAt: Instant
    ) : GoalPlanResult {

        val remainingAyahCount: Int
            get() = remaining.size

        val remainingWeight: Double
            get() = remaining.sumOf { it.weight }

        val sessionCount: Int
            get() = plan.assignments.size

        val hasWarning: Boolean
            get() = plan.hasWarning
    }

    data class Rejected(
        val code: CreateGoalError,
        val skippedAyahIds: List<Int> = emptyList()
    ) : GoalPlanResult

    data class ScheduleRejected(
        val code: ScheduleError
    ) : GoalPlanResult

    data class UnsupportedPrayerMethod(
        val key: String
    ) : GoalPlanResult

    object InvalidCapacity : GoalPlanResult
}