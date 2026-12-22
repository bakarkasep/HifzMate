package lat.palm.hifzmate.domain.model

import java.time.Instant

data class ExistingSession(
    val id: Long,
    val status: SessionStatus,
    val createdAt: Instant,
    val scheduledAt: Instant,
    val windowEndAt: Instant
)