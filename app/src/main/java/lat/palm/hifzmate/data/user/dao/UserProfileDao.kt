
package lat.palm.hifzmate.data.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import lat.palm.hifzmate.data.user.entity.UserProfileEntity

@Dao
interface UserProfileDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(profile: UserProfileEntity): Long

    @Update
    suspend fun update(profile: UserProfileEntity)

    // Mengambil profil pengguna yang tersimpan.
    // Untuk versi awal, aplikasi menggunakan satu profil.
    @Query("""
        SELECT * FROM user_profile
        ORDER BY id ASC
        LIMIT 1
    """)
    suspend fun getProfile(): UserProfileEntity?
}
