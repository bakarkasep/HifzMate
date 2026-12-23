package lat.palm.hifzmate.data.user

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.data.user.progress.ProgressRecorder
import lat.palm.hifzmate.data.user.repository.RoomGoalRepository
import lat.palm.hifzmate.data.user.repository.RoomMemorizationRecordRepository
import lat.palm.hifzmate.data.user.repository.RoomMemorizedAyahRepository
import lat.palm.hifzmate.data.user.repository.RoomProgressRepository
import lat.palm.hifzmate.data.user.repository.RoomReminderScheduleRepository
import lat.palm.hifzmate.data.user.repository.RoomSessionRepository
import lat.palm.hifzmate.data.user.repository.RoomUserSettingsRepository
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationRecord
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.repository.Clock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Sisi data Lapor Hasil: repository laporan, repository ayat dikuasai, dan event progres laporan. */
@RunWith(AndroidJUnit4::class)
class ReportDataTest {

    private class FixedClock(val instant: Instant) : Clock {
        override fun now(): Instant = instant
    }

    private val t0 = Instant.parse("2026-12-22T00:00:00Z")
    private lateinit var db: HifzMateUserDatabase
    private lateinit var records: RoomMemorizationRecordRepository
    private lateinit var ayah: RoomMemorizedAyahRepository
    private lateinit var progress: RoomProgressRepository
    private lateinit var recorder: ProgressRecorder
    private lateinit var goals: RoomGoalRepository
    private lateinit var sessions: RoomSessionRepository
    private lateinit var schedules: RoomReminderScheduleRepository
    private lateinit var settings: RoomUserSettingsRepository

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, HifzMateUserDatabase::class.java).build()
        val clock = FixedClock(t0)
        settings = RoomUserSettingsRepository(db.userProfileDao(), clock)
        goals = RoomGoalRepository(db.goalDao(), db.userProfileDao())
        schedules = RoomReminderScheduleRepository(db.reminderScheduleDao(), db.goalDao(), clock)
        sessions = RoomSessionRepository(db.sessionDao())
        progress = RoomProgressRepository(db.progressHistoryDao())
        records = RoomMemorizationRecordRepository(db.recordDao())
        ayah = RoomMemorizedAyahRepository(db.memorizedAyahDao())
        recorder = ProgressRecorder(progress, goals, db.sessionDao(), db.memorizedAyahDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun newGoal(startAyah: Int = 100, endAyah: Int = 109): MemorizationGoal {
        val userId = settings.currentUserId()
        val draft = MemorizationGoal(
            id = 0, userId = userId, previousGoalId = null, title = "Contoh",
            startJuz = 30, endJuz = 30, startAyahId = startAyah, endAyahId = endAyah,
            startDate = LocalDate.parse("2026-12-22"), deadlineDate = LocalDate.parse("2027-01-31"),
            totalAyah = endAyah - startAyah + 1, totalWeight = 100.0, capacityPerSession = null,
            status = GoalStatus.ACTIVE, calcVersion = 4, isUnrealistic = false,
            reminderConfigured = false, createdAt = t0, updatedAt = t0, completedAt = null
        )
        return draft.copy(id = goals.insert(draft))
    }

    private suspend fun newSessions(goal: MemorizationGoal, count: Int): List<Long> {
        schedules.ensureDefaults(goal.id)
        val sid = schedules.getAll(goal.id).first().id
        val future = t0.plusSeconds(86_400)
        return sessions.insertAll((1..count).map {
            MemorizationSession(
                id = 0, goalId = goal.id, sessionDate = LocalDate.parse("2026-12-23"),
                scheduleId = sid, scheduleLabel = "Subuh", startAyahId = 100, endAyahId = 104,
                plannedAyahCount = 5, plannedWeight = 50.0, scheduledAt = t0.plusSeconds(3600),
                windowEndAt = future, status = SessionStatus.SCHEDULED, calcVersion = 4,
                createdAt = t0, updatedAt = t0
            )
        })
    }

    private fun record(sessionId: Long, status: SessionStatus = SessionStatus.COMPLETED,
                       start: Int? = 100, end: Int? = 104, count: Int = 5) = MemorizationRecord(
        sessionId = sessionId, reportStatus = status, masteredStartAyahId = start,
        masteredEndAyahId = end, newAyahCount = count, reportedAt = t0, updatedAt = t0
    )

    private suspend fun masteredIds(userId: Long) =
        db.memorizedAyahDao().getMasteredIdsInRange(userId, 1, 6236)

    @Test
    fun record_insertAndGetBySession_roundTrip() = runBlocking {
        val g = newGoal()
        val sid = newSessions(g, 1).single()
        assertNull(records.getBySession(sid))
        val id = records.insert(record(sid).copy(note = "lancar"))
        val got = records.getBySession(sid)!!
        assertEquals(id, got.id)
        assertEquals(SessionStatus.COMPLETED, got.reportStatus)
        assertEquals("lancar", got.note)
        assertEquals(100, got.masteredStartAyahId)
    }

    @Test
    fun record_secondInsertForSameSession_isRejected() = runBlocking {
        val g = newGoal()
        val sid = newSessions(g, 1).single()
        records.insert(record(sid))
        try {
            records.insert(record(sid))
            fail("laporan kedua untuk sesi yang sama harus ditolak")
        } catch (e: Exception) {
            // diharapkan: pelanggaran indeks unik session_id
        }
    }

    @Test
    fun record_update_changesCorrectionCountAndStatus() = runBlocking {
        val g = newGoal()
        val sid = newSessions(g, 1).single()
        val id = records.insert(record(sid))
        val first = records.getBySession(sid)!!
        records.update(first.copy(
            reportStatus = SessionStatus.PARTIAL, masteredEndAyahId = 102, newAyahCount = 3,
            correctionCount = 1, updatedAt = t0.plusSeconds(30)
        ))
        val got = records.getBySession(sid)!!
        assertEquals(id, got.id)
        assertEquals(SessionStatus.PARTIAL, got.reportStatus)
        assertEquals(1, got.correctionCount)
        assertEquals(t0.plusSeconds(30), got.updatedAt)
    }

    @Test
    fun master_newAyat_countsAllAndMakesThemMastered() = runBlocking {
        val g = newGoal()
        val sid = newSessions(g, 1).single()
        val rid = records.insert(record(sid))
        val n = ayah.master(g.userId, g.id, rid, listOf(100, 101, 102), t0)
        assertEquals(3, n)
        assertEquals(listOf(100, 101, 102), masteredIds(g.userId))
        assertEquals(3, db.memorizedAyahDao().getByRecord(rid).size)
    }

    @Test
    fun master_alreadyMastered_isNotCountedTwice_andKeepsOriginalRow() = runBlocking {
        val g = newGoal()
        val (s1, s2) = newSessions(g, 2)
        val r1 = records.insert(record(s1))
        ayah.master(g.userId, g.id, r1, listOf(100, 101), t0)
        val r2 = records.insert(record(s2, start = 101, end = 103))
        val n = ayah.master(g.userId, g.id, r2, listOf(101, 102, 103), t0.plusSeconds(10))
        assertEquals(2, n)                                   // hanya 102 dan 103 yang baru
        assertEquals(listOf(100, 101, 102, 103), masteredIds(g.userId))
        val row101 = db.memorizedAyahDao().getByAyahIds(g.userId, listOf(101)).single()
        assertEquals(r1, row101.recordId)                    // baris asli tidak diubah
        assertEquals(t0.toEpochMilli(), row101.masteredAt)
    }

    @Test
    fun master_emptyAndDuplicateIds() = runBlocking {
        val g = newGoal()
        val sid = newSessions(g, 1).single()
        val rid = records.insert(record(sid))
        assertEquals(0, ayah.master(g.userId, g.id, rid, emptyList(), t0))
        assertEquals(2, ayah.master(g.userId, g.id, rid, listOf(100, 100, 101), t0))
    }

    @Test
    fun revoke_thenMasterAgain_revivesSameRow_withoutUniqueViolation() = runBlocking {
        val g = newGoal()
        val (s1, s2) = newSessions(g, 2)
        val r1 = records.insert(record(s1))
        ayah.master(g.userId, g.id, r1, listOf(100, 101, 102), t0)

        ayah.revoke(r1, listOf(101, 102), t0.plusSeconds(5))
        assertEquals(listOf(100), masteredIds(g.userId))
        val revoked = db.memorizedAyahDao().getByAyahIds(g.userId, listOf(101)).single()
        assertEquals("REVOKED", revoked.status)
        assertEquals(t0.plusSeconds(5).toEpochMilli(), revoked.revokedAt)

        val r2 = records.insert(record(s2))
        val n = ayah.master(g.userId, g.id, r2, listOf(101, 102), t0.plusSeconds(20))
        assertEquals(2, n)
        assertEquals(listOf(100, 101, 102), masteredIds(g.userId))
        val revived = db.memorizedAyahDao().getByAyahIds(g.userId, listOf(101)).single()
        assertEquals(revoked.id, revived.id)                 // baris yang sama, bukan baris baru
        assertEquals("MASTERED", revived.status)
        assertNull(revived.revokedAt)
        assertEquals(r2, revived.recordId)
        assertEquals(t0.plusSeconds(20).toEpochMilli(), revived.masteredAt)
    }

    @Test
    fun revoke_onlyAffectsGivenRecordAndAyat() = runBlocking {
        val g = newGoal()
        val (s1, s2) = newSessions(g, 2)
        val r1 = records.insert(record(s1))
        val r2 = records.insert(record(s2))
        ayah.master(g.userId, g.id, r1, listOf(100, 101), t0)
        ayah.master(g.userId, g.id, r2, listOf(102, 103), t0)
        ayah.revoke(r1, listOf(101, 102, 103), t0.plusSeconds(1)) // 102 dan 103 milik r2
        assertEquals(listOf(100, 102, 103), masteredIds(g.userId))
        ayah.revoke(r1, emptyList(), t0)                           // tidak melakukan apa pun
        assertEquals(listOf(100, 102, 103), masteredIds(g.userId))
    }

    @Test
    fun sessionReported_writesEventWithRecordAndStatuses() = runBlocking {
        val g = newGoal()
        val sid = newSessions(g, 2).first()
        val rid = records.insert(record(sid, SessionStatus.PARTIAL, 100, 102, 3))
        ayah.master(g.userId, g.id, rid, listOf(100, 101, 102), t0)
        val rec = records.getBySession(sid)!!

        recorder.sessionReported(g, rec, SessionStatus.NOTIFIED, newAyahDelta = 3, corrected = false)

        val e = progress.getByGoal(g.id).single()
        assertEquals(ProgressEventType.SESSION_REPORTED, e.type)
        assertEquals(sid, e.sessionId)
        assertEquals(rid, e.recordId)
        assertEquals("NOTIFIED", e.prevStatus)
        assertEquals("PARTIAL", e.newStatus)
        assertEquals(3, e.newAyahDelta)
        assertEquals(3, e.memorizedTotal)
        assertEquals(7, e.remainingAyah)
        assertNotNull(e.eventAt)
    }

    @Test
    fun sessionReported_correction_usesCorrectedType_andNegativeDelta() = runBlocking {
        val g = newGoal()
        val sid = newSessions(g, 1).single()
        val rid = records.insert(record(sid))
        ayah.master(g.userId, g.id, rid, listOf(100, 101, 102, 103, 104), t0)
        ayah.revoke(rid, listOf(103, 104), t0.plusSeconds(1))
        val rec = records.getBySession(sid)!!.copy(reportStatus = SessionStatus.PARTIAL)

        recorder.sessionReported(g, rec, SessionStatus.COMPLETED, newAyahDelta = -2, corrected = true)

        val e = progress.getByGoal(g.id).single()
        assertEquals(ProgressEventType.REPORT_CORRECTED, e.type)
        assertEquals(-2, e.newAyahDelta)
        assertEquals("COMPLETED", e.prevStatus)
        assertEquals("PARTIAL", e.newStatus)
        assertEquals(3, e.memorizedTotal)
    }
}
