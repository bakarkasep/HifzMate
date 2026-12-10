
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "revision_schedule",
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
            entity = MemorizationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_session_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["goal_id"]),
        Index(value = ["source_session_id"]),
        Index(value = ["scheduled_date"])
    ]
)
data class RevisionScheduleEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "user_id")
    val userId: Long,

    @ColumnInfo(name = "goal_id")
    val goalId: Long,

    @ColumnInfo(name = "source_session_id")
    val sourceSessionId: Long? = null,

    @ColumnInfo(name = "start_ayah_id")
    val startAyahId: Int,

    @ColumnInfo(name = "end_ayah_id")
    val endAyahId: Int,

    @ColumnInfo(name = "scheduled_date")
    val scheduledDate: String,

    val stage: Int,

    val status: String,

    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
