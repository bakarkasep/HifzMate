
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import lat.palm.hifzmate.data.user.entity.ReminderScheduleEntity

@Dao
interface ReminderScheduleDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: ReminderScheduleEntity): Long

    @Update
    suspend fun update(row: ReminderScheduleEntity)

    @Query("""
        SELECT * FROM reminder_schedule
        WHERE goal_id = :goalId AND deleted_at IS NULL
        ORDER BY id
    """)
    suspend fun getAllByGoal(goalId: Long): List<ReminderScheduleEntity>

    @Query("""
        SELECT * FROM reminder_schedule
        WHERE goal_id = :goalId
        AND deleted_at IS NULL AND is_enabled = 1
        ORDER BY id
    """)
    suspend fun getEnabledByGoal(goalId: Long): List<ReminderScheduleEntity>

    @Query("""
        SELECT * FROM reminder_schedule
        WHERE goal_id = :goalId AND deleted_at IS NULL
        ORDER BY id
    """)
    fun observeByGoal(goalId: Long): Flow<List<ReminderScheduleEntity>>

    @Query("""
        UPDATE reminder_schedule
        SET deleted_at = :now, is_enabled = 0, updated_at = :now
        WHERE id = :id
    """)
    suspend fun softDelete(id: Long, now: Long)

    @Query("""
        SELECT COUNT(*) FROM reminder_schedule
        WHERE goal_id = :goalId
        AND deleted_at IS NULL AND is_enabled = 1
    """)
    suspend fun countEnabled(goalId: Long): Int

    // Semua baris target, termasuk yang sudah di-soft-delete.
    @Query("SELECT COUNT(*) FROM reminder_schedule WHERE goal_id = :goalId")
    suspend fun countAllIncludingDeleted(goalId: Long): Int

    @Query("""
        SELECT * FROM reminder_schedule
        WHERE goal_id = :goalId AND source = 'DEFAULT'
        ORDER BY id
    """)
    suspend fun getDefaultsIncludingDeleted(goalId: Long): List<ReminderScheduleEntity>
}
