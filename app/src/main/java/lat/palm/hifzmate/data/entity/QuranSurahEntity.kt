
package lat.palm.hifzmate.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "quran_surah")
data class QuranSurahEntity(

    @PrimaryKey
    val id: Int,

    val ayah_count: Int
)
