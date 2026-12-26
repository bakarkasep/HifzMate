package lat.palm.hifzmate.data.user

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.data.user.repository.RoomGoalRepository
import lat.palm.hifzmate.data.user.repository.RoomRevisionRepository
import lat.palm.hifzmate.data.user.repository.RoomUserSettingsRepository
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.RevisionItem
import lat.palm.hifzmate.domain.model.RevisionStatus
import lat.palm.hifzmate.domain.repository.Clock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RevisionDataTest {

    private class FixedClock(val instant: Instant) : Clock {
        override fun now(): Instant = instant
    }

    private val t0 = Instant.parse("2026-12-26T00:00:00Z")
    private lateinit var db: HifzMateUserDatabase
    private lateinit var repo: RoomRevisionRepository
    private lateinit var goals: RoomGoalRepository
    private lateinit var settings: RoomUserSettingsRepository

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, HifzMateUserDatabase::class.java).build()
        val clock = FixedClock(t0)
        settings = RoomUserSettingsRepository(db.userProfileDao(), clock)
        goals = RoomGoalRepository(db.goalDao(), db.userProfileDao())
        repo = RoomRevisionRepository(db.revisionDao())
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
            startDate = LocalDate.parse("2026-12-26"), deadlineDate = LocalDate.parse("2027-01-31"),
            totalAyah = 10, totalWeight = 100.0, capacityPerSession = null,
            status = GoalStatus.ACTIVE, calcVersion = 4, isUnrealistic = false,
            reminderConfigured = false, createdAt = t0, updatedAt = t0, completedAt = null
        )
        return draft.copy(id = goals.insert(draft))
    }

    private fun item(goal: MemorizationGoal, date: String, stage: Int) = RevisionItem(
        userId = goal.userId, goalId = goal.id, sourceSessionId = null,
        startAyahId = 100, endAyahId = 105, scheduledDate = LocalDate.parse(date),
        stage = stage, status = RevisionStatus.PENDING, createdAt = t0
    )

    @Test
    fun insertAll_getPending_urutTanggalLaluTahap_dan_roundTrip() = runBlocking {
        val goal = newGoal()
        val ids = repo.insertAll(
            listOf(item(goal, "2027-01-25", 2), item(goal, "2026-12-27", 1), item(goal, "2027-01-02", 3))
        )
        assertEquals(3, ids.size)

        val pending = repo.getPending(goal.userId)
        assertEquals(listOf("2026-12-27", "2027-01-02", "2027-01-25"), pending.map { it.scheduledDate.toString() })
        assertEquals(ids[1], pending.first().id)
        assertEquals(RevisionStatus.PENDING, pending.first().status)
        assertNull(pending.first().completedAt)
        assertEquals(LocalDate.parse("2026-12-27"), repo.getByDate(goal.userId, LocalDate.parse("2026-12-27")).single().scheduledDate)
    }

    @Test
    fun markDone_memindahkanKeDaftarSelesai_danMencatatWaktu() = runBlocking {
        val goal = newGoal()
        val ids = repo.insertAll(listOf(item(goal, "2026-12-27", 1), item(goal, "2027-01-02", 2)))
        val at = t0.plusSeconds(120)
        repo.markDone(ids[0], at)

        assertEquals(1, repo.getPending(goal.userId).size)
        val done = repo.getDone(goal.userId, 10).single()
        assertEquals(RevisionStatus.DONE, done.status)
        assertEquals(at.toEpochMilli(), done.completedAt!!.toEpochMilli())
        assertNotNull(repo.getById(ids[0]))
        assertNull(repo.getById(9999L))
    }
}
