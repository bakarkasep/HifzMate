package lat.palm.hifzmate.domain.repository

import java.time.Instant
import lat.palm.hifzmate.domain.model.MemorizationGoal

interface GoalRepository {

    suspend fun getActive(): MemorizationGoal?

    suspend fun getById(id: Long): MemorizationGoal?

    suspend fun insert(goal: MemorizationGoal): Long

    suspend fun archive(
        goalId: Long,
        now: Instant
    )

    suspend fun updateCalc(
        goalId: Long,
        calcVersion: Int,
        isUnrealistic: Boolean,
        now: Instant
    )

    suspend fun markCompleted(
        goalId: Long,
        now: Instant
    )
}