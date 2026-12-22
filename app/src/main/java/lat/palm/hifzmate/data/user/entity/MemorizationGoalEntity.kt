
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "memorization_goal",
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
            childColumns = ["previous_goal_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("user_id"),
        Index("previous_goal_id"),
        Index(value = ["user_id", "status"])
    ]
)
data class MemorizationGoalEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "user_id")
    val userId: Long,

    @ColumnInfo(name = "previous_goal_id")
    val previousGoalId: Long? = null,

    val title: String,

    @ColumnInfo(name = "start_juz")
    val startJuz: Int,

    @ColumnInfo(name = "end_juz")
    val endJuz: Int,

    @ColumnInfo(name = "start_ayah_id")
    val startAyahId: Int,

    @ColumnInfo(name = "end_ayah_id")
    val endAyahId: Int,

    @ColumnInfo(name = "start_date")
    val startDate: String,

    @ColumnInfo(name = "deadline_date")
    val deadlineDate: String,

    @ColumnInfo(name = "total_ayah")
    val totalAyah: Int,

    @ColumnInfo(name = "total_weight")
    val totalWeight: Double,

    @ColumnInfo(name = "capacity_per_session")
    val capacityPerSession: Double? = null,

    val status: String,

    @ColumnInfo(name = "calc_version")
    val calcVersion: Int = 1,

    @ColumnInfo(name = "is_unrealistic")
    val isUnrealistic: Int = 0,

    @ColumnInfo(name = "reminder_configured")
    val reminderConfigured: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null
)
