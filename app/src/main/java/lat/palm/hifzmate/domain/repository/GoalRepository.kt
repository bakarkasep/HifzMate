package lat.palm.hifzmate.domain.repository

import java.time.Instant
import lat.palm.hifzmate.domain.model.MemorizationGoal

interface GoalRepository {

    /** Target aktif terbaru (untuk fitur yang hanya butuh satu target, mis. Murajaah). */
    suspend fun getActive(): MemorizationGoal?

    /** Seluruh target aktif, urut dari yang paling lama dibuat. */
    suspend fun getAllActive(): List<MemorizationGoal> =
        listOfNotNull(getActive())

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