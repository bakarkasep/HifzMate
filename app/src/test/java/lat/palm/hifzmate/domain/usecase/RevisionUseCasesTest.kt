package lat.palm.hifzmate.domain.usecase

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.RevisionRepository
import lat.palm.hifzmate.domain.repository.TransactionRunner
import org.junit.Assert.*
import org.junit.Test

class RevisionUseCasesTest {

    private val zone = ZoneId.of("Asia/Jakarta")
    private var now: Instant = LocalDateTime.of(2026, 3, 10, 9, 0).atZone(zone).toInstant()

    private val clock = object : Clock {
        override fun now(): Instant = now
    }

    private val tx = object : TransactionRunner {
        override suspend fun <T> run(block: suspend () -> T): T = block()
    }

    private class FakeRevisions : RevisionRepository {
        val rows = mutableListOf<RevisionItem>()
        private var nextId = 1L

        override suspend fun insertAll(items: List<RevisionItem>): List<Long> =
            items.map { item ->
                val id = nextId++
                rows += item.copy(id = id)
                id
            }

        override suspend fun getById(id: Long) = rows.firstOrNull { it.id == id }

        override suspend fun getPending(userId: Long) =
            rows.filter { it.userId == userId && it.status == RevisionStatus.PENDING }
                .sortedWith(compareBy({ it.scheduledDate }, { it.stage }, { it.id }))

        override suspend fun getByDate(userId: Long, date: LocalDate) =
            rows.filter { it.userId == userId && it.scheduledDate == date }

        override suspend fun getDone(userId: Long, limit: Int) =
            rows.filter { it.userId == userId && it.status == RevisionStatus.DONE }.take(limit)

        override suspend fun markDone(id: Long, at: Instant) {
            val i = rows.indexOfFirst { it.id == id }
            rows[i] = rows[i].copy(status = RevisionStatus.DONE, completedAt = at)
        }
    }

    private val goal = MemorizationGoal(
        id = 7L, userId = 3L, previousGoalId = null, title = "Juz 30",
        startJuz = 30, endJuz = 30, startAyahId = 1, endAyahId = 100,
        startDate = LocalDate.of(2026, 3, 1), deadlineDate = LocalDate.of(2026, 9, 1),
        totalAyah = 100, totalWeight = 300.0, capacityPerSession = null,
        status = GoalStatus.ACTIVE, calcVersion = 1, isUnrealistic = false,
        reminderConfigured = true, createdAt = now, updatedAt = now, completedAt = null
    )

    private var activeGoal: MemorizationGoal? = goal
    private val existing = 1..6236
    private val repo = FakeRevisions()

    private fun create() = CreateRevisionPlanUseCase(
        getActiveGoal = { activeGoal },
        ayahExists = { it in existing },
        revisions = repo,
        transactionRunner = tx,
        clock = clock,
        zone = zone
    )

    private fun complete() = CompleteRevisionUseCase(repo, tx, clock)

    @Test
    fun `satu baris per jeda, tahap berurutan, tanggal dihitung dari hari ini`() = runBlocking {
        val r = create()(10, 20, setOf(RevisionInterval.D30, RevisionInterval.D1, RevisionInterval.D7))
        r as CreateRevisionResult.Created
        assertEquals(listOf(1, 2, 3), r.items.map { it.stage })
        assertEquals(
            listOf(LocalDate.of(2026, 3, 11), LocalDate.of(2026, 3, 17), LocalDate.of(2026, 4, 9)),
            r.items.map { it.scheduledDate }
        )
        assertTrue(r.items.all { it.status == RevisionStatus.PENDING && it.id > 0 })
        assertTrue(r.items.all { it.userId == 3L && it.goalId == 7L })
        assertEquals(3, repo.rows.size)
    }

    @Test
    fun `rentang tidak harus sudah dikuasai dan boleh lintas surah`() = runBlocking {
        val r = create()(5, 400, setOf(RevisionInterval.D3))
        assertTrue(r is CreateRevisionResult.Created)
    }

    @Test
    fun `baseDate eksplisit dipakai`() = runBlocking {
        val r = create()(1, 2, setOf(RevisionInterval.D1), baseDate = LocalDate.of(2026, 1, 31))
        r as CreateRevisionResult.Created
        assertEquals(LocalDate.of(2026, 2, 1), r.items.single().scheduledDate)
    }

    @Test
    fun `ditolak tanpa jeda, rentang terbalik, tanpa target aktif, ayat tidak ada, dan tidak menulis apa pun`() = runBlocking {
        fun err(r: CreateRevisionResult) = (r as CreateRevisionResult.Rejected).error

        assertEquals(RevisionError.NO_INTERVAL_SELECTED, err(create()(1, 2, emptySet())))
        assertEquals(RevisionError.INVALID_RANGE, err(create()(5, 4, setOf(RevisionInterval.D1))))
        assertEquals(RevisionError.AYAH_NOT_FOUND, err(create()(1, 7000, setOf(RevisionInterval.D1))))
        assertEquals(RevisionError.AYAH_NOT_FOUND, err(create()(0, 5, setOf(RevisionInterval.D1))))
        activeGoal = null
        assertEquals(RevisionError.NO_ACTIVE_GOAL, err(create()(1, 2, setOf(RevisionInterval.D1))))
        assertTrue(repo.rows.isEmpty())
    }

    @Test
    fun `selesai mengubah status dan mencatat waktu, kedua kali ditolak`() = runBlocking {
        val created = create()(1, 5, setOf(RevisionInterval.D1)) as CreateRevisionResult.Created
        val id = created.items.single().id

        now = now.plusSeconds(3600)
        val done = complete()(id) as CompleteRevisionResult.Completed
        assertEquals(RevisionStatus.DONE, done.item.status)
        assertEquals(now, done.item.completedAt)
        assertEquals(RevisionStatus.DONE, repo.getById(id)!!.status)

        val again = complete()(id) as CompleteRevisionResult.Rejected
        assertEquals(RevisionError.ALREADY_DONE, again.error)
        val missing = complete()(999L) as CompleteRevisionResult.Rejected
        assertEquals(RevisionError.ITEM_NOT_FOUND, missing.error)
    }

    @Test
    fun `murajaah lama tetap ada saat target diganti`() = runBlocking {
        create()(1, 5, setOf(RevisionInterval.D1, RevisionInterval.D3))
        activeGoal = goal.copy(id = 8L, status = GoalStatus.ACTIVE)
        assertEquals(2, repo.getPending(3L).size)
    }
}
