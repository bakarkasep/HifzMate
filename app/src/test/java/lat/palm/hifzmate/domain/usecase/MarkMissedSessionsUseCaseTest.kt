package lat.palm.hifzmate.domain.usecase

import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class MarkMissedSessionsUseCaseTest {

    private val now = Instant.parse(
        "2026-01-05T05:30:00Z"
    )

    private val storedSessions =
        mutableListOf<MemorizationSession>()

    private val historyIds = mutableListOf<Long>()

    private val events = mutableListOf<String>()

    private var duplicateCandidates = false

    private val clock = object : Clock {

        override fun now(): Instant = now
    }

    private val transactionRunner =
        object : TransactionRunner {

            override suspend fun <T> run(
                block: suspend () -> T
            ): T {

                events.add("transaction_start")

                try {
                    return block()
                } finally {
                    events.add("transaction_end")
                }
            }
        }

    private val repository = object : SessionRepository {

        override suspend fun insertAll(
            sessions: List<MemorizationSession>
        ): List<Long> {

            storedSessions.addAll(sessions)

            return sessions.map { it.id }
        }

        override suspend fun getById(
            id: Long
        ): MemorizationSession? {

            return storedSessions.find {
                it.id == id
            }
        }

        override suspend fun existingByKey(
            goalId: Long
        ): Map<Pair<LocalDate, Long>, ExistingSession> {

            return emptyMap()
        }

        override suspend fun supersedeFuture(
            goalId: Long,
            now: Instant
        ) {}

        override suspend fun getOpenPastWindow(
            now: Instant
        ): List<MemorizationSession> {

            // Sengaja mengembalikan seluruh sesi untuk
            // menguji validasi di dalam use case.

            val candidates = storedSessions.toList()

            return if (duplicateCandidates) {
                candidates + candidates
            } else {
                candidates
            }
        }

        override suspend fun getNextSessions(
            now: Instant,
            limit: Int
        ): List<MemorizationSession> {

            return emptyList()
        }

        override suspend fun updateStatus(
            sessionId: Long,
            status: SessionStatus,
            now: Instant
        ) {

            val index = storedSessions.indexOfFirst {
                it.id == sessionId
            }

            storedSessions[index] =
                storedSessions[index].copy(
                    status = status,
                    updatedAt = now
                )

            events.add("update")
        }
    }

    private val useCase = MarkMissedSessionsUseCase(
        sessions = repository,
        transactionRunner = transactionRunner,
        clock = clock,
        recordSessionMissed = { session, _ ->

            historyIds.add(session.id)

            events.add("history")
        }
    )

    private fun session(
        id: Long = 1L,
        goalId: Long = 1L,
        status: SessionStatus = SessionStatus.SCHEDULED,
        end: Instant = now.minusSeconds(60)
    ): MemorizationSession {

        return MemorizationSession(
            id = id,
            goalId = goalId,
            sessionDate = LocalDate.of(2026, 1, 5),
            scheduleId = 100L,
            scheduleLabel = "Hafalan",
            startAyahId = 1,
            endAyahId = 5,
            plannedAyahCount = 5,
            plannedWeight = 15.0,
            scheduledAt = end.minusSeconds(1800),
            windowEndAt = end,
            status = status,
            calcVersion = 1,
            createdAt = end.minusSeconds(3600),
            updatedAt = end.minusSeconds(3600)
        )
    }

    @Test
    fun markExpiredScheduledSession() = runBlocking {

        storedSessions.add(session())

        val result = useCase()

        assertEquals(1, result.missedCount)

        assertEquals(
            SessionStatus.MISSED,
            storedSessions.first().status
        )

        assertEquals(
            now,
            storedSessions.first().updatedAt
        )

        assertEquals(
            listOf(1L),
            historyIds
        )
    }

    @Test
    fun markExpiredNotifiedSession() = runBlocking {

        storedSessions.add(
            session(
                status = SessionStatus.NOTIFIED
            )
        )

        val result = useCase()

        assertEquals(1, result.missedCount)

        assertEquals(
            SessionStatus.MISSED,
            storedSessions.first().status
        )
    }

    @Test
    fun keepSessionWithOpenWindow() = runBlocking {

        storedSessions.add(
            session(
                end = now.plusSeconds(1800)
            )
        )

        val result = useCase()

        assertEquals(0, result.missedCount)

        assertEquals(
            SessionStatus.SCHEDULED,
            storedSessions.first().status
        )
    }

    @Test
    fun keepSessionAtExactDeadline() = runBlocking {

        storedSessions.add(
            session(end = now)
        )

        val result = useCase()

        assertEquals(0, result.missedCount)
    }

    @Test
    fun keepClosedSessions() = runBlocking {

        val statuses = listOf(
            SessionStatus.COMPLETED,
            SessionStatus.PARTIAL,
            SessionStatus.FAILED,
            SessionStatus.MISSED,
            SessionStatus.SUPERSEDED
        )

        statuses.forEachIndexed { index, status ->

            storedSessions.add(
                session(
                    id = index + 1L,
                    status = status
                )
            )
        }

        val result = useCase()

        assertEquals(0, result.missedCount)

        assertEquals(
            statuses,
            storedSessions.map { it.status }
        )

        assertTrue(historyIds.isEmpty())
    }

    @Test
    fun returnAffectedGoalIds() = runBlocking {

        storedSessions.add(
            session(id = 1L, goalId = 10L)
        )

        storedSessions.add(
            session(id = 2L, goalId = 10L)
        )

        storedSessions.add(
            session(id = 3L, goalId = 20L)
        )

        val result = useCase()

        assertEquals(
            listOf(1L, 2L, 3L),
            result.sessionIds
        )

        assertEquals(
            setOf(10L, 20L),
            result.affectedGoalIds
        )
    }

    @Test
    fun repeatedExecutionDoesNotDuplicateHistory() = runBlocking {

        storedSessions.add(session())

        val first = useCase()
        val second = useCase()

        assertEquals(1, first.missedCount)
        assertEquals(0, second.missedCount)

        assertEquals(
            listOf(1L),
            historyIds
        )
    }

    @Test
    fun duplicateCandidatesProcessedOnce() = runBlocking {

        storedSessions.add(session())

        duplicateCandidates = true

        val result = useCase()

        assertEquals(1, result.missedCount)

        assertEquals(
            listOf(1L),
            historyIds
        )
    }

    @Test
    fun updateAndHistoryInsideTransaction() = runBlocking {

        storedSessions.add(session())

        useCase()

        assertEquals(
            listOf(
                "transaction_start",
                "update",
                "history",
                "transaction_end"
            ),
            events
        )
    }

    @Test
    fun handleEmptySessions() = runBlocking {

        val result = useCase()

        assertEquals(0, result.missedCount)

        assertTrue(
            result.affectedGoalIds.isEmpty()
        )

        assertTrue(historyIds.isEmpty())
    }
}