
package lat.palm.hifzmate.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "quran_ayah",
    foreignKeys = [
        ForeignKey(
            entity = QuranSurahEntity::class,
            parentColumns = ["id"],
            childColumns = ["surah_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(
            value = ["surah_id", "ayah_number"],
            unique = true
        ),
        Index(value = ["juz"]),
        Index(value = ["page"])
    ]
)
data class QuranAyahEntity(

    @PrimaryKey
    val id: Int,

    val surah_id: Int,

    val ayah_number: Int,

    val text_uthmani: String,

    val word_count: Int,

    val juz: Int,

    val page: Int
)
