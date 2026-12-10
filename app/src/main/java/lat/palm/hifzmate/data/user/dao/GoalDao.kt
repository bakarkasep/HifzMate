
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

    @Query("SELECT * FROM memorization_goal WHERE id = :goalId LIMIT 1")
    suspend fun getById(goalId: Long): MemorizationGoalEntity?

    @Query("""
        SELECT * FROM memorization_goal
        WHERE user_id = :userId AND status = 'ACTIVE'
        ORDER BY id DESC LIMIT 1
    """)
    fun observeActiveGoal(userId: Long): Flow<MemorizationGoalEntity?>
}
