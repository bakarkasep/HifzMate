
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "memorized_ayah",
    foreignKeys = [
        ForeignKey(
            entity = UserProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = MemorizationGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = MemorizationRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["record_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(
            value = ["user_id", "ayah_id"],
            unique = true
        ),
        Index(value = ["goal_id"]),
        Index(value = ["record_id"])
    ]
)
data class MemorizedAyahEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "user_id")
    val userId: Long,

    @ColumnInfo(name = "ayah_id")
    val ayahId: Int,

    @ColumnInfo(name = "goal_id")
    val goalId: Long,

    @ColumnInfo(name = "record_id")
    val recordId: Long,

    val status: String,

    @ColumnInfo(name = "mastered_at")
    val masteredAt: Long,

    @ColumnInfo(name = "revoked_at")
    val revokedAt: Long? = null
)
