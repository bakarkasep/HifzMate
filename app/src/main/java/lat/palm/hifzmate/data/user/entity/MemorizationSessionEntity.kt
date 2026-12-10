
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "memorization_session",
    foreignKeys = [
        ForeignKey(
            entity = MemorizationGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ReminderScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(
            value = [
                "goal_id",
                "session_date",
                "schedule_id",
                "status"
            ]
        ),
        Index(value = ["schedule_id"])
    ]
)
data class MemorizationSessionEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "goal_id")
    val goalId: Long,

    @ColumnInfo(name = "session_date")
    val sessionDate: String,

    @ColumnInfo(name = "schedule_id")
    val scheduleId: Long,

    @ColumnInfo(name = "schedule_label")
    val scheduleLabel: String,

    @ColumnInfo(name = "start_ayah_id")
    val startAyahId: Int,

    @ColumnInfo(name = "end_ayah_id")
    val endAyahId: Int,

    @ColumnInfo(name = "planned_ayah_count")
    val plannedAyahCount: Int,

    @ColumnInfo(name = "planned_weight")
    val plannedWeight: Double,

    @ColumnInfo(name = "scheduled_at")
    val scheduledAt: Long,

    @ColumnInfo(name = "window_end_at")
    val windowEndAt: Long,

    val status: String,

    @ColumnInfo(name = "calc_version")
    val calcVersion: Int,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
