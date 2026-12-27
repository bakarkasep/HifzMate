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

        /** Rata-rata beban per sesi (halaman); 0,0 bila halaman tidak diketahui. */
        val averagePagesPerSession: Double
            get() = plan.assignments
                .map { it.second.estimatedPages }
                .let { if (it.isEmpty()) 0.0 else it.average() }

        /** Beban sesi terberat (halaman); 0,0 bila halaman tidak diketahui. */
        val maxPagesPerSession: Double
            get() = plan.assignments
                .maxOfOrNull { it.second.estimatedPages } ?: 0.0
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