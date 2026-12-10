
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import lat.palm.hifzmate.data.user.entity.RevisionScheduleEntity

@Dao
interface RevisionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(
        revision: RevisionScheduleEntity
    ): Long

    @Query("""
        SELECT * FROM revision_schedule
        WHERE user_id = :userId
        AND scheduled_date = :date
        ORDER BY stage, id
    """)
    suspend fun getByDate(
        userId: Long,
        date: String
    ): List<RevisionScheduleEntity>

    @Query("""
        UPDATE revision_schedule
        SET status = 'DONE', completed_at = :now
        WHERE id = :id
    """)
    suspend fun markDone(
        id: Long,
        now: Long
    )

    @Query("""
        UPDATE revision_schedule
        SET status = 'SKIPPED'
        WHERE id = :id
    """)
    suspend fun markSkipped(id: Long)
}
