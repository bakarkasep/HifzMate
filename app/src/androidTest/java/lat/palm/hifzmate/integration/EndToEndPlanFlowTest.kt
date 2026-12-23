package lat.palm.hifzmate.integration

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import lat.palm.hifzmate.background.AlarmGateway
import lat.palm.hifzmate.background.AlarmRegistry
import lat.palm.hifzmate.background.ReminderSchedulerImpl
import lat.palm.hifzmate.data.database.HifzMateDatabase
import lat.palm.hifzmate.data.repository.QuranReaderImpl
import lat.palm.hifzmate.data.repository.QuranRepository
import lat.palm.hifzmate.data.user.HifzMateUserDatabase
import lat.palm.hifzmate.data.user.RoomTransactionRunner
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.progress.ProgressRecorder
import lat.palm.hifzmate.data.user.repository.RoomGoalRepository
import lat.palm.hifzmate.data.user.repository.RoomProgressRepository
import lat.palm.hifzmate.data.user.repository.RoomReminderScheduleRepository
import lat.palm.hifzmate.data.user.repository.RoomSessionRepository
import lat.palm.hifzmate.data.user.repository.RoomUserSettingsRepository
import lat.palm.hifzmate.domain.logic.AstronomicalPrayerTimeCalculator
import lat.palm.hifzmate.domain.logic.SlotBuilder
import lat.palm.hifzmate.domain.model.CreateGoalResult
import lat.palm.hifzmate.domain.model.DashboardReminderPermissions
import lat.palm.hifzmate.domain.model.DashboardState
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.GoalPlanRequest
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.model.RangeResult
import lat.palm.hifzmate.domain.model.RecalculatePlanResult
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.usecase.CalculatePlanUseCase
import lat.palm.hifzmate.domain.usecase.CreateGoalUseCase
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.domain.usecase.MarkMissedSessionsUseCase
import lat.palm.hifzmate.domain.usecase.RecalculatePlanUseCase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Alur end-to-end dengan Room asli: Quran DB dari asset, User DB in-memory, use case PP-2 sungguhan,
 * penjadwal PP-3 sungguhan dengan alarm palsu. Perakitannya meniru AppContainer.
 *
 * Skenario: buat target Juz 30 selama 30 hari, lewatkan 3 hari (sesi terlewat), hitung ulang.
 * Yang diperiksa adalah invarian (cakupan ayat, urutan, status, riwayat, alarm), bukan angka persis.
 *
 * Jika tes ini gagal, itu belum tentu bug produksi: periksa dulu apakah asumsi tesnya benar.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndPlanFlowTest {

    private class MutableClock(var instant: Instant) : Clock {
        override fun now(): Instant = instant
    }

    private class FakeAlarms : AlarmGateway {
        val scheduled = linkedMapOf<Long, Long>()
        override fun canScheduleExactAlarms() = true
        override fun setExact(sessionId: Long, atMillis: Long) { scheduled[sessionId] = atMillis }
        override fun setInexact(sessionId: Long, atMillis: Long) { scheduled[sessionId] = atMillis }
        override fun cancel(sessionId: Long) { scheduled.remove(sessionId) }
    }

    private class MemoryRegistry : AlarmRegistry {
        private var ids: Set<Long> = emptySet()
        override fun load(): Set<Long> = ids
        override fun save(ids: Set<Long>) { this.ids = ids }
    }

    // 2026-12-23 07:00 WIB: Subuh hari itu sudah lewat, Isya masih tersedia.
    private val clock = MutableClock(Instant.parse("2026-12-23T00:00:00Z"))
    private val alarms = FakeAlarms()

    private lateinit var userDb: HifzMateUserDatabase
    private lateinit var settings: RoomUserSettingsRepository
    private lateinit var goals: RoomGoalRepository
    private lateinit var sessions: RoomSessionRepository
    private lateinit var schedules: RoomReminderScheduleRepository
    private lateinit var progress: RoomProgressRepository
    private lateinit var quranReader: QuranReaderImpl
    private lateinit var createGoal: CreateGoalUseCase
    private lateinit var markMissed: MarkMissedSessionsUseCase
    private lateinit var recalculate: RecalculatePlanUseCase
    private lateinit var dashboard: GetDashboardStateUseCase

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        userDb = Room.inMemoryDatabaseBuilder(ctx, HifzMateUserDatabase::class.java).build()
        quranReader = QuranReaderImpl(QuranRepository(HifzMateDatabase.getDatabase(ctx).quranDao()))

        settings = RoomUserSettingsRepository(userDb.userProfileDao(), clock)
        goals = RoomGoalRepository(userDb.goalDao(), userDb.userProfileDao())
        sessions = RoomSessionRepository(userDb.sessionDao())
        schedules = RoomReminderScheduleRepository(userDb.reminderScheduleDao(), userDb.goalDao(), clock)
        progress = RoomProgressRepository(userDb.progressHistoryDao())

        val tx = RoomTransactionRunner(userDb)
        val scheduler = ReminderSchedulerImpl(sessions, goals, clock, alarms, MemoryRegistry())
        val recorder = ProgressRecorder(progress, goals, userDb.sessionDao(), userDb.memorizedAyahDao(), clock)
        val slotBuilder = SlotBuilder(AstronomicalPrayerTimeCalculator())
        val mastered: suspend (Long, Int, Int) -> Set<Int> = { u, s, e ->
            userDb.memorizedAyahDao().getMasteredIdsInRange(u, s, e).toSet()
        }
        val calculate = CalculatePlanUseCase(quranReader, settings, slotBuilder, clock, mastered)

        markMissed = MarkMissedSessionsUseCase(sessions, tx, clock) { s, now ->
            recorder.sessionMissed(s, now)
        }
        recalculate = RecalculatePlanUseCase(
            goals = goals, schedules = schedules, sessions = sessions, quranReader = quranReader,
            settingsRepository = settings, slotBuilder = slotBuilder, markMissed = markMissed,
            transactionRunner = tx, scheduler = scheduler, clock = clock, mutex = Mutex(),
            getMasteredIds = mastered,
            recordRecalculated = { g, r, p -> recorder.planRecalculated(g, r, p) },
            recordGoalCompleted = { g -> recorder.goalCompleted(g) }
        )
        createGoal = CreateGoalUseCase(
            calculatePlan = calculate, goals = goals, schedules = schedules, sessions = sessions,
            transactionRunner = tx, scheduler = scheduler,
            recordGoalCreated = { g, skipped -> recorder.goalCreated(g, skipped) }
        )
        dashboard = GetDashboardStateUseCase(
            goals = goals, schedules = schedules, sessions = sessions, quranReader = quranReader,
            settingsRepository = settings, slotBuilder = slotBuilder, transactionRunner = tx,
            clock = clock, getMasteredIds = mastered,
            getReminderPermissions = { DashboardReminderPermissions(true, true, true) }
        )
    }

    @After
    fun tearDown() {
        userDb.close()
    }

    private suspend fun allSessions(goalId: Long): List<MemorizationSession> =
        userDb.sessionDao().getAllByGoal(goalId).map { it.toDomain() }

    /** Sesi berurutan menurut waktu harus menyambung tanpa celah dan tanpa tumpang tindih. */
    private fun assertContiguous(list: List<MemorizationSession>, firstId: Int, lastId: Int) {
        val ordered = list.sortedBy { it.scheduledAt }
        assertEquals(firstId, ordered.first().startAyahId)
        assertEquals(lastId, ordered.last().endAyahId)
        ordered.zipWithNext().forEach { (a, b) ->
            assertEquals("celah/tumpang tindih antara sesi ${a.id} dan ${b.id}", a.endAyahId + 1, b.startAyahId)
        }
        assertEquals(lastId - firstId + 1, ordered.sumOf { it.plannedAyahCount })
    }

    @Test
    fun createMissRecalculate_keepsPlanConsistent() = runBlocking {
        settings.saveLocation(GeoLocation(-6.9175, 107.6191, ZoneId.of("Asia/Jakarta"), "Bandung"))
        val userId = settings.currentUserId()
        val firstId = quranReader.getFirstAyahIdOfJuz(30)!!
        val lastId = quranReader.getLastAyahIdOfJuz(30)!!

        // ---- 1. Buat target
        val request = GoalPlanRequest(
            userId = userId, range = RangeResult.Valid(firstId, lastId),
            startDate = LocalDate.parse("2026-12-23"), deadlineDate = LocalDate.parse("2027-01-22")
        )
        val created = createGoal("Juz 30", request, acceptWarnings = true)
        assertTrue("hasil: $created", created is CreateGoalResult.Created)
        val goalId = (created as CreateGoalResult.Created).goalId

        val goal = goals.getActive()!!
        assertEquals(goalId, goal.id)
        assertTrue(schedules.getEnabled(goalId).isNotEmpty())

        val initial = allSessions(goalId)
        assertTrue(initial.isNotEmpty())
        assertTrue(initial.all { it.status == SessionStatus.SCHEDULED })
        assertTrue("sesi tidak boleh sebelum target dibuat", initial.all { it.scheduledAt.isAfter(clock.now()) })
        assertContiguous(initial, firstId, lastId)

        assertEquals(listOf(ProgressEventType.GOAL_CREATED), progress.getByGoal(goalId).map { it.type })
        assertTrue("alarm harus terpasang", alarms.scheduled.isNotEmpty())
        assertTrue(alarms.scheduled.keys.all { id -> initial.any { it.id == id } })

        val ready = dashboard()
        assertTrue("dashboard: $ready", ready is DashboardState.Ready)
        assertEquals(lastId - firstId + 1, (ready as DashboardState.Ready).totalAyah)
        assertEquals(0, ready.masteredAyahCount)

        // ---- 2. Tiga hari berlalu tanpa melapor
        clock.instant = clock.instant.plusSeconds(3 * 86_400)
        val missedResult = markMissed()
        assertTrue("seharusnya ada sesi terlewat", missedResult.missedCount >= 1)
        val afterMiss = allSessions(goalId)
        missedResult.sessionIds.forEach { id ->
            assertEquals(SessionStatus.MISSED, afterMiss.first { it.id == id }.status)
        }
        assertEquals(
            missedResult.missedCount,
            progress.getByGoal(goalId).count { it.type == ProgressEventType.SESSION_MISSED }
        )

        // ---- 3. Hitung ulang
        val recalculated = recalculate(goalId)
        assertTrue("hasil: $recalculated", recalculated is RecalculatePlanResult.Success)

        val now = clock.now()
        val afterRecalc = allSessions(goalId)
        val future = afterRecalc.filter { it.status == SessionStatus.SCHEDULED }
        assertTrue(future.isNotEmpty())
        assertTrue("sesi SCHEDULED harus masih terbuka (jendela belum tutup)", future.all { it.windowEndAt.isAfter(now) })
        assertTrue(
            "sesi terlewat harus tetap MISSED",
            missedResult.sessionIds.all { id -> afterRecalc.first { it.id == id }.status == SessionStatus.MISSED }
        )
        // Tidak ada ayat yang dikuasai, jadi seluruh juz harus terjadwal ulang pada sesi mendatang.
        assertContiguous(future, firstId, lastId)

        assertTrue(progress.getByGoal(goalId).any { it.type == ProgressEventType.PLAN_RECALCULATED })
        assertTrue(alarms.scheduled.isNotEmpty())
        assertTrue(
            "alarm hanya untuk sesi SCHEDULED mendatang",
            alarms.scheduled.keys.all { id -> future.any { it.id == id } }
        )
    }
}
