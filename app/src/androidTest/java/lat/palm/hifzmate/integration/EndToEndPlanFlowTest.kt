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
import lat.palm.hifzmate.data.user.repository.RoomMemorizationRecordRepository
import lat.palm.hifzmate.data.user.repository.RoomMemorizedAyahRepository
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
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.model.RangeResult
import lat.palm.hifzmate.domain.model.RecalculatePlanResult
import lat.palm.hifzmate.domain.model.ReportError
import lat.palm.hifzmate.domain.model.ReportSessionResult
import lat.palm.hifzmate.domain.model.SessionReport
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.usecase.CalculatePlanUseCase
import lat.palm.hifzmate.domain.usecase.CreateGoalUseCase
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.domain.usecase.MarkMissedSessionsUseCase
import lat.palm.hifzmate.domain.usecase.RecalculatePlanUseCase
import lat.palm.hifzmate.domain.usecase.ReportSessionResultUseCase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    private lateinit var reportSession: ReportSessionResultUseCase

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
        reportSession = ReportSessionResultUseCase(
            goals = goals, sessions = sessions,
            records = RoomMemorizationRecordRepository(userDb.recordDao()),
            memorizedAyahs = RoomMemorizedAyahRepository(userDb.memorizedAyahDao()),
            quranReader = quranReader, transactionRunner = tx, clock = clock, scheduler = scheduler,
            recalculatePlan = { goalId -> recalculate(goalId) },
            getMasteredIds = mastered,
            recordSessionReported = { g, r, prev, delta, corrected ->
                recorder.sessionReported(g, r, prev, delta, corrected)
            }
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

    // ------------------------------------------------------------------------------------
    // Lapor hasil sesi. Sama seperti tes di atas: yang diperiksa adalah invarian. Jika gagal,
    // periksa dulu apakah asumsi tesnya benar sebelum menyimpulkan ada bug produksi.
    // ------------------------------------------------------------------------------------

    private suspend fun startGoal(firstId: Int, lastId: Int, deadline: String): Long {
        settings.saveLocation(GeoLocation(-6.9175, 107.6191, ZoneId.of("Asia/Jakarta"), "Bandung"))
        val request = GoalPlanRequest(
            userId = settings.currentUserId(), range = RangeResult.Valid(firstId, lastId),
            startDate = LocalDate.parse("2026-12-23"), deadlineDate = LocalDate.parse(deadline)
        )
        val created = createGoal("Target uji", request, acceptWarnings = true)
        assertTrue("hasil: $created", created is CreateGoalResult.Created)
        return (created as CreateGoalResult.Created).goalId
    }

    private suspend fun firstScheduled(goalId: Long): MemorizationSession =
        allSessions(goalId).filter { it.status == SessionStatus.SCHEDULED }.minByOrNull { it.scheduledAt }!!

    private suspend fun masteredIds(userId: Long, firstId: Int, lastId: Int): List<Int> =
        userDb.memorizedAyahDao().getMasteredIdsInRange(userId, firstId, lastId)

    private fun reported(r: ReportSessionResult): ReportSessionResult.Reported {
        assertTrue("hasil: $r", r is ReportSessionResult.Reported)
        return r as ReportSessionResult.Reported
    }

    @Test
    fun reportPartial_thenCorrectToCompleted_thenToFailed_keepsEverythingConsistent() = runBlocking {
        val firstId = quranReader.getFirstAyahIdOfJuz(30)!!
        val lastId = quranReader.getLastAyahIdOfJuz(30)!!
        val goalId = startGoal(firstId, lastId, "2027-01-22")
        val userId = goals.getActive()!!.userId

        val s1 = firstScheduled(goalId)
        val count = s1.endAyahId - s1.startAyahId + 1
        assertTrue("sesi pertama perlu minimal 2 ayat untuk uji sebagian", count >= 2)
        clock.instant = s1.scheduledAt.plusSeconds(60)
        assertTrue(s1.windowEndAt.isAfter(clock.now()))

        // ---- 1. Laporan sebagian: paruh pertama sesi saja
        val mid = s1.startAyahId + count / 2 - 1
        val partialCount = mid - s1.startAyahId + 1
        val r1 = reported(reportSession(s1.id, SessionReport.Partial(s1.startAyahId, mid), "sebagian"))
        assertEquals(SessionStatus.PARTIAL, r1.sessionStatus)
        assertEquals(partialCount, r1.newlyMasteredCount)
        assertFalse(r1.goalCompleted)
        assertFalse("tindak lanjut tidak boleh gagal", r1.replanFailed)

        assertEquals(SessionStatus.PARTIAL, sessions.getById(s1.id)!!.status)
        val rec1 = userDb.recordDao().getBySession(s1.id)!!
        assertEquals("PARTIAL", rec1.reportStatus)
        assertEquals(0, rec1.correctionCount)
        assertEquals(partialCount, rec1.newAyahCount)
        assertEquals("sebagian", rec1.note)
        assertEquals((s1.startAyahId..mid).toList(), masteredIds(userId, firstId, lastId))
        assertTrue("alarm sesi yang dilapor harus dibatalkan", !alarms.scheduled.containsKey(s1.id))

        val e1 = progress.getByGoal(goalId).single { it.type == ProgressEventType.SESSION_REPORTED }
        assertEquals(s1.id, e1.sessionId)
        assertEquals(rec1.id, e1.recordId)
        assertEquals("SCHEDULED", e1.prevStatus)
        assertEquals("PARTIAL", e1.newStatus)
        assertEquals(partialCount, e1.newAyahDelta)
        assertEquals(partialCount, e1.memorizedTotal)

        // Sisa ayat (termasuk sisa sesi pertama) dijadwalkan ulang tanpa celah.
        assertContiguous(allSessions(goalId).filter { it.status == SessionStatus.SCHEDULED }, mid + 1, lastId)

        // ---- 2. Koreksi menjadi selesai penuh
        val r2 = reported(reportSession(s1.id, SessionReport.Completed))
        assertEquals(SessionStatus.COMPLETED, r2.sessionStatus)
        assertEquals(s1.endAyahId - mid, r2.newlyMasteredCount)
        assertFalse(r2.replanFailed)
        val rec2 = userDb.recordDao().getBySession(s1.id)!!
        assertEquals(rec1.id, rec2.id)
        assertEquals(1, rec2.correctionCount)
        assertEquals((s1.startAyahId..s1.endAyahId).toList(), masteredIds(userId, firstId, lastId))
        val e2 = progress.getByGoal(goalId).single { it.type == ProgressEventType.REPORT_CORRECTED && it.newStatus == "COMPLETED" }
        assertEquals("PARTIAL", e2.prevStatus)
        assertEquals(s1.endAyahId - mid, e2.newAyahDelta)
        assertContiguous(allSessions(goalId).filter { it.status == SessionStatus.SCHEDULED }, s1.endAyahId + 1, lastId)

        // ---- 3. Koreksi lagi menjadi gagal: semua ayat sesi dicabut
        val r3 = reported(reportSession(s1.id, SessionReport.Failed))
        assertEquals(SessionStatus.FAILED, r3.sessionStatus)
        assertEquals(0, r3.newlyMasteredCount)
        val rec3 = userDb.recordDao().getBySession(s1.id)!!
        assertEquals(2, rec3.correctionCount)
        assertNull(rec3.masteredStartAyahId)
        assertNull(rec3.masteredEndAyahId)
        assertEquals(emptyList<Int>(), masteredIds(userId, firstId, lastId))
        val e3 = progress.getByGoal(goalId).single { it.type == ProgressEventType.REPORT_CORRECTED && it.newStatus == "FAILED" }
        assertEquals(-count, e3.newAyahDelta)
        assertEquals(0, e3.memorizedTotal)
        // Tidak ada yang dikuasai lagi, jadi seluruh juz harus terjadwal ulang.
        assertContiguous(allSessions(goalId).filter { it.status == SessionStatus.SCHEDULED }, firstId, lastId)
    }

    @Test
    fun report_rejections_writeNothing() = runBlocking {
        val firstId = quranReader.getFirstAyahIdOfJuz(30)!!
        val lastId = quranReader.getLastAyahIdOfJuz(30)!!
        val goalId = startGoal(firstId, lastId, "2027-01-22")
        val userId = goals.getActive()!!.userId
        val s1 = firstScheduled(goalId)

        // Sebelum waktu sesi dimulai
        assertEquals(
            ReportSessionResult.Rejected(ReportError.SESSION_NOT_REPORTABLE),
            reportSession(s1.id, SessionReport.Completed)
        )
        assertEquals(
            ReportSessionResult.Rejected(ReportError.SESSION_NOT_FOUND),
            reportSession(999_999L, SessionReport.Completed)
        )

        clock.instant = s1.scheduledAt.plusSeconds(60)
        // Rentang sebagian di luar sesi, dan terbalik
        assertEquals(
            ReportSessionResult.Rejected(ReportError.INVALID_PARTIAL_RANGE),
            reportSession(s1.id, SessionReport.Partial(s1.startAyahId - 1, s1.startAyahId))
        )
        assertEquals(
            ReportSessionResult.Rejected(ReportError.INVALID_PARTIAL_RANGE),
            reportSession(s1.id, SessionReport.Partial(s1.startAyahId + 1, s1.startAyahId))
        )

        assertNull(userDb.recordDao().getBySession(s1.id))
        assertEquals(emptyList<Int>(), masteredIds(userId, firstId, lastId))
        assertEquals(SessionStatus.SCHEDULED, sessions.getById(s1.id)!!.status)
        assertEquals(listOf(ProgressEventType.GOAL_CREATED), progress.getByGoal(goalId).map { it.type })
    }

    @Test
    fun reportingEverything_completesGoal() = runBlocking {
        val lastId = quranReader.getLastAyahIdOfJuz(30)!!
        val firstId = lastId - 4                              // target kecil: 5 ayat terakhir
        val goalId = startGoal(firstId, lastId, "2027-01-22")
        val userId = goals.getActive()!!.userId

        var last: ReportSessionResult? = null
        var guard = 0
        while (goals.getActive() != null && guard++ < 10) {
            val s = firstScheduled(goalId)
            clock.instant = s.scheduledAt.plusSeconds(60)
            last = reported(reportSession(s.id, SessionReport.Completed))
            assertFalse("tindak lanjut tidak boleh gagal", (last as ReportSessionResult.Reported).replanFailed)
        }
        assertNull("target harus selesai dalam batas iterasi", goals.getActive())
        assertTrue((last as ReportSessionResult.Reported).goalCompleted)
        assertEquals(GoalStatus.COMPLETED, goals.getById(goalId)!!.status)
        assertEquals((firstId..lastId).toList(), masteredIds(userId, firstId, lastId))

        val types = progress.getByGoal(goalId).map { it.type }
        assertTrue(types.contains(ProgressEventType.SESSION_REPORTED))
        assertTrue(types.contains(ProgressEventType.GOAL_COMPLETED))
        assertTrue(
            "tidak boleh ada sesi terbuka setelah target selesai",
            allSessions(goalId).none { it.status == SessionStatus.SCHEDULED || it.status == SessionStatus.NOTIFIED }
        )
    }
}
