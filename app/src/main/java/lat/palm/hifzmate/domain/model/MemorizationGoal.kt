package lat.palm.hifzmate.domain.model

import java.time.Instant
import java.time.LocalDate

data class MemorizationGoal(
    val id: Long,
    val userId: Long,
    val previousGoalId: Long?,
    val title: String,
    val startJuz: Int,
    val endJuz: Int,
    val startAyahId: Int,
    val endAyahId: Int,
    val startDate: LocalDate,
    val deadlineDate: LocalDate,
    val totalAyah: Int,
    val totalWeight: Double,
    val capacityPerSession: Double?,
    val status: GoalStatus,
    val calcVersion: Int,
    val isUnrealistic: Boolean,
    val reminderConfigured: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
    val completedAt: Instant?
)