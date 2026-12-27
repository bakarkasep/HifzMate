
package lat.palm.hifzmate

import android.content.Context
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import lat.palm.hifzmate.background.AndroidAlarmGateway
import lat.palm.hifzmate.background.BackgroundGraph
import lat.palm.hifzmate.background.ReminderSchedulerImpl
import lat.palm.hifzmate.background.SharedPrefsAlarmRegistry
import lat.palm.hifzmate.background.getReminderPermissionState
import lat.palm.hifzmate.data.database.HifzMateDatabase
import lat.palm.hifzmate.data.repository.QuranRepository
import lat.palm.hifzmate.data.user.HifzMateUserDatabase
import lat.palm.hifzmate.data.repository.QuranReaderImpl
import lat.palm.hifzmate.data.user.RoomTransactionRunner
import lat.palm.hifzmate.data.system.SystemTimeClock
import lat.palm.hifzmate.data.user.progress.ProgressRecorder
import lat.palm.hifzmate.data.user.repository.RoomGoalRepository
import lat.palm.hifzmate.data.user.repository.RoomMemorizationRecordRepository
import lat.palm.hifzmate.data.user.repository.RoomMemorizedAyahRepository
import lat.palm.hifzmate.data.user.repository.RoomProgressRepository
import lat.palm.hifzmate.data.user.repository.RoomReminderScheduleRepository
import lat.palm.hifzmate.data.user.repository.RoomRevisionRepository
import lat.palm.hifzmate.data.user.repository.RoomSessionRepository
import lat.palm.hifzmate.data.user.repository.RoomUserSettingsRepository
import lat.palm.hifzmate.data.user.repository.SharedPrefsPrayerCorrectionStore
import lat.palm.hifzmate.domain.logic.AstronomicalPrayerTimeCalculator
import lat.palm.hifzmate.domain.logic.PrayerMethods
import lat.palm.hifzmate.domain.model.MethodParams
import lat.palm.hifzmate.domain.repository.PrayerCorrectionStore
import lat.palm.hifzmate.domain.logic.SessionRangeFormatter
import lat.palm.hifzmate.domain.logic.SlotBuilder
import lat.palm.hifzmate.domain.model.DashboardReminderPermissions
import lat.palm.hifzmate.data.location.AndroidDeviceLocationProvider
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.DeviceLocationProvider
import lat.palm.hifzmate.domain.repository.ReminderScheduler
import lat.palm.hifzmate.domain.usecase.CalculatePlanUseCase
import lat.palm.hifzmate.domain.usecase.ChangeGoalUseCase
import lat.palm.hifzmate.domain.usecase.CompleteRevisionUseCase
import lat.palm.hifzmate.domain.usecase.CreateGoalUseCase
import lat.palm.hifzmate.domain.usecase.CreateRevisionPlanUseCase
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.domain.usecase.ManageReminderScheduleUseCase
import lat.palm.hifzmate.domain.usecase.MarkMissedSessionsUseCase
import lat.palm.hifzmate.domain.usecase.DeleteGoalUseCase
import lat.palm.hifzmate.domain.usecase.RecalculatePlanUseCase
import lat.palm.hifzmate.domain.usecase.ReportSessionResultUseCase
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.MemorizationRecordRepository
import lat.palm.hifzmate.domain.repository.MemorizedAyahRepository
import lat.palm.hifzmate.domain.repository.ProgressRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduleRepository
import lat.palm.hifzmate.domain.repository.RevisionRepository
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.domain.repository.TransactionRunner
import lat.palm.hifzmate.domain.repository.UserSettingsRepository

class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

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

    /** Lokasi perangkat (GPS lewat LocationManager). */
    val deviceLocationProvider: DeviceLocationProvider by lazy {
        AndroidDeviceLocationProvider(appContext)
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

    /** Dipakai use case Lapor Hasil (PP-2) setelah dibuat; belum dipasang ke use case mana pun. */
    val memorizationRecordRepository: MemorizationRecordRepository by lazy {
        RoomMemorizationRecordRepository(recordDao)
    }

    val memorizedAyahRepository: MemorizedAyahRepository by lazy {
        RoomMemorizedAyahRepository(memorizedAyahDao)
    }

    /** Murajaah: terpisah dari hafalan, tidak menyentuh progres maupun rencana. */
    val revisionRepository: RevisionRepository by lazy {
        RoomRevisionRepository(revisionDao)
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

    // ---------------------------------------------------------------------------------------
    // Perakitan use case PP-2 dan latar belakang PP-3
    // ---------------------------------------------------------------------------------------

    /** Satu Mutex untuk semua operasi yang mengubah rencana (hitung ulang dan ganti target). */
    private val planMutex = Mutex()

    val prayerTimeCalculator by lazy { AstronomicalPrayerTimeCalculator() }

    /** Koreksi menit salat pilihan pengguna (SharedPreferences, tanpa migrasi Room). */
    val prayerCorrectionStore: PrayerCorrectionStore by lazy {
        SharedPrefsPrayerCorrectionStore(appContext)
    }

    /** Metode salat dasar (KEMENAG) ditambah koreksi pengguna; dipakai semua perhitungan jadwal. */
    val prayerMethodResolver: (String) -> MethodParams? = { key ->
        PrayerMethods.KEMENAG.takeIf { it.key == key }
            ?.let { prayerCorrectionStore.get().applyTo(it) }
    }

    private val slotBuilder by lazy {
        SlotBuilder(prayerTimeCalculator)
    }

    private val getMasteredIds: suspend (Long, Int, Int) -> Set<Int> = { userId, startId, endId ->
        memorizedAyahDao.getMasteredIdsInRange(userId, startId, endId).toSet()
    }

    private val getReminderPermissions: suspend () -> DashboardReminderPermissions = {
        val state = getReminderPermissionState(appContext)
        DashboardReminderPermissions(
            notificationsGranted = state.notificationsGranted,
            exactAlarmGranted = state.exactAlarmGranted,
            batteryOptimizationIgnored = state.batteryOptimizationIgnored
        )
    }

    /** Penjadwal alarm milik PP-3; satu instance dipakai use case dan latar belakang. */
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderSchedulerImpl(
            sessions = sessionRepository,
            goals = goalRepository,
            clock = clock,
            alarms = AndroidAlarmGateway(appContext),
            registry = SharedPrefsAlarmRegistry(appContext),
            logError = { message, error -> Log.e("ReminderScheduler", message, error) }
        )
    }

    val sessionRangeFormatter by lazy {
        SessionRangeFormatter(quranReader)
    }

    val calculatePlanUseCase by lazy {
        CalculatePlanUseCase(
            quranReader = quranReader,
            settingsRepository = userSettingsRepository,
            slotBuilder = slotBuilder,
            clock = clock,
            getMasteredIds = getMasteredIds,
            methodResolver = prayerMethodResolver
        )
    }

    val markMissedSessionsUseCase by lazy {
        MarkMissedSessionsUseCase(
            sessions = sessionRepository,
            transactionRunner = transactionRunner,
            clock = clock,
            recordSessionMissed = { session, now -> progressRecorder.sessionMissed(session, now) }
        )
    }

    val recalculatePlanUseCase by lazy {
        RecalculatePlanUseCase(
            goals = goalRepository,
            schedules = reminderScheduleRepository,
            sessions = sessionRepository,
            quranReader = quranReader,
            settingsRepository = userSettingsRepository,
            slotBuilder = slotBuilder,
            markMissed = markMissedSessionsUseCase,
            transactionRunner = transactionRunner,
            scheduler = reminderScheduler,
            clock = clock,
            mutex = planMutex,
            getMasteredIds = getMasteredIds,
            recordRecalculated = { goal, remaining, plan ->
                progressRecorder.planRecalculated(goal, remaining, plan)
            },
            recordGoalCompleted = { goal -> progressRecorder.goalCompleted(goal) },
            methodResolver = prayerMethodResolver
        )
    }

    val createGoalUseCase by lazy {
        CreateGoalUseCase(
            calculatePlan = calculatePlanUseCase,
            goals = goalRepository,
            schedules = reminderScheduleRepository,
            sessions = sessionRepository,
            transactionRunner = transactionRunner,
            scheduler = reminderScheduler,
            recordGoalCreated = { goal, skipped -> progressRecorder.goalCreated(goal, skipped) }
        )
    }

    val changeGoalUseCase by lazy {
        ChangeGoalUseCase(
            calculatePlan = calculatePlanUseCase,
            goals = goalRepository,
            schedules = reminderScheduleRepository,
            sessions = sessionRepository,
            transactionRunner = transactionRunner,
            scheduler = reminderScheduler,
            mutex = planMutex,
            recordGoalChanged = { old, new, skipped ->
                progressRecorder.goalChanged(old, new, skipped)
            }
        )
    }

    /** Menghentikan satu target aktif (riwayat dan ayat yang dihafal tetap tersimpan). */
    val deleteGoalUseCase by lazy {
        DeleteGoalUseCase(
            goals = goalRepository,
            sessions = sessionRepository,
            transactionRunner = transactionRunner,
            scheduler = reminderScheduler,
            clock = clock
        )
    }

    /** Lapor hasil sesi dan koreksi laporan. Satu transaksi; alarm dan hitung ulang sesudahnya. */
    val reportSessionResultUseCase by lazy {
        ReportSessionResultUseCase(
            goals = goalRepository,
            sessions = sessionRepository,
            records = memorizationRecordRepository,
            memorizedAyahs = memorizedAyahRepository,
            quranReader = quranReader,
            transactionRunner = transactionRunner,
            clock = clock,
            scheduler = reminderScheduler,
            recalculatePlan = { goalId -> recalculatePlanUseCase(goalId) },
            getMasteredIds = getMasteredIds,
            recordSessionReported = { goal, record, prevStatus, delta, corrected ->
                progressRecorder.sessionReported(goal, record, prevStatus, delta, corrected)
            }
        )
    }

    val createRevisionPlanUseCase by lazy {
        CreateRevisionPlanUseCase(
            getActiveGoal = { goalRepository.getActive() },
            ayahExists = { id -> quranReader.ayahExists(id) },
            revisions = revisionRepository,
            transactionRunner = transactionRunner,
            clock = clock
        )
    }

    val completeRevisionUseCase by lazy {
        CompleteRevisionUseCase(
            revisions = revisionRepository,
            transactionRunner = transactionRunner,
            clock = clock
        )
    }

    val manageReminderScheduleUseCase by lazy {
        ManageReminderScheduleUseCase(
            schedules = reminderScheduleRepository,
            transactionRunner = transactionRunner,
            clock = clock,
            // Penjadwalan ulang alarm dilakukan use case ini sendiri setelah hitung ulang.
            recalculator = { goalId ->
                recalculatePlanUseCase(goalId, rescheduleReminder = false)
            },
            scheduler = reminderScheduler
        )
    }

    val getDashboardStateUseCase by lazy {
        GetDashboardStateUseCase(
            goals = goalRepository,
            schedules = reminderScheduleRepository,
            sessions = sessionRepository,
            quranReader = quranReader,
            settingsRepository = userSettingsRepository,
            slotBuilder = slotBuilder,
            transactionRunner = transactionRunner,
            clock = clock,
            getMasteredIds = getMasteredIds,
            getReminderPermissions = getReminderPermissions,
            methodResolver = prayerMethodResolver
        )
    }

    /**
     * Titik sambung latar belakang PP-3 (receiver alarm, boot receiver, worker). Sekarang sudah
     * terisi, jadi alarm dan pekerjaan harian benar-benar menjalankan use case PP-2.
     */
    val backgroundGraph: BackgroundGraph? by lazy {
        BackgroundGraph(
            sessions = sessionRepository,
            goals = goalRepository,
            clock = clock,
            scheduler = reminderScheduler,
            sessionRanges = { startId, endId -> sessionRangeFormatter.toRanges(startId, endId) },
            markMissedSessions = { markMissedSessionsUseCase() },
            recalculatePlan = { goalId -> recalculatePlanUseCase(goalId) }
        )
    }
}
