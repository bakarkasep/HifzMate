package lat.palm.hifzmate.domain.repository

import java.time.Instant
import java.time.LocalDate
import lat.palm.hifzmate.domain.model.ExistingSession
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SessionStatus

interface SessionRepository {

    suspend fun insertAll(
        sessions: List<MemorizationSession>
    ): List<Long>

    suspend fun getById(
        id: Long
    ): MemorizationSession?

    suspend fun existingByKey(
        goalId: Long
    ): Map<Pair<LocalDate, Long>, ExistingSession>

    suspend fun supersedeFuture(
        goalId: Long,
        now: Instant
    )

    suspend fun getOpenPastWindow(
        now: Instant
    ): List<MemorizationSession>

    suspend fun getNextSessions(
        now: Instant,
        limit: Int
    ): List<MemorizationSession>

    suspend fun updateStatus(
        sessionId: Long,
        status: SessionStatus,
        now: Instant
    )
}