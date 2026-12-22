
package lat.palm.hifzmate

import android.content.Context
import lat.palm.hifzmate.data.database.HifzMateDatabase
import lat.palm.hifzmate.data.repository.QuranRepository
import lat.palm.hifzmate.data.user.HifzMateUserDatabase
import lat.palm.hifzmate.data.repository.QuranReaderImpl
import lat.palm.hifzmate.data.user.RoomTransactionRunner

class AppContainer(context: Context) {

    // Database Al-Qur'an
    private val quranDb by lazy {
        HifzMateDatabase.getDatabase(context)
    }

    // Database data pengguna
    val userDb by lazy {
        HifzMateUserDatabase.getDatabase(context)
    }

    // Repository Al-Qur'an
    val quranRepository by lazy {
        QuranRepository(quranDb.quranDao())
    }

    // DAO data pengguna
    val userProfileDao by lazy {
        userDb.userProfileDao()
    }

    val goalDao by lazy {
        userDb.goalDao()
    }

    val reminderScheduleDao by lazy {
        userDb.reminderScheduleDao()
    }

    val sessionDao by lazy {
        userDb.sessionDao()
    }

    val recordDao by lazy {
        userDb.recordDao()
    }

    val memorizedAyahDao by lazy {
        userDb.memorizedAyahDao()
    }

    val progressHistoryDao by lazy {
        userDb.progressHistoryDao()
    }

    val revisionDao by lazy {
        userDb.revisionDao()
    }

    val quranReader by lazy {
        QuranReaderImpl(quranRepository)
    }

    val transactionRunner by lazy {
        RoomTransactionRunner(userDb)
    }
}
