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

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(
        revisions: List<RevisionScheduleEntity>
    ): List<Long>

    @Query("SELECT * FROM revision_schedule WHERE id = :id")
    suspend fun getById(id: Long): RevisionScheduleEntity?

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
        SELECT * FROM revision_schedule
        WHERE user_id = :userId AND status = 'PENDING'
        ORDER BY scheduled_date, stage, id
    """)
    suspend fun getPending(userId: Long): List<RevisionScheduleEntity>

    @Query("""
        SELECT * FROM revision_schedule
        WHERE user_id = :userId AND status = 'DONE'
        ORDER BY completed_at DESC, id DESC
        LIMIT :limit
    """)
    suspend fun getDone(userId: Long, limit: Int): List<RevisionScheduleEntity>

    @Query("""
        UPDATE revision_schedule
        SET status = 'DONE', completed_at = :now
        WHERE id = :id
    """)
    suspend fun markDone(
        id: Long,
        now: Long
    )
}
