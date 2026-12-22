package lat.palm.hifzmate.data.user.repository

import java.time.Instant
import java.time.LocalDate
import lat.palm.hifzmate.data.user.dao.SessionDao
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.data.user.mapper.toExisting
import lat.palm.hifzmate.data.user.mapper.toMillis
import lat.palm.hifzmate.domain.model.ExistingSession
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.repository.SessionRepository

class RoomSessionRepository(
    private val sessionDao: SessionDao
) : SessionRepository {

    override suspend fun insertAll(sessions: List<MemorizationSession>): List<Long> =
        sessionDao.insertAll(sessions.map { it.toEntity() })

    override suspend fun getById(id: Long): MemorizationSession? =
        sessionDao.getById(id)?.toDomain()

    /**
     * Kunci = (tanggal sesi, id jadwal). Bila satu kunci punya beberapa baris, yang dipilih
     * adalah baris bukan-SUPERSEDED dengan id terbesar; bila semuanya SUPERSEDED, yang id terbesar.
     */
    override suspend fun existingByKey(
        goalId: Long
    ): Map<Pair<LocalDate, Long>, ExistingSession> =
        sessionDao.getAllByGoal(goalId)
            .sortedWith(
                compareBy({ it.status != SessionStatus.SUPERSEDED.name }, { it.id })
            )
            .associate { row ->
                Pair(LocalDate.parse(row.sessionDate), row.scheduleId) to row.toExisting()
            }

    override suspend fun supersedeFuture(goalId: Long, now: Instant) =
        sessionDao.supersedeFuture(goalId, now.toMillis())

    override suspend fun getOpenPastWindow(now: Instant): List<MemorizationSession> =
        sessionDao.getOpenPastWindow(now.toMillis()).map { it.toDomain() }

    override suspend fun getNextSessions(now: Instant, limit: Int): List<MemorizationSession> =
        sessionDao.getNextSessions(now.toMillis(), limit).map { it.toDomain() }

    override suspend fun updateStatus(sessionId: Long, status: SessionStatus, now: Instant) =
        sessionDao.updateStatus(sessionId, status.name, now.toMillis())
}
