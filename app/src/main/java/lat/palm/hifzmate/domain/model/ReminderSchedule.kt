package lat.palm.hifzmate.domain.model

import java.time.Instant

data class ReminderSchedule(
    val id: Long,
    val goalId: Long,
    val label: String,
    val kind: ScheduleKind,
    val prayerKey: PrayerKey?,
    val offsetMinutes: Int,
    val timeOfDayMinutes: Int?,
    val endRule: EndRule,
    val endMinutes: Int?,
    val isEnabled: Boolean,
    val source: ScheduleSource,
    val deletedAt: Instant?
)