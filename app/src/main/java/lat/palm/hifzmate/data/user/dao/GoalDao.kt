
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import lat.palm.hifzmate.data.user.entity.MemorizationGoalEntity

@Dao
interface GoalDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(goal: MemorizationGoalEntity): Long

    @Update
    suspend fun update(goal: MemorizationGoalEntity)

    @Query("""
        SELECT * FROM memorization_goal
        WHERE user_id = :userId AND status = 'ACTIVE'
        ORDER BY id DESC LIMIT 1
    """)
    suspend fun getActiveGoal(userId: Long): MemorizationGoalEntity?

    @Query("""
        SELECT * FROM memorization_goal
        WHERE user_id = :userId AND status = 'ACTIVE'
        ORDER BY id ASC
    """)
    suspend fun getActiveGoals(userId: Long): List<MemorizationGoalEntity>

    @Query("SELECT * FROM memorization_goal WHERE id = :goalId LIMIT 1")
    suspend fun getById(goalId: Long): MemorizationGoalEntity?

    @Query("""
        SELECT * FROM memorization_goal
        WHERE user_id = :userId AND status = 'ACTIVE'
        ORDER BY id DESC LIMIT 1
    """)
    fun observeActiveGoal(userId: Long): Flow<MemorizationGoalEntity?>

    @Query("""
        UPDATE memorization_goal
        SET status = 'ARCHIVED', updated_at = :now
        WHERE id = :goalId
    """)
    suspend fun archive(goalId: Long, now: Long)

    @Query("""
        UPDATE memorization_goal
        SET calc_version = :calcVersion, is_unrealistic = :isUnrealistic, updated_at = :now
        WHERE id = :goalId
    """)
    suspend fun updateCalc(goalId: Long, calcVersion: Int, isUnrealistic: Int, now: Long)

    @Query("""
        UPDATE memorization_goal
        SET status = 'COMPLETED', completed_at = :now, updated_at = :now
        WHERE id = :goalId
    """)
    suspend fun markCompleted(goalId: Long, now: Long)

    @Query("""
        UPDATE memorization_goal
        SET reminder_configured = 1, updated_at = :now
        WHERE id = :goalId
    """)
    suspend fun markReminderConfigured(goalId: Long, now: Long)
}
