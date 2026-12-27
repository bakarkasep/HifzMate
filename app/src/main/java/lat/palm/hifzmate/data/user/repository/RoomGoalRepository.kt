package lat.palm.hifzmate.data.user.repository

import java.time.Instant
import lat.palm.hifzmate.data.user.dao.GoalDao
import lat.palm.hifzmate.data.user.dao.UserProfileDao
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.data.user.mapper.toInt
import lat.palm.hifzmate.data.user.mapper.toMillis
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.repository.GoalRepository

class RoomGoalRepository(
    private val goalDao: GoalDao,
    private val userProfileDao: UserProfileDao
) : GoalRepository {

    /** Aplikasi memakai satu profil. Bila profil belum ada, belum ada target aktif. */
    override suspend fun getActive(): MemorizationGoal? {
        val profile = userProfileDao.getProfile() ?: return null
        return goalDao.getActiveGoal(profile.id)?.toDomain()
    }

    override suspend fun getAllActive(): List<MemorizationGoal> {
        val profile = userProfileDao.getProfile() ?: return emptyList()
        return goalDao.getActiveGoals(profile.id).map { it.toDomain() }
    }

    override suspend fun getById(id: Long): MemorizationGoal? =
        goalDao.getById(id)?.toDomain()

    override suspend fun insert(goal: MemorizationGoal): Long =
        goalDao.insert(goal.toEntity())

    override suspend fun archive(goalId: Long, now: Instant) =
        goalDao.archive(goalId, now.toMillis())

    override suspend fun updateCalc(
        goalId: Long,
        calcVersion: Int,
        isUnrealistic: Boolean,
        now: Instant
    ) = goalDao.updateCalc(goalId, calcVersion, isUnrealistic.toInt(), now.toMillis())

    override suspend fun markCompleted(goalId: Long, now: Instant) =
        goalDao.markCompleted(goalId, now.toMillis())
}
