
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import lat.palm.hifzmate.data.user.entity.MemorizationSessionEntity

@Dao
interface SessionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(
        sessions: List<MemorizationSessionEntity>
    ): List<Long>

    @Update
    suspend fun update(session: MemorizationSessionEntity)

    @Query("""
        SELECT * FROM memorization_session
        WHERE goal_id = :goalId AND status != 'SUPERSEDED'
        ORDER BY session_date, scheduled_at
    """)
    suspend fun getActiveByGoal(
        goalId: Long
    ): List<MemorizationSessionEntity>

    @Query("""
        SELECT * FROM memorization_session
        WHERE status IN (:statuses)
        ORDER BY scheduled_at
    """)
    suspend fun getByStatuses(
        statuses: List<String>
    ): List<MemorizationSessionEntity>

    @Query("""
        SELECT * FROM memorization_session
        WHERE window_end_at < :now
        AND status IN ('PENDING', 'IN_PROGRESS')
        ORDER BY window_end_at
    """)
    suspend fun getOpenPastWindow(
        now: Long
    ): List<MemorizationSessionEntity>

    @Query("""
        SELECT * FROM memorization_session
        WHERE scheduled_at >= :now
        AND status != 'SUPERSEDED'
        ORDER BY scheduled_at
        LIMIT :limit
    """)
    suspend fun getNextSessions(
        now: Long,
        limit: Int
    ): List<MemorizationSessionEntity>
}
