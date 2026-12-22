package lat.palm.hifzmate.domain.model

import java.time.Instant
import java.time.LocalDate

data class SessionSlot(
    val date: LocalDate,
    val scheduleId: Long,
    val scheduleLabel: String,
    val scheduledAt: Instant,
    val windowEndAt: Instant,
    val existing: ExistingSession?
)