package lat.palm.hifzmate.domain.usecase

import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.CancellationException
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.logic.FakeQuranReader
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import org.junit.Assert.*
import org.junit.Test

class ReportSessionResultUseCaseTest {
    private val start = Instant.parse("2026-12-23T01:00:00Z")
    private val date = LocalDate.of(2026, 12, 23)
    private var now = start.plusSeconds(60)
    private var goal: MemorizationGoal? = MemorizationGoal(
        id = 10L, userId = 20L, previousGoalId = null, title = "Target",
        startJuz = 1, endJuz = 1, startAyahId = 1, endAyahId = 10,
        startDate = date, deadlineDate = date.plusDays(3), totalAyah = 10,
        totalWeight = 43.0, capacityPerSession = null, status = GoalStatus.ACTIVE,
        calcVersion = 1, isUnrealistic = false, reminderConfigured = true,
        createdAt = start.minusSeconds(600), updatedAt = start, completedAt = null
    )
    private var session: MemorizationSession? = MemorizationSession(
        id = 30L, goalId = 10L, sessionDate = date, scheduleId = 40L,
        scheduleLabel = "Subuh", startAyahId = 1, endAyahId = 6,
        plannedAyahCount = 6, plannedWeight = 20.0, scheduledAt = start,
        windowEndAt = start.plusSeconds(3600), status = SessionStatus.SCHEDULED,
        calcVersion = 1, createdAt = start.minusSeconds(600), updatedAt = start
    )

    private data class AyahRow(val recordId: Long, val mastered: Boolean)
    private data class History(
        val record: MemorizationRecord,
        val previousStatus: SessionStatus,
        val delta: Int,
        val corrected: Boolean
    )

    private var record: MemorizationRecord? = null
    private val ayahs = mutableMapOf<Int, AyahRow>()
    private val history = mutableListOf<History>()
    private val events = mutableListOf<String>()
    private var inTransaction = false
    private var failAt: String? = null
    private var missingQuranId: Int? = null
    private var replanResult: RecalculatePlanResult = RecalculatePlanResult.Success(
        10L, Plan.NoTimeLeft, 2, true
    )
    private var replanException: Exception? = null
    private var cancelException: Exception? = null

    private fun masteredIds(): Set<Int> =
        ayahs.filterValues { it.mastered }.keys.toSet()

    private fun step(name: String) {
        check(inTransaction)
        events += name
        if (failAt == name) error("Simulasi gagal: $name")
    }

    private val transactionRunner = object : TransactionRunner {
        override suspend fun <T> run(block: suspend () -> T): T {
            check(!inTransaction)
            val oldSession = session
            val oldRecord = record
            val oldAyahs = ayahs.toMap()
            val oldHistory = history.toList()
            inTransaction = true
            events += "begin"
            try {
                val result = block()
                events += "commit"
                return result
            } catch (e: Throwable) {
                session = oldSession
                record = oldRecord
                ayahs.clear()
                ayahs.putAll(oldAyahs)
                history.clear()
                history.addAll(oldHistory)
                events += "rollback"
                throw e
            } finally {
                inTransaction = false
            }
        }
    }

    private val goals = object : GoalRepository {
        override suspend fun getActive() = goal?.takeIf { it.status == GoalStatus.ACTIVE }
        override suspend fun getById(id: Long) = goal?.takeIf { it.id == id }
        override suspend fun insert(goal: MemorizationGoal): Long = error("Bukan tugas laporan")
        override suspend fun archive(goalId: Long, now: Instant): Unit = error("Bukan tugas laporan")
        override suspend fun updateCalc(
            goalId: Long, calcVersion: Int, isUnrealistic: Boolean, now: Instant
        ): Unit = error("Bukan tugas laporan")
        override suspend fun markCompleted(goalId: Long, now: Instant): Unit =
            error("Target selesai ditangani RecalculatePlanUseCase")
    }

    private val sessions = object : SessionRepository {
        override suspend fun insertAll(sessions: List<MemorizationSession>): List<Long> =
            error("Bukan tugas laporan")
        override suspend fun getById(id: Long) = session?.takeIf { it.id == id }
        override suspend fun existingByKey(goalId: Long): Map<Pair<LocalDate, Long>, ExistingSession> =
            emptyMap()
        override suspend fun supersedeFuture(goalId: Long, now: Instant) {}
        override suspend fun getOpenPastWindow(now: Instant): List<MemorizationSession> = emptyList()
        override suspend fun getNextSessions(now: Instant, limit: Int): List<MemorizationSession> =
            emptyList()
        override suspend fun updateStatus(sessionId: Long, status: SessionStatus, now: Instant) {
            step("status")
            check(session?.id == sessionId)
            session = requireNotNull(session).copy(status = status, updatedAt = now)
        }
    }

    private val records = object : MemorizationRecordRepository {
        override suspend fun getBySession(sessionId: Long) =
            record?.takeIf { it.sessionId == sessionId }
        override suspend fun insert(record: MemorizationRecord): Long {
            step("insert")
            check(this@ReportSessionResultUseCaseTest.record == null)
            this@ReportSessionResultUseCaseTest.record = record.copy(id = 50L)
            return 50L
        }
        override suspend fun update(record: MemorizationRecord) {
            step("updateRecord")
            check(this@ReportSessionResultUseCaseTest.record?.id == record.id)
            this@ReportSessionResultUseCaseTest.record = record
        }
    }

    private val memorizedAyahs = object : MemorizedAyahRepository {
        override suspend fun master(
            userId: Long, goalId: Long, recordId: Long, ayahIds: List<Int>, now: Instant
        ): Int {
            step("master")
            check(userId == 20L && goalId == 10L && record?.id == recordId)
            check(session?.status == record?.reportStatus)
            var added = 0
            for (id in ayahIds.distinct()) {
                if (ayahs[id]?.mastered != true) {
                    ayahs[id] = AyahRow(recordId, true)
                    added++
                }
            }
            return added
        }
        override suspend fun revoke(recordId: Long, ayahIds: List<Int>, now: Instant) {
            step("revoke")
            for (id in ayahIds) {
                val row = ayahs[id]
                if (row != null && row.recordId == recordId && row.mastered) {
                    ayahs[id] = row.copy(mastered = false)
                }
            }
        }
    }

    private val baseReader = FakeQuranReader()
    private val reader = object : QuranReader by baseReader {
        override suspend fun getAyahsInRange(startId: Int, endId: Int): List<QuranAyah> =
            baseReader.getAyahsInRange(startId, endId).filter { it.id != missingQuranId }
    }

    private val scheduler = object : ReminderScheduler {
        override suspend fun cancelForSession(sessionId: Long) {
            check(!inTransaction && sessionId == 30L)
            events += "cancel"
            cancelException?.let { throw it }
        }
        override suspend fun reschedule(goalId: Long): Unit = error("Tugas recalculator")
        override suspend fun rescheduleAll(): Unit = error("Tugas recalculator")
    }

    private val useCase = ReportSessionResultUseCase(
        goals = goals,
        sessions = sessions,
        records = records,
        memorizedAyahs = memorizedAyahs,
        quranReader = reader,
        transactionRunner = transactionRunner,
        clock = object : Clock { override fun now() = this@ReportSessionResultUseCaseTest.now },
        scheduler = scheduler,
        recalculatePlan = { goalId ->
            check(!inTransaction && goalId == 10L)
            events += "recalculate"
            replanException?.let { throw it }
            replanResult
        },
        getMasteredIds = { userId, startId, endId ->
            check(inTransaction && userId == 20L)
            masteredIds().filter { it in startId..endId }.toSet()
        },
        recordSessionReported = { goal, savedRecord, previousStatus, delta, corrected ->
            step("history")
            check(goal.id == 10L)
            check(savedRecord == record)
            check(session?.status == savedRecord.reportStatus)
            history += History(savedRecord, previousStatus, delta, corrected)
        }
    )

    private suspend fun report(
        input: SessionReport, note: String? = null
    ): ReportSessionResult.Reported =
        useCase(30L, input, note) as ReportSessionResult.Reported

    private fun assertRejected(result: ReportSessionResult, error: ReportError) {
        assertEquals(ReportSessionResult.Rejected(error), result)
        assertFalse(events.any { it in setOf("insert", "updateRecord", "status", "master", "revoke", "history", "cancel", "recalculate") })
    }

    @Test
    fun completedStoresReportAndMasteredAyahsBeforeFollowUp() = runBlocking {
        val result = report(SessionReport.Completed, "Lancar")
        assertEquals(ReportSessionResult.Reported(50L, SessionStatus.COMPLETED, 6, false), result)
        assertEquals((1..6).toSet(), masteredIds())
        assertEquals(6, record!!.newAyahCount)
        assertEquals("Lancar", record!!.note)
        assertEquals(0, record!!.correctionCount)
        assertEquals(now, record!!.reportedAt)
        assertEquals(now, record!!.updatedAt)
        assertEquals(History(record!!, SessionStatus.SCHEDULED, 6, false), history.single())
        assertEquals(
            listOf("begin", "insert", "status", "master", "updateRecord", "history", "commit", "cancel", "recalculate"),
            events
        )
    }

    @Test
    fun partialMayStartInMiddleOfSession() = runBlocking {
        val result = report(SessionReport.Partial(3, 5))
        assertEquals(SessionStatus.PARTIAL, result.sessionStatus)
        assertEquals(3, result.newlyMasteredCount)
        assertEquals(setOf(3, 4, 5), masteredIds())
        assertEquals(3, record!!.masteredStartAyahId)
        assertEquals(5, record!!.masteredEndAyahId)
    }

    @Test
    fun failedDoesNotMasterAyahsAndNoteIsOptional() = runBlocking {
        val result = report(SessionReport.Failed)
        assertEquals(SessionStatus.FAILED, result.sessionStatus)
        assertEquals(0, result.newlyMasteredCount)
        assertTrue(masteredIds().isEmpty())
        assertNull(record!!.masteredStartAyahId)
        assertNull(record!!.masteredEndAyahId)
        assertNull(record!!.note)
        assertEquals(0, history.single().delta)
        assertFalse(events.contains("master"))
    }

    @Test
    fun missedSessionMayBeReportedAfterWindow() = runBlocking {
        session = session!!.copy(status = SessionStatus.MISSED)
        now = session!!.windowEndAt.plusSeconds(1)
        val result = report(SessionReport.Completed)
        assertEquals(SessionStatus.COMPLETED, result.sessionStatus)
        assertEquals(SessionStatus.MISSED, history.single().previousStatus)
    }

    @Test
    fun notifiedSessionMayBeReportedAtScheduledAt() = runBlocking {
        session = session!!.copy(status = SessionStatus.NOTIFIED)
        now = start
        assertEquals(SessionStatus.COMPLETED, report(SessionReport.Completed).sessionStatus)
    }

    @Test
    fun scheduledSessionPastWindowMayBeReportedBeforeMissedWorkerRuns() = runBlocking {
        now = session!!.windowEndAt.plusSeconds(1)
        assertEquals(SessionStatus.COMPLETED, report(SessionReport.Completed).sessionStatus)
    }

    @Test
    fun rejectBeforeScheduledAt() = runBlocking {
        now = start.minusSeconds(1)
        assertRejected(useCase(30L, SessionReport.Completed), ReportError.SESSION_NOT_REPORTABLE)
    }

    @Test
    fun rejectMissingSession() = runBlocking {
        assertRejected(useCase(999L, SessionReport.Completed), ReportError.SESSION_NOT_FOUND)
    }

    @Test
    fun rejectInactiveOrMissingGoal() = runBlocking {
        val active = goal!!
        for (status in listOf(GoalStatus.COMPLETED, GoalStatus.ARCHIVED)) {
            goal = active.copy(status = status)
            assertRejected(useCase(30L, SessionReport.Completed), ReportError.GOAL_COMPLETED)
        }
        goal = null
        assertRejected(useCase(30L, SessionReport.Completed), ReportError.GOAL_COMPLETED)
    }

    @Test
    fun rejectSupersededSession() = runBlocking {
        session = session!!.copy(status = SessionStatus.SUPERSEDED)
        assertRejected(useCase(30L, SessionReport.Failed), ReportError.SESSION_NOT_REPORTABLE)
    }

    @Test
    fun rejectCompletedSessionWithoutExistingReport() = runBlocking {
        session = session!!.copy(status = SessionStatus.COMPLETED)
        assertRejected(useCase(30L, SessionReport.Completed), ReportError.SESSION_NOT_REPORTABLE)
    }

    @Test
    fun rejectInvalidPartialRangesWithoutWrites() = runBlocking {
        for (range in listOf(4 to 3, 0 to 2, 5 to 7, 7 to 8)) {
            assertRejected(
                useCase(30L, SessionReport.Partial(range.first, range.second)),
                ReportError.INVALID_PARTIAL_RANGE
            )
        }
    }

    @Test
    fun rejectPartialContainingMissingQuranAyah() = runBlocking {
        missingQuranId = 4
        assertRejected(useCase(30L, SessionReport.Partial(3, 5)), ReportError.INVALID_PARTIAL_RANGE)
    }

    @Test
    fun rejectCompletedContainingMissingQuranAyah() = runBlocking {
        missingQuranId = 4
        assertRejected(useCase(30L, SessionReport.Completed), ReportError.SESSION_NOT_REPORTABLE)
    }

    @Test
    fun existingMasteredAyahFromAnotherGoalIsNeverCountedTwice() = runBlocking {
        ayahs[2] = AyahRow(99L, true)
        val result = report(SessionReport.Completed)
        assertEquals(5, result.newlyMasteredCount)
        assertEquals(5, record!!.newAyahCount)
        assertEquals(5, history.single().delta)
        assertEquals(AyahRow(99L, true), ayahs[2])
        assertEquals(6, masteredIds().size)
    }

    @Test
    fun correctionShrinksRangeAndPreservesOtherRecordsAyahs() = runBlocking {
        ayahs[2] = AyahRow(99L, true)
        val first = report(SessionReport.Completed, "Pertama")
        val originalReportedAt = record!!.reportedAt
        now = now.plusSeconds(120)
        val second = report(SessionReport.Partial(4, 6), "Koreksi")

        assertEquals(first.recordId, second.recordId)
        assertEquals(0, second.newlyMasteredCount)
        assertEquals(setOf(2, 4, 5, 6), masteredIds())
        assertEquals(AyahRow(99L, true), ayahs[2])
        assertEquals(AyahRow(50L, false), ayahs[1])
        assertEquals(AyahRow(50L, false), ayahs[3])
        assertEquals(1, record!!.correctionCount)
        assertEquals(originalReportedAt, record!!.reportedAt)
        assertEquals(now, record!!.updatedAt)
        assertEquals("Koreksi", record!!.note)
        assertEquals(History(record!!, SessionStatus.COMPLETED, -2, true), history.last())
        assertEquals(1, events.count { it == "insert" })
    }

    @Test
    fun correctionShiftsRangeAndRecordsNetDeltaSeparatelyFromNewCount() = runBlocking {
        report(SessionReport.Partial(1, 3))
        val result = report(SessionReport.Partial(3, 5))
        assertEquals(2, result.newlyMasteredCount)
        assertEquals(setOf(3, 4, 5), masteredIds())
        assertEquals(2, record!!.newAyahCount)
        assertEquals(0, history.last().delta)
        assertTrue(history.last().corrected)
    }

    @Test
    fun correctionToFailedRevokesOwnedAyahsAndThenCompletedRestoresThem() = runBlocking {
        report(SessionReport.Completed)
        val failed = report(SessionReport.Failed)
        assertEquals(0, failed.newlyMasteredCount)
        assertTrue(masteredIds().isEmpty())
        assertEquals(-6, history.last().delta)
        assertNull(record!!.masteredStartAyahId)
        val restored = report(SessionReport.Completed)
        assertEquals(6, restored.newlyMasteredCount)
        assertEquals(6, ayahs.size) // fake menyimulasikan pemulihan baris lama, bukan duplikasi
        assertEquals(6, history.last().delta)
        assertEquals(2, record!!.correctionCount)
    }

    @Test
    fun identicalCorrectionHasZeroNewAyahsAndZeroDelta() = runBlocking {
        report(SessionReport.Partial(2, 4))
        val result = report(SessionReport.Partial(2, 4))
        assertEquals(0, result.newlyMasteredCount)
        assertEquals(0, history.last().delta)
        assertEquals(1, record!!.correctionCount)
        assertEquals(3, masteredIds().size)
    }

    @Test
    fun allGoalAyahsMasteredSignalsCompletionWithoutMarkingGoalDirectly() = runBlocking {
        for (id in 7..10) ayahs[id] = AyahRow(99L, true)
        replanResult = RecalculatePlanResult.Success(10L, Plan.Completed, 1, true)
        assertTrue(report(SessionReport.Completed).goalCompleted)
        assertEquals(10, masteredIds().size)
        // Fake recalculator tidak menulis status; use case laporan juga tidak menulisnya.
        assertEquals(GoalStatus.ACTIVE, goal!!.status)
    }

    @Test
    fun replanExceptionKeepsCommittedReport() = runBlocking {
        replanException = IllegalStateException("Gagal hitung ulang")
        val result = report(SessionReport.Completed)
        assertTrue(result.replanFailed)
        assertNotNull(record)
        assertEquals(6, masteredIds().size)
        assertEquals(1, history.size)
        assertTrue(events.indexOf("commit") < events.indexOf("recalculate"))
    }

    @Test
    fun replanRejectionKeepsCommittedReport() = runBlocking {
        replanResult = RecalculatePlanResult.LocationRequired
        assertTrue(report(SessionReport.Completed).replanFailed)
        assertNotNull(record)
    }

    @Test
    fun schedulingFailureFromRecalculatorIsReported() = runBlocking {
        replanResult = RecalculatePlanResult.Success(10L, Plan.NoTimeLeft, 2, true, true)
        assertTrue(report(SessionReport.Completed).replanFailed)
    }

    @Test
    fun cancelFailureStillRunsRecalculationAndKeepsReport() = runBlocking {
        cancelException = IllegalStateException("Gagal membatalkan alarm")
        assertTrue(report(SessionReport.Completed).replanFailed)
        assertEquals("recalculate", events.last())
        assertNotNull(record)
    }

    @Test
    fun transactionFailureRollsBackAllChangesAndSkipsFollowUp() = runBlocking {
        for (stage in listOf("insert", "status", "master", "updateRecord", "history")) {
            failAt = stage
            events.clear()
            try {
                report(SessionReport.Completed)
                fail("Exception penyimpanan harus diteruskan")
            } catch (_: IllegalStateException) {
                assertNull(record)
                assertEquals(SessionStatus.SCHEDULED, session!!.status)
                assertTrue(ayahs.isEmpty())
                assertTrue(history.isEmpty())
                assertEquals("rollback", events.last())
                assertFalse(events.contains("cancel"))
                assertFalse(events.contains("recalculate"))
            }
        }
    }

    @Test
    fun failedCorrectionRestoresPreviousRecordAndProgress() = runBlocking {
        report(SessionReport.Completed)
        val original = record
        events.clear()
        failAt = "history"
        try {
            report(SessionReport.Partial(3, 4))
            fail("Koreksi gagal harus rollback")
        } catch (_: IllegalStateException) {
            assertEquals(original, record)
            assertEquals(SessionStatus.COMPLETED, session!!.status)
            assertEquals((1..6).toSet(), masteredIds())
            assertEquals(1, history.size)
            assertEquals("rollback", events.last())
            assertFalse(events.contains("cancel"))
        }
    }

    @Test
    fun cancellationDuringFollowUpPropagatesWithoutUndoingCommittedReport() = runBlocking {
        cancelException = CancellationException("Dibatalkan")
        try {
            report(SessionReport.Completed)
            fail("CancellationException tidak boleh ditelan")
        } catch (_: CancellationException) {
            assertNotNull(record)
            assertEquals(6, masteredIds().size)
            assertTrue(events.contains("commit"))
            assertFalse(events.contains("recalculate"))
        }
    }
}
