
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "display_name")
    val displayName: String? = null,

    @ColumnInfo(name = "city_name")
    val cityName: String? = null,

    val latitude: Double? = null,

    val longitude: Double? = null,

    @ColumnInfo(name = "timezone_id")
    val timezoneId: String? = null,

    @ColumnInfo(name = "prayer_method")
    val prayerMethod: String = "KEMENAG",

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
