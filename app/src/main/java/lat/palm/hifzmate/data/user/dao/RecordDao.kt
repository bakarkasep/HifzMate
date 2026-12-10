
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import lat.palm.hifzmate.data.user.entity.MemorizationRecordEntity

@Dao
interface RecordDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: MemorizationRecordEntity): Long

    @Update
    suspend fun update(record: MemorizationRecordEntity)

    @Query("""
        SELECT * FROM memorization_record
        WHERE session_id = :sessionId
        LIMIT 1
    """)
    suspend fun getBySession(
        sessionId: Long
    ): MemorizationRecordEntity?
}
