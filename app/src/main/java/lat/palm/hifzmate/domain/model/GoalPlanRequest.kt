package lat.palm.hifzmate.domain.model

import java.time.LocalDate

data class GoalPlanRequest(
    val userId: Long,
    val range: RangeResult,
    val startDate: LocalDate,
    val deadlineDate: LocalDate,
    val capacityPerSession: Double? = null,
    val schedules: List<ReminderSchedule>? = null
)