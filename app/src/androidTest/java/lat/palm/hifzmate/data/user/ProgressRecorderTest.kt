package lat.palm.hifzmate.data.user

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.data.user.entity.MemorizedAyahEntity
import lat.palm.hifzmate.data.user.entity.MemorizationRecordEntity
import lat.palm.hifzmate.data.user.progress.ProgressRecorder
import lat.palm.hifzmate.data.user.repository.RoomGoalRepository
import lat.palm.hifzmate.data.user.repository.RoomProgressRepository
import lat.palm.hifzmate.data.user.repository.RoomReminderScheduleRepository
import lat.palm.hifzmate.data.user.repository.RoomSessionRepository
import lat.palm.hifzmate.data.user.repository.RoomUserSettingsRepository
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.Plan
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.repository.Clock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressRecorderTest {

    private class FixedClock(val instant: Instant) : Clock {
        override fun now(): Instant = instant
    }

    private val t0 = Instant.parse("2026-12-22T00:00:00Z")
    private lateinit var db: HifzMateUserDatabase
    private lateinit var recorder: ProgressRecorder
    private lateinit var progress: RoomProgressRepository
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
        recorder = ProgressRecorder(progress, goals, db.sessionDao(), db.memorizedAyahDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun newGoal(): MemorizationGoal {
        val userId = settings.currentUserId()
        val draft = MemorizationGoal(
            id = 0, userId = userId, previousGoalId = null, title = "Contoh",
            startJuz = 30, endJuz = 30, startAyahId = 100, endAyahId = 109,
            startDate = LocalDate.parse("2026-12-22"), deadlineDate = LocalDate.parse("2027-01-31"),
            totalAyah = 10, totalWeight = 100.0, capacityPerSession = null,
            status = GoalStatus.ACTIVE, calcVersion = 4, isUnrealistic = false,
            reminderConfigured = false, createdAt = t0, updatedAt = t0, completedAt = null
        )
        return draft.copy(id = goals.insert(draft))
    }

    private fun session(goalId: Long, scheduleId: Long, weight: Double, status: SessionStatus,
                        windowEnd: Instant) = MemorizationSession(
        id = 0, goalId = goalId, sessionDate = LocalDate.parse("2026-12-23"), scheduleId = scheduleId,
        scheduleLabel = "Subuh", startAyahId = 100, endAyahId = 101, plannedAyahCount = 2,
        plannedWeight = weight, scheduledAt = windowEnd.minusSeconds(3600), windowEndAt = windowEnd,
        status = status, calcVersion = 4, createdAt = t0, updatedAt = t0
    )

    private suspend fun seedSessions(goalId: Long): List<Long> {
        schedules.ensureDefaults(goalId)
        val sid = schedules.getAll(goalId).first().id
        val future = t0.plusSeconds(86_400)
        return sessions.insertAll(listOf(
            session(goalId, sid, 30.0, SessionStatus.SCHEDULED, future),
            session(goalId, sid, 50.0, SessionStatus.NOTIFIED, future),
            session(goalId, sid, 99.0, SessionStatus.COMPLETED, future),          // tidak dihitung
            session(goalId, sid, 77.0, SessionStatus.SCHEDULED, t0.minusSeconds(60)) // jendela lewat
        ))
    }

    private suspend fun master(goal: MemorizationGoal, ayahIds: List<Int>) {
        val recordId = db.recordDao().insert(
            MemorizationRecordEntity(
                sessionId = seedSessions(goal.id).first(),
                reportStatus = "SUCCESS",
                newAyahCount = ayahIds.size,
                correctionCount = 0,
                reportedAt = t0.toEpochMilli(),
                updatedAt = t0.toEpochMilli()
            )
        )
        db.memorizedAyahDao().upsertAll(ayahIds.map {
            MemorizedAyahEntity(
                userId = goal.userId, ayahId = it, goalId = goal.id, recordId = recordId,
                status = "MASTERED", masteredAt = t0.toEpochMilli()
            )
        })
    }

    @Test
    fun goalCreated_usesOpenSessionsOnly() = runBlocking {
        val g = newGoal()
        seedSessions(g.id)
        recorder.goalCreated(g, listOf(1, 2, 3))
        val e = progress.getByGoal(g.id).single()
        assertEquals(ProgressEventType.GOAL_CREATED, e.type)
        assertEquals(2, e.remainingSessions)               // hanya SCHEDULED dan NOTIFIED yang belum lewat
        assertEquals(40.0, e.idealWeight, 0.0)             // (30 + 50) / 2
        assertEquals(10, e.remainingAyah)                  // belum ada yang dikuasai
        assertEquals(0, e.memorizedTotal)
        assertEquals(4, e.calcVersion)
        assertEquals("3 ayat dilewati", e.note)
        assertEquals(0, e.newAyahDelta)
    }

    @Test
    fun goalChanged_isRecordedOnNewGoal_withOldGoalInNote() = runBlocking {
        val old = newGoal()
        val new = newGoal()
        recorder.goalChanged(old.copy(status = GoalStatus.ARCHIVED), new, emptyList())
        assertEquals(emptyList<Any>(), progress.getByGoal(old.id))
        val e = progress.getByGoal(new.id).single()
        assertEquals(ProgressEventType.GOAL_CHANGED, e.type)
        assertEquals("target sebelumnya #${old.id}", e.note)
        assertEquals(0.0, e.idealWeight, 0.0)              // belum ada sesi
        assertEquals(0, e.remainingSessions)
    }

    @Test
    fun planRecalculated_usesVerseListAndMasteredCount() = runBlocking {
        val g = newGoal()
        master(g, listOf(100, 101, 102))
        val remaining = listOf(Verse(103, 4.0), Verse(104, 6.0), Verse(105, 5.0))
        recorder.planRecalculated(g, remaining, Plan.NoTimeLeft)
        val e = progress.getByGoal(g.id).single()
        assertEquals(ProgressEventType.PLAN_RECALCULATED, e.type)
        assertEquals(3, e.memorizedTotal)
        assertEquals(3, e.remainingAyah)                   // ukuran daftar ayat tersisa
        assertEquals(2, e.remainingSessions)
        assertEquals(7.5, e.idealWeight, 0.0)              // 15.0 / 2
    }

    @Test
    fun goalCompleted_hasZeroRemaining() = runBlocking {
        val g = newGoal()
        master(g, (100..109).toList())
        recorder.goalCompleted(g.copy(status = GoalStatus.COMPLETED))
        val e = progress.getByGoal(g.id).single()
        assertEquals(ProgressEventType.GOAL_COMPLETED, e.type)
        assertEquals(10, e.memorizedTotal)
        assertEquals(0, e.remainingAyah)
        assertEquals(0, e.remainingSessions)
        assertEquals(0.0, e.idealWeight, 0.0)
    }

    @Test
    fun sessionMissed_linksSession_andUsesGivenTime() = runBlocking {
        val g = newGoal()
        val ids = seedSessions(g.id)
        val missed = sessions.getById(ids.last())!!         // yang jendelanya sudah lewat
        val at = t0.plusSeconds(5)
        recorder.sessionMissed(missed, at)
        val e = progress.getByGoal(g.id).single()
        assertEquals(ProgressEventType.SESSION_MISSED, e.type)
        assertEquals(missed.id, e.sessionId)
        assertEquals(at, e.eventAt)
        assertEquals(2, e.remainingSessions)
    }

    @Test
    fun sessionMissed_forUnknownGoal_isSkippedWithoutError() = runBlocking {
        val g = newGoal()
        val ids = seedSessions(g.id)
        val ghost = sessions.getById(ids.first())!!.copy(goalId = 99_999)
        recorder.sessionMissed(ghost, t0)
        assertNull(progress.getByGoal(g.id).firstOrNull())
    }
}
