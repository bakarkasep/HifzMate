package lat.palm.hifzmate.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import lat.palm.hifzmate.domain.logic.*
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class RecalculatePlanUseCaseTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private val startDate = LocalDate.of(2026, 1, 5)

    private val initialTime = startDate.atTime(10, 0)
        .atZone(zone)
        .toInstant()

    private var currentTime = initialTime

    private var masteredIds = emptySet<Int>()

    private var schedulerShouldFail = false

    private val events = mutableListOf<String>()

    private var goal = MemorizationGoal(
        id = 1L,
        userId = 1L,
        previousGoalId = null,
        title = "Target Hafalan",
        startJuz = 1,
        endJuz = 1,
        startAyahId = 1,
        endAyahId = 20,
        startDate = startDate,
        deadlineDate = startDate.plusDays(4),
        totalAyah = 20,
        totalWeight = 60.0,
        capacityPerSession = null,
        status = GoalStatus.ACTIVE,
        calcVersion = 1,
        isUnrealistic = false,
        reminderConfigured = true,
        createdAt = initialTime,
        updatedAt = initialTime,
        completedAt = null
    )

    private val storedSchedules = mutableListOf(
        ReminderSchedule(
            id = 100L,
            goalId = 1L,
            label = "Hafalan Siang",
            kind = ScheduleKind.CUSTOM_TIME,
            prayerKey = null,
            offsetMinutes = 0,
            timeOfDayMinutes = 720,
            endRule = EndRule.FIXED_MINUTES,
            endMinutes = 30,
            isEnabled = true,
            source = ScheduleSource.USER,
            deletedAt = null
        )
    )

    private val storedSessions =
        mutableListOf<MemorizationSession>()

    private val clock = object : Clock {

        override fun now(): Instant = currentTime
    }

    private val goals = object : GoalRepository {

        override suspend fun getActive(): MemorizationGoal? {

            return goal.takeIf {
                it.status == GoalStatus.ACTIVE
            }
        }

        override suspend fun getById(
            id: Long
        ): MemorizationGoal? {

            return goal.takeIf { it.id == id }
        }

        override suspend fun insert(
            goal: MemorizationGoal
        ): Long = error("Tidak digunakan")

        override suspend fun archive(
            goalId: Long,
            now: Instant
        ) {

            goal = goal.copy(
                status = GoalStatus.ARCHIVED,
                updatedAt = now
            )
        }

        override suspend fun updateCalc(
            goalId: Long,
            calcVersion: Int,
            isUnrealistic: Boolean,
            now: Instant
        ) {

            goal = goal.copy(
                calcVersion = calcVersion,
                isUnrealistic = isUnrealistic,
                updatedAt = now
            )
        }

        override suspend fun markCompleted(
            goalId: Long,
            now: Instant
        ) {

            goal = goal.copy(
                status = GoalStatus.COMPLETED,
                completedAt = now,
                updatedAt = now
            )
        }
    }

    private val schedules =
        object : ReminderScheduleRepository {

            override fun observeByGoal(
                goalId: Long
            ): Flow<List<ReminderSchedule>> = flow {

                emit(getAll(goalId))
            }

            override suspend fun getAll(
                goalId: Long
            ): List<ReminderSchedule> {

                return storedSchedules.filter {
                    it.goalId == goalId &&
                            it.deletedAt == null
                }
            }

            override suspend fun getEnabled(
                goalId: Long
            ): List<ReminderSchedule> {

                return getAll(goalId).filter {
                    it.isEnabled
                }
            }

            override suspend fun countEnabled(
                goalId: Long
            ): Int = getEnabled(goalId).size

            override suspend fun insert(
                schedule: ReminderSchedule
            ): Long = error("Tidak digunakan")

            override suspend fun update(
                schedule: ReminderSchedule
            ) {}

            override suspend fun softDelete(
                scheduleId: Long,
                now: Instant
            ) {}

            override suspend fun ensureDefaults(
                goalId: Long
            ) {
                error("Jadwal tidak boleh dipulihkan otomatis")
            }

            override suspend fun restoreDefaults(
                goalId: Long
            ) {
                error("Jadwal tidak boleh dipulihkan otomatis")
            }

            override suspend fun markConfigured(
                goalId: Long
            ) {}

            override suspend fun copyActiveSchedules(
                fromGoalId: Long,
                toGoalId: Long
            ) {}
        }

    private val sessions = object : SessionRepository {

        override suspend fun insertAll(
            sessions: List<MemorizationSession>
        ): List<Long> {

            return sessions.map { session ->

                val id = storedSessions.size + 1000L

                storedSessions.add(
                    session.copy(id = id)
                )

                id
            }
        }

        override suspend fun getById(
            id: Long
        ): MemorizationSession? {

            return storedSessions.find { it.id == id }
        }

        override suspend fun existingByKey(
            goalId: Long
        ): Map<Pair<LocalDate, Long>, ExistingSession> {

            return storedSessions.filter {
                it.goalId == goalId &&
                        it.status != SessionStatus.SUPERSEDED
            }.associate {

                (it.sessionDate to it.scheduleId) to
                        ExistingSession(
                            id = it.id,
                            status = it.status,
                            createdAt = it.createdAt,
                            scheduledAt = it.scheduledAt,
                            windowEndAt = it.windowEndAt
                        )
            }
        }

        override suspend fun supersedeFuture(
            goalId: Long,
            now: Instant
        ) {}

        override suspend fun getOpenPastWindow(
            now: Instant
        ): List<MemorizationSession> {

            return storedSessions.filter {

                (
                        it.status == SessionStatus.SCHEDULED ||
                                it.status == SessionStatus.NOTIFIED
                        ) && it.windowEndAt.isBefore(now)
            }
        }

        override suspend fun getNextSessions(
            now: Instant,
            limit: Int
        ): List<MemorizationSession> = emptyList()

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
        }
    }

    private val transactionRunner =
        object : TransactionRunner {

            override suspend fun <T> run(
                block: suspend () -> T
            ): T = block()
        }

    private val scheduler = object : ReminderScheduler {

        override suspend fun reschedule(goalId: Long) {

            events.add("reschedule")

            if (schedulerShouldFail) {
                error("Simulasi alarm gagal")
            }
        }

        override suspend fun cancelForSession(
            sessionId: Long
        ) {}

        override suspend fun rescheduleAll() {}
    }

    private val settings =
        object : UserSettingsRepository {

            override suspend fun get(): UserSettings {

                return UserSettings(
                    location = GeoLocation(
                        latitude = -6.9175,
                        longitude = 107.6191,
                        zoneId = zone,
                        cityName = "Bandung"
                    ),
                    prayerMethodKey = "KEMENAG"
                )
            }

            override suspend fun saveLocation(
                l: GeoLocation
            ) {}

            override suspend fun saveMethod(
                key: String
            ) {}
        }

    private val prayerCalculator =
        object : PrayerTimeCalculator {

            override fun calculate(
                date: LocalDate,
                location: GeoLocation,
                method: MethodParams
            ): PrayerTimes {

                error("Tidak diperlukan untuk jadwal khusus")
            }
        }

    private val markMissed = MarkMissedSessionsUseCase(
        sessions = sessions,
        transactionRunner = transactionRunner,
        clock = clock,
        recordSessionMissed = { session, _ ->

            events.add("missed:${session.id}")
        }
    )

    private val useCase = RecalculatePlanUseCase(
        goals = goals,
        schedules = schedules,
        sessions = sessions,
        quranReader = FakeReader(),
        settingsRepository = settings,
        slotBuilder = SlotBuilder(prayerCalculator),
        markMissed = markMissed,
        transactionRunner = transactionRunner,
        scheduler = scheduler,
        clock = clock,
        mutex = Mutex(),
        getMasteredIds = { _, _, _ -> masteredIds },
        recordRecalculated = { _, _, _ ->

            events.add("recalculated")
        },
        recordGoalCompleted = {

            events.add("completed")
        }
    )

    private fun activeSessions():
            List<MemorizationSession> {

        return storedSessions.filter {
            it.status == SessionStatus.SCHEDULED ||
                    it.status == SessionStatus.NOTIFIED
        }
    }

    @Test
    fun recalculateCreatesNewSessions() = runBlocking {

        val result = useCase(1L)
                as RecalculatePlanResult.Success

        assertTrue(result.changed)
        assertEquals(2, goal.calcVersion)
        assertEquals(5, activeSessions().size)

        assertEquals(
            20,
            activeSessions().sumOf {
                it.plannedAyahCount
            }
        )
    }

    @Test
    fun repeatedCalculationIsIdempotent() = runBlocking {

        useCase(1L)

        val firstIds = activeSessions().map { it.id }

        val second = useCase(1L)
                as RecalculatePlanResult.Success

        assertFalse(second.changed)
        assertEquals(2, goal.calcVersion)
        assertEquals(5, storedSessions.size)

        assertEquals(
            firstIds,
            activeSessions().map { it.id }
        )

        assertEquals(
            1,
            events.count { it == "recalculated" }
        )
    }

    @Test
    fun recalculateAfterMemorizationProgress() = runBlocking {

        useCase(1L)

        masteredIds = (1..5).toSet()

        useCase(1L)

        assertEquals(3, goal.calcVersion)

        assertEquals(
            5,
            storedSessions.count {
                it.status == SessionStatus.SUPERSEDED
            }
        )

        assertEquals(
            15,
            activeSessions().sumOf {
                it.plannedAyahCount
            }
        )

        assertEquals(
            45.0,
            activeSessions().sumOf {
                it.plannedWeight
            },
            1e-9
        )

        assertTrue(activeSessions().all {
            it.createdAt == initialTime
        })
    }

    @Test
    fun markMissedBeforeRecalculation() = runBlocking {

        useCase(1L)

        val firstId = activeSessions().first().id

        currentTime = startDate.atTime(13, 0)
            .atZone(zone)
            .toInstant()

        events.clear()

        useCase(1L)

        assertEquals(
            SessionStatus.MISSED,
            sessions.getById(firstId)?.status
        )

        assertEquals(4, activeSessions().size)

        assertEquals(
            20,
            activeSessions().sumOf {
                it.plannedAyahCount
            }
        )

        assertTrue(
            events.indexOf("missed:$firstId") in
                    0 until events.indexOf("recalculated")
        )
    }

    @Test
    fun handleNoActiveSchedules() = runBlocking {

        useCase(1L)

        storedSchedules[0] =
            storedSchedules[0].copy(
                isEnabled = false
            )

        val result = useCase(1L)
                as RecalculatePlanResult.Success

        assertEquals(
            Plan.NoActiveSchedule,
            result.plan
        )

        assertTrue(activeSessions().isEmpty())
        assertEquals(3, goal.calcVersion)
    }

    @Test
    fun handleNoTimeLeft() = runBlocking {

        useCase(1L)

        currentTime = startDate.plusDays(5)
            .atTime(10, 0)
            .atZone(zone)
            .toInstant()

        val result = useCase(1L)
                as RecalculatePlanResult.Success

        assertEquals(
            Plan.NoTimeLeft,
            result.plan
        )

        assertTrue(goal.isUnrealistic)
        assertTrue(activeSessions().isEmpty())
    }

    @Test
    fun completeGoalWhenAllAyahsMastered() = runBlocking {

        useCase(1L)

        masteredIds = (1..20).toSet()

        val result = useCase(1L)
                as RecalculatePlanResult.Success

        assertEquals(Plan.Completed, result.plan)
        assertEquals(GoalStatus.COMPLETED, goal.status)
        assertTrue(activeSessions().isEmpty())
        assertTrue(events.contains("completed"))

        assertEquals(
            RecalculatePlanResult.GoalNotActive,
            useCase(1L)
        )
    }

    @Test
    fun updateFutureScheduleTimes() = runBlocking {

        useCase(1L)

        storedSchedules[0] =
            storedSchedules[0].copy(
                timeOfDayMinutes = 900
            )

        useCase(1L)

        assertTrue(activeSessions().all {
            it.scheduledAt.atZone(zone).hour == 15
        })

        assertTrue(activeSessions().all {
            it.createdAt == initialTime
        })
    }

    @Test
    fun preserveNotifiedOpenSession() = runBlocking {

        useCase(1L)

        val first = activeSessions().first()

        currentTime = startDate.atTime(12, 5)
            .atZone(zone)
            .toInstant()

        sessions.updateStatus(
            first.id,
            SessionStatus.NOTIFIED,
            currentTime
        )

        storedSchedules[0] =
            storedSchedules[0].copy(
                timeOfDayMinutes = 900
            )

        useCase(1L)

        val preserved = sessions.getById(first.id)!!

        assertEquals(
            SessionStatus.NOTIFIED,
            preserved.status
        )

        assertEquals(
            first.scheduledAt,
            preserved.scheduledAt
        )

        assertEquals(5, activeSessions().size)

        assertTrue(
            activeSessions()
                .filter { it.id != first.id }
                .all {
                    it.scheduledAt.atZone(zone).hour == 15
                }
        )
    }

    @Test
    fun capacityWarningUpdatesGoal() = runBlocking {

        goal = goal.copy(capacityPerSession = 1.0)

        val result = useCase(1L)
                as RecalculatePlanResult.Success

        val plan = result.plan as Plan.Scheduled

        assertTrue(plan.hasWarning)
        assertTrue(goal.isUnrealistic)
    }

    @Test
    fun skipReminderReschedulingWhenRequested() = runBlocking {

        useCase(
            goalId = 1L,
            rescheduleReminder = false
        )

        assertFalse(events.contains("reschedule"))
        assertTrue(events.contains("recalculated"))
    }

    @Test
    fun retainSessionsWhenAlarmFails() = runBlocking {

        schedulerShouldFail = true

        val result = useCase(1L)
                as RecalculatePlanResult.Success

        assertTrue(
            result.reminderSchedulingFailed
        )

        assertEquals(5, activeSessions().size)
        assertEquals(2, goal.calcVersion)
    }

    @Test
    fun rejectUnknownGoal() = runBlocking {

        val result = useCase(999L)

        assertEquals(
            RecalculatePlanResult.GoalNotFound,
            result
        )

        assertTrue(storedSessions.isEmpty())
    }

    private class FakeReader : QuranReader {

        private val ayahs = (1..20).map { id ->

            QuranAyah(
                id = id,
                surahId = 1,
                ayahNumber = id,
                textUthmani = "Data pengujian",
                wordCount = 3,
                juz = 1,
                page = 1
            )
        }

        override suspend fun getAyahById(
            id: Int
        ): QuranAyah? {

            return ayahs.find { it.id == id }
        }

        override suspend fun getAyahsInRange(
            startId: Int,
            endId: Int
        ): List<QuranAyah> {

            return ayahs.filter {
                it.id in startId..endId
            }
        }

        override suspend fun ayahExists(
            id: Int
        ): Boolean = ayahs.any { it.id == id }

        override suspend fun findAyahId(
            surahId: Int,
            ayahNumber: Int
        ): Int? = null

        override suspend fun getSurahAyahCount(
            surahId: Int
        ): Int? = null

        override suspend fun getFirstAyahIdOfJuz(
            juz: Int
        ): Int? = null

        override suspend fun getLastAyahIdOfJuz(
            juz: Int
        ): Int? = null

        override suspend fun getFirstAyahIdFromPage(
            page: Int
        ): Int? = null

        override suspend fun getLastAyahIdUpToPage(
            page: Int
        ): Int? = null
    }
}