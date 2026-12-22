
package lat.palm.hifzmate

import android.content.Context
import lat.palm.hifzmate.background.BackgroundGraph
import lat.palm.hifzmate.data.database.HifzMateDatabase
import lat.palm.hifzmate.data.repository.QuranRepository
import lat.palm.hifzmate.data.user.HifzMateUserDatabase
import lat.palm.hifzmate.data.repository.QuranReaderImpl
import lat.palm.hifzmate.data.user.RoomTransactionRunner
import lat.palm.hifzmate.data.system.SystemTimeClock
import lat.palm.hifzmate.data.user.progress.ProgressRecorder
import lat.palm.hifzmate.data.user.repository.RoomGoalRepository
import lat.palm.hifzmate.data.user.repository.RoomProgressRepository
import lat.palm.hifzmate.data.user.repository.RoomReminderScheduleRepository
import lat.palm.hifzmate.data.user.repository.RoomSessionRepository
import lat.palm.hifzmate.data.user.repository.RoomUserSettingsRepository
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ProgressRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduleRepository
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.domain.repository.TransactionRunner
import lat.palm.hifzmate.domain.repository.UserSettingsRepository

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

    val transactionRunner: TransactionRunner by lazy {
        RoomTransactionRunner(userDb)
    }

    // Repository data pengguna (implementasi kontrak domain PP-2)
    val clock: Clock by lazy {
        SystemTimeClock()
    }

    val goalRepository: GoalRepository by lazy {
        RoomGoalRepository(goalDao, userProfileDao)
    }

    val sessionRepository: SessionRepository by lazy {
        RoomSessionRepository(sessionDao)
    }

    val reminderScheduleRepository: ReminderScheduleRepository by lazy {
        RoomReminderScheduleRepository(reminderScheduleDao, goalDao, clock)
    }

    val progressRepository: ProgressRepository by lazy {
        RoomProgressRepository(progressHistoryDao)
    }

    /** Pencatat riwayat progres; fungsinya dipasang sebagai lambda record* pada use case PP-2. */
    val progressRecorder: ProgressRecorder by lazy {
        ProgressRecorder(progressRepository, goalRepository, sessionDao, memorizedAyahDao, clock)
    }

    private val roomUserSettingsRepository by lazy {
        RoomUserSettingsRepository(userProfileDao, clock)
    }

    val userSettingsRepository: UserSettingsRepository
        get() = roomUserSettingsRepository

    /** Id profil tunggal; dibuat bila belum ada. */
    suspend fun currentUserId(): Long = roomUserSettingsRepository.currentUserId()

    // PP-3: titik sambung latar belakang (receiver alarm, boot receiver, worker).
    // SEMENTARA null: diisi setelah repository PP-1 dan use case PP-2 ada. Selama null, receiver dan worker
    // tidak melakukan apa-apa (hanya mencatat peringatan di Logcat), jadi aplikasi tidak crash.
    // Isi akhirnya ada di docs integrasi (Laporan PP-3, bagian "Sambungan ke AppContainer").
    var backgroundGraph: BackgroundGraph? = null
}