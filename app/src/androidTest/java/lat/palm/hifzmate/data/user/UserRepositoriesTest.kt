package lat.palm.hifzmate.data.user

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.data.user.repository.RoomGoalRepository
import lat.palm.hifzmate.data.user.repository.RoomReminderScheduleRepository
import lat.palm.hifzmate.data.user.repository.RoomSessionRepository
import lat.palm.hifzmate.data.user.repository.RoomUserSettingsRepository
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.ScheduleSource
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.repository.Clock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserRepositoriesTest {

    private class FixedClock(var instant: Instant) : Clock {
        override fun now(): Instant = instant
    }

    private val t0 = Instant.parse("2026-12-22T00:00:00Z")
    private val clock = FixedClock(t0)

    private lateinit var db: HifzMateUserDatabase
    private lateinit var settings: RoomUserSettingsRepository
    private lateinit var goals: RoomGoalRepository
    private lateinit var schedules: RoomReminderScheduleRepository
    private lateinit var sessions: RoomSessionRepository

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, HifzMateUserDatabase::class.java).build()
        settings = RoomUserSettingsRepository(db.userProfileDao(), clock)
        goals = RoomGoalRepository(db.goalDao(), db.userProfileDao())
        schedules = RoomReminderScheduleRepository(db.reminderScheduleDao(), db.goalDao(), clock)
        sessions = RoomSessionRepository(db.sessionDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun newGoal(): Long {
        val userId = settings.currentUserId()
        return goals.insert(
            MemorizationGoal(
                id = 0, userId = userId, previousGoalId = null, title = "Juz 30",
                startJuz = 30, endJuz = 30, startAyahId = 5673, endAyahId = 6236,
                startDate = LocalDate.parse("2026-12-22"),
                deadlineDate = LocalDate.parse("2027-03-01"),
                totalAyah = 564, totalWeight = 3456.0, capacityPerSession = 12.5,
                status = GoalStatus.ACTIVE, calcVersion = 1, isUnrealistic = false,
                reminderConfigured = false, createdAt = t0, updatedAt = t0, completedAt = null
            )
        )
    }

    private fun session(goalId: Long, scheduleId: Long, date: String, at: Instant, end: Instant,
                        status: SessionStatus) = MemorizationSession(
        id = 0, goalId = goalId, sessionDate = LocalDate.parse(date), scheduleId = scheduleId,
        scheduleLabel = "Subuh", startAyahId = 1, endAyahId = 5, plannedAyahCount = 5,
        plannedWeight = 20.5, scheduledAt = at, windowEndAt = end, status = status,
        calcVersion = 1, createdAt = t0, updatedAt = t0
    )

    @Test
    fun settings_createsProfileOnce_andSavesLocationAndMethod() = runBlocking {
        val first = settings.get()
        assertNull(first.location)
        assertEquals("KEMENAG", first.prayerMethodKey)

        settings.saveLocation(GeoLocation(-6.9, 107.6, ZoneId.of("Asia/Jakarta"), "Bandung"))
        settings.saveMethod("MWL")
        val again = settings.get()
        assertEquals("Bandung", again.location!!.cityName)
        assertEquals("MWL", again.prayerMethodKey)
        assertEquals(settings.currentUserId(), settings.currentUserId())
    }

    @Test
    fun goal_fractionalCapacity_isStored_andActiveLookupWorks() = runBlocking {
        assertNull(goals.getActive())
        val id = newGoal()
        val g = goals.getById(id)!!
        assertEquals(12.5, g.capacityPerSession!!, 0.0)
        assertEquals(id, goals.getActive()!!.id)

        goals.markCompleted(id, t0.plusSeconds(60))
        assertNull(goals.getActive())
        assertEquals(GoalStatus.COMPLETED, goals.getById(id)!!.status)
        assertNotNull(goals.getById(id)!!.completedAt)
    }

    @Test
    fun ensureDefaults_insertsTwo_once_andDoesNotResurrectDeleted() = runBlocking {
        val goalId = newGoal()
        schedules.ensureDefaults(goalId)
        schedules.ensureDefaults(goalId)
        val all = schedules.getAll(goalId)
        assertEquals(listOf("Subuh", "Isya"), all.map { it.label })
        assertTrue(all.all { it.source == ScheduleSource.DEFAULT })

        all.forEach { schedules.softDelete(it.id, t0) }
        assertEquals(0, schedules.getAll(goalId).size)
        schedules.ensureDefaults(goalId)           // tidak boleh menghidupkan lagi
        assertEquals(0, schedules.getAll(goalId).size)

        schedules.restoreDefaults(goalId)          // ini yang boleh
        assertEquals(listOf("Subuh", "Isya"), schedules.getAll(goalId).map { it.label })
        assertEquals(2, schedules.countEnabled(goalId))
    }

    @Test
    fun markConfigured_andCopyActiveSchedules() = runBlocking {
        val a = newGoal()
        schedules.ensureDefaults(a)
        val toDelete = schedules.getAll(a).first()
        schedules.softDelete(toDelete.id, t0)
        schedules.markConfigured(a)
        assertEquals(true, goals.getById(a)!!.reminderConfigured)

        val b = newGoal()
        schedules.copyActiveSchedules(a, b)
        assertEquals(listOf("Isya"), schedules.getAll(b).map { it.label })
        assertEquals(b, schedules.getAll(b).single().goalId)
    }

    @Test
    fun openPastWindow_findsScheduledAndNotified_notFinishedOnes() = runBlocking {
        val goalId = newGoal()
        schedules.ensureDefaults(goalId)
        val sid = schedules.getAll(goalId).first().id
        val past = t0.minusSeconds(7200)
        val pastEnd = t0.minusSeconds(3600)
        sessions.insertAll(listOf(
            session(goalId, sid, "2026-12-20", past, pastEnd, SessionStatus.SCHEDULED),
            session(goalId, sid, "2026-12-19", past, pastEnd, SessionStatus.NOTIFIED),
            session(goalId, sid, "2026-12-18", past, pastEnd, SessionStatus.COMPLETED),
            session(goalId, sid, "2026-12-17", past, pastEnd, SessionStatus.MISSED)
        ))
        val open = sessions.getOpenPastWindow(t0)
        assertEquals(
            setOf(SessionStatus.SCHEDULED, SessionStatus.NOTIFIED),
            open.map { it.status }.toSet()
        )
        assertEquals(2, open.size)
    }

    @Test
    fun supersedeFuture_onlyTouchesUnansweredFutureSessions() = runBlocking {
        val goalId = newGoal()
        schedules.ensureDefaults(goalId)
        val sid = schedules.getAll(goalId).first().id
        val future = t0.plusSeconds(86_400)
        val ids = sessions.insertAll(listOf(
            session(goalId, sid, "2026-12-23", future, future.plusSeconds(3600), SessionStatus.SCHEDULED),
            session(goalId, sid, "2026-12-24", future, future.plusSeconds(3600), SessionStatus.COMPLETED),
            session(goalId, sid, "2026-12-21", t0.minusSeconds(86_400), t0.minusSeconds(80_000), SessionStatus.SCHEDULED)
        ))
        sessions.supersedeFuture(goalId, t0)
        assertEquals(SessionStatus.SUPERSEDED, sessions.getById(ids[0])!!.status)
        assertEquals(SessionStatus.COMPLETED, sessions.getById(ids[1])!!.status)
        assertEquals(SessionStatus.SCHEDULED, sessions.getById(ids[2])!!.status)
    }

    @Test
    fun updateStatus_andExistingByKey_prefersNonSuperseded() = runBlocking {
        val goalId = newGoal()
        schedules.ensureDefaults(goalId)
        val sid = schedules.getAll(goalId).first().id
        val at = t0.plusSeconds(3600)
        val ids = sessions.insertAll(listOf(
            session(goalId, sid, "2026-12-23", at, at.plusSeconds(3600), SessionStatus.SCHEDULED),
            session(goalId, sid, "2026-12-23", at, at.plusSeconds(3600), SessionStatus.SCHEDULED)
        ))
        sessions.updateStatus(ids[1], SessionStatus.SUPERSEDED, t0)
        val map = sessions.existingByKey(goalId)
        val key = LocalDate.parse("2026-12-23") to sid
        assertEquals(1, map.size)
        assertEquals(ids[0], map.getValue(key).id)
        assertEquals(SessionStatus.SCHEDULED, map.getValue(key).status)
    }
}
