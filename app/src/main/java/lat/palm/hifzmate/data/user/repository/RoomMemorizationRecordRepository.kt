package lat.palm.hifzmate.data.user.repository

import lat.palm.hifzmate.data.user.dao.RecordDao
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.domain.model.MemorizationRecord
import lat.palm.hifzmate.domain.repository.MemorizationRecordRepository

class RoomMemorizationRecordRepository(
    private val dao: RecordDao
) : MemorizationRecordRepository {

    override suspend fun getBySession(sessionId: Long): MemorizationRecord? =
        dao.getBySession(sessionId)?.toDomain()

    override suspend fun insert(record: MemorizationRecord): Long = dao.insert(record.toEntity())

    override suspend fun update(record: MemorizationRecord) = dao.update(record.toEntity())
}
