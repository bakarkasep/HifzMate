package lat.palm.hifzmate.domain.repository

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import lat.palm.hifzmate.domain.model.ReminderSchedule

interface ReminderScheduleRepository {

    fun observeByGoal(
        goalId: Long
    ): Flow<List<ReminderSchedule>>

    suspend fun getAll(
        goalId: Long
    ): List<ReminderSchedule>

    suspend fun getEnabled(
        goalId: Long
    ): List<ReminderSchedule>

    suspend fun countEnabled(goalId: Long): Int

    suspend fun insert(schedule: ReminderSchedule): Long

    suspend fun update(schedule: ReminderSchedule)

    suspend fun softDelete(
        scheduleId: Long,
        now: Instant
    )

    suspend fun ensureDefaults(goalId: Long)

    suspend fun restoreDefaults(goalId: Long)

    suspend fun markConfigured(goalId: Long)

    suspend fun copyActiveSchedules(
        fromGoalId: Long,
        toGoalId: Long
    )
}