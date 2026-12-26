package lat.palm.hifzmate.data.user.repository

import java.time.Instant
import java.time.LocalDate
import lat.palm.hifzmate.data.user.dao.RevisionDao
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.data.user.mapper.toMillis
import lat.palm.hifzmate.domain.model.RevisionItem
import lat.palm.hifzmate.domain.repository.RevisionRepository

class RoomRevisionRepository(
    private val dao: RevisionDao
) : RevisionRepository {

    override suspend fun insertAll(items: List<RevisionItem>): List<Long> =
        dao.insertAll(items.map { it.toEntity() })

    override suspend fun getById(id: Long): RevisionItem? = dao.getById(id)?.toDomain()

    override suspend fun getPending(userId: Long): List<RevisionItem> =
        dao.getPending(userId).map { it.toDomain() }

    override suspend fun getByDate(userId: Long, date: LocalDate): List<RevisionItem> =
        dao.getByDate(userId, date.toString()).map { it.toDomain() }

    override suspend fun getDone(userId: Long, limit: Int): List<RevisionItem> =
        dao.getDone(userId, limit).map { it.toDomain() }

    override suspend fun markDone(id: Long, at: Instant) = dao.markDone(id, at.toMillis())
}
