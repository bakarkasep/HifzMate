
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import lat.palm.hifzmate.data.user.entity.MemorizedAyahEntity

@Dao
interface MemorizedAyahDao {

    @Query("""
        SELECT * FROM memorized_ayah
        WHERE record_id = :recordId
        ORDER BY ayah_id
    """)
    suspend fun getByRecord(
        recordId: Long
    ): List<MemorizedAyahEntity>

    @Query("""
        SELECT * FROM memorized_ayah
        WHERE user_id = :userId
        AND ayah_id IN (:ayahIds)
        ORDER BY ayah_id
    """)
    suspend fun getByAyahIds(
        userId: Long,
        ayahIds: List<Int>
    ): List<MemorizedAyahEntity>

    /**
     * Hati-hati: @Upsert mengenali konflik lewat primary key, bukan indeks unik (user_id, ayah_id).
     * Untuk penulisan dari use case, pakai [insertAll] dan [updateAll] (lihat RoomMemorizedAyahRepository).
     */
    @Upsert
    suspend fun upsertAll(
        rows: List<MemorizedAyahEntity>
    )

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(rows: List<MemorizedAyahEntity>)

    @Update
    suspend fun updateAll(rows: List<MemorizedAyahEntity>)

    @Query("""
        SELECT COUNT(*) FROM memorized_ayah
        WHERE user_id = :userId
        AND ayah_id BETWEEN :startId AND :endId
        AND status = 'MASTERED'
    """)
    suspend fun countMasteredInRange(
        userId: Long,
        startId: Int,
        endId: Int
    ): Int

    @Query("""
        SELECT ayah_id FROM memorized_ayah
        WHERE user_id = :userId
        AND ayah_id BETWEEN :startId AND :endId
        AND status = 'MASTERED'
        ORDER BY ayah_id
    """)
    suspend fun getMasteredIdsInRange(
        userId: Long,
        startId: Int,
        endId: Int
    ): List<Int>
}
