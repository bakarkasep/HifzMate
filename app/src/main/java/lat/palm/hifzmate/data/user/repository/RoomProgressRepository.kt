package lat.palm.hifzmate.data.user.repository

import lat.palm.hifzmate.data.user.dao.ProgressHistoryDao
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.domain.model.ProgressEvent
import lat.palm.hifzmate.domain.repository.ProgressRepository

class RoomProgressRepository(
    private val dao: ProgressHistoryDao
) : ProgressRepository {

    override suspend fun append(event: ProgressEvent): Long = dao.insert(event.toEntity())

    override suspend fun getByGoal(goalId: Long): List<ProgressEvent> =
        dao.getByGoal(goalId).map { it.toDomain() }
}
