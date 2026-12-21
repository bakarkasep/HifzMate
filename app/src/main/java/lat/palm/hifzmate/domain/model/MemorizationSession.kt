package lat.palm.hifzmate.domain.model

import java.time.Instant
import java.time.LocalDate

data class MemorizationSession(
    val id: Long,
    val goalId: Long,
    val sessionDate: LocalDate,
    val scheduleId: Long,
    val scheduleLabel: String,
    val startAyahId: Int,
    val endAyahId: Int,
    val plannedAyahCount: Int,
    val plannedWeight: Double,
    val scheduledAt: Instant,
    val windowEndAt: Instant,
    val status: SessionStatus,
    val calcVersion: Int,
    val createdAt: Instant,
    val updatedAt: Instant
)