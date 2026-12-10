
package lat.palm.hifzmate.data.user

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import lat.palm.hifzmate.data.user.dao.*
import lat.palm.hifzmate.data.user.entity.*

@Database(
    entities = [
        UserProfileEntity::class,
        MemorizationGoalEntity::class,
        ReminderScheduleEntity::class,
        MemorizationSessionEntity::class,
        MemorizationRecordEntity::class,
        MemorizedAyahEntity::class,
        ProgressHistoryEntity::class,
        RevisionScheduleEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class HifzMateUserDatabase : RoomDatabase() {

    abstract fun userProfileDao(): UserProfileDao

    abstract fun goalDao(): GoalDao

    abstract fun reminderScheduleDao(): ReminderScheduleDao

    abstract fun sessionDao(): SessionDao

    abstract fun recordDao(): RecordDao

    abstract fun memorizedAyahDao(): MemorizedAyahDao

    abstract fun progressHistoryDao(): ProgressHistoryDao

    abstract fun revisionDao(): RevisionDao

    companion object {

        @Volatile
        private var INSTANCE: HifzMateUserDatabase? = null

        fun getDatabase(context: Context): HifzMateUserDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    HifzMateUserDatabase::class.java,
                    "hifzmate_user.db"
                ).build()

                INSTANCE = instance
                instance
            }
        }
    }
}
