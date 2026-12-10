
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reminder_schedule",
    foreignKeys = [
        ForeignKey(
            entity = MemorizationGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["goal_id", "is_enabled", "deleted_at"])
    ]
)
data class ReminderScheduleEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "goal_id")
    val goalId: Long,

    val label: String,

    val kind: String,

    @ColumnInfo(name = "prayer_key")
    val prayerKey: String? = null,

    @ColumnInfo(name = "offset_minutes")
    val offsetMinutes: Int = 0,

    @ColumnInfo(name = "time_of_day_minutes")
    val timeOfDayMinutes: Int? = null,

    @ColumnInfo(name = "end_rule")
    val endRule: String,

    @ColumnInfo(name = "end_minutes")
    val endMinutes: Int? = null,

    @ColumnInfo(name = "is_enabled")
    val isEnabled: Int = 1,

    val source: String,

    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
