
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
        AND status IN ('SCHEDULED', 'NOTIFIED')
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

    @Query("SELECT * FROM memorization_session WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MemorizationSessionEntity?

    // Semua sesi target, termasuk SUPERSEDED. Dipakai existingByKey; penyaringan status
    // dilakukan oleh pemanggil (use case PP-2).
    @Query("""
        SELECT * FROM memorization_session
        WHERE goal_id = :goalId
        ORDER BY session_date, scheduled_at
    """)
    suspend fun getAllByGoal(goalId: Long): List<MemorizationSessionEntity>

    @Query("""
        UPDATE memorization_session
        SET status = :status, updated_at = :now
        WHERE id = :id
    """)
    suspend fun updateStatus(id: Long, status: String, now: Long)

    // Hanya sesi yang belum dijawab dan belum lewat waktunya. Sesi COMPLETED, PARTIAL,
    // FAILED, dan MISSED tidak disentuh.
    @Query("""
        UPDATE memorization_session
        SET status = 'SUPERSEDED', updated_at = :now
        WHERE goal_id = :goalId
        AND scheduled_at >= :now
        AND status IN ('SCHEDULED', 'NOTIFIED')
    """)
    suspend fun supersedeFuture(goalId: Long, now: Long)

    // Sesi yang masih bisa dilaporkan: belum dijawab dan jendelanya belum tutup.
    @Query("""
        SELECT COUNT(*) FROM memorization_session
        WHERE goal_id = :goalId
        AND status IN ('SCHEDULED', 'NOTIFIED')
        AND window_end_at >= :now
    """)
    suspend fun countRemaining(goalId: Long, now: Long): Int

    @Query("""
        SELECT COALESCE(SUM(planned_weight), 0.0) FROM memorization_session
        WHERE goal_id = :goalId
        AND status IN ('SCHEDULED', 'NOTIFIED')
        AND window_end_at >= :now
    """)
    suspend fun sumRemainingWeight(goalId: Long, now: Long): Double
}
