
package lat.palm.hifzmate.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import lat.palm.hifzmate.data.dao.QuranDao
import lat.palm.hifzmate.data.entity.QuranAyahEntity
import lat.palm.hifzmate.data.entity.QuranSurahEntity

@Database(
    entities = [
        QuranSurahEntity::class,
        QuranAyahEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class HifzMateDatabase : RoomDatabase() {

    abstract fun quranDao(): QuranDao

    companion object {

        @Volatile
        private var INSTANCE: HifzMateDatabase? = null

        fun getDatabase(context: Context): HifzMateDatabase {

            return INSTANCE ?: synchronized(this) {

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    HifzMateDatabase::class.java,
                    "hifzmate.db"
                )
                    .createFromAsset("quran_NOT_RELEASE.db")
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}
