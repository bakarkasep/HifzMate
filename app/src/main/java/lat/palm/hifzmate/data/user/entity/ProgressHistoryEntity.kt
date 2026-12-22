
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "progress_history",
    foreignKeys = [
        ForeignKey(
            entity = MemorizationGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = MemorizationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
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
        Index(value = ["goal_id"]),
        Index(value = ["session_id"]),
        Index(value = ["record_id"])
    ]
)
data class ProgressHistoryEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "goal_id")
    val goalId: Long,

    @ColumnInfo(name = "session_id")
    val sessionId: Long? = null,

    @ColumnInfo(name = "event_type")
    val eventType: String,

    @ColumnInfo(name = "event_at")
    val eventAt: Long,

    @ColumnInfo(name = "memorized_total")
    val memorizedTotal: Int,

    @ColumnInfo(name = "remaining_ayah")
    val remainingAyah: Int,

    @ColumnInfo(name = "remaining_sessions")
    val remainingSessions: Int,

    @ColumnInfo(name = "new_ayah_delta")
    val newAyahDelta: Int,

    @ColumnInfo(name = "ideal_weight")
    val idealWeight: Double,

    @ColumnInfo(name = "calc_version")
    val calcVersion: Int,

    val note: String? = null,

    @ColumnInfo(name = "record_id")
    val recordId: Long? = null,

    @ColumnInfo(name = "prev_status")
    val prevStatus: String? = null,

    @ColumnInfo(name = "new_status")
    val newStatus: String? = null
)
