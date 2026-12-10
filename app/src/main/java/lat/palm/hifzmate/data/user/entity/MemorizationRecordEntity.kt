
package lat.palm.hifzmate.data.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "memorization_record",
    foreignKeys = [
        ForeignKey(
            entity = MemorizationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["session_id"], unique = true)
    ]
)
data class MemorizationRecordEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "session_id")
    val sessionId: Long,

    @ColumnInfo(name = "report_status")
    val reportStatus: String,

    @ColumnInfo(name = "mastered_start_ayah_id")
    val masteredStartAyahId: Int? = null,

    @ColumnInfo(name = "mastered_end_ayah_id")
    val masteredEndAyahId: Int? = null,

    @ColumnInfo(name = "new_ayah_count")
    val newAyahCount: Int,

    val note: String? = null,

    @ColumnInfo(name = "correction_count")
    val correctionCount: Int,

    @ColumnInfo(name = "reported_at")
    val reportedAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
