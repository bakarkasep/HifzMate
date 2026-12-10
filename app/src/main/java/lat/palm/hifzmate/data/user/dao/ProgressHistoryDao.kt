
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import lat.palm.hifzmate.data.user.entity.ProgressHistoryEntity

@Dao
interface ProgressHistoryDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(
        history: ProgressHistoryEntity
    ): Long

    @Query("""
        SELECT * FROM progress_history
        WHERE goal_id = :goalId
        ORDER BY event_at DESC, id DESC
    """)
    suspend fun getByGoal(
        goalId: Long
    ): List<ProgressHistoryEntity>
}
