package lat.palm.hifzmate.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.logic.*
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CreateGoalUseCaseTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private val startDate = LocalDate.of(2026, 1, 5)

    private val now = startDate.atTime(10, 0)
        .atZone(zone)
        .toInstant()

    private val events = mutableListOf<String>()

    private val storedGoals = mutableListOf<MemorizationGoal>()

    private val storedSchedules = mutableListOf<ReminderSchedule>()

    private val storedSessions = mutableListOf<MemorizationSession>()

    private var masteredIds = emptySet<Int>()

    private var historySkippedIds = emptyList<Int>()

    private var schedulerShouldFail = false

    private val clock = object : Clock {

        override fun now(): Instant = now
    }

    private val goals = object : GoalRepository {

        override suspend fun getActive(): MemorizationGoal? {

            return storedGoals.firstOrNull {
                it.status == GoalStatus.ACTIVE
            }
        }

        override suspend fun getAllActive(): List<MemorizationGoal> {

            return storedGoals.filter {
                it.status == GoalStatus.ACTIVE
            }
        }

        override suspend fun getById(
            id: Long
        ): MemorizationGoal? {

            return storedGoals.find { it.id == id }
        }

        override suspend fun insert(
            goal: MemorizationGoal
        ): Long {

            val id = storedGoals.size + 1L

            storedGoals.add(goal.copy(id = id))

            events.add("goal")

            return id
        }

        override suspend fun archive(
            goalId: Long,
            now: Instant
        ) {

            val index = storedGoals.indexOfFirst { it.id == goalId }

            if (index >= 0) {
                storedGoals[index] = storedGoals[index].copy(
                    status = GoalStatus.ARCHIVED
                )
            }

            events.add("archive")
        }

        override suspend fun updateCalc(
            goalId: Long,
            calcVersion: Int,
            isUnrealistic: Boolean,
            now: Instant
        ) {}

        override suspend fun markCompleted(
            goalId: Long,
            now: Instant
        ) {}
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
            ): Long {

                val id = storedSchedules.size + 100L

                storedSchedules.add(
                    schedule.copy(id = id)
                )

                events.add("schedule")

                return id
            }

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

                events.add("defaults")

                val subuh = ReminderSchedule(
                    id = 0L,
                    goalId = goalId,
                    label = "Subuh",
                    kind = ScheduleKind.PRAYER_BASED,
                    prayerKey = PrayerKey.FAJR,
                    offsetMinutes = 0,
                    timeOfDayMinutes = null,
                    endRule = EndRule.UNTIL_DHUHR,
                    endMinutes = null,
                    isEnabled = true,
                    source = ScheduleSource.DEFAULT,
                    deletedAt = null
                )

                insert(subuh)

                insert(
                    subuh.copy(
                        label = "Isya",
                        prayerKey = PrayerKey.ISHA,
                        endRule = EndRule.END_OF_DAY
                    )
                )
            }

            override suspend fun restoreDefaults(
                goalId: Long
            ) {}

            override suspend fun markConfigured(
                goalId: Long
            ) {

                events.add("configured")
            }

            override suspend fun copyActiveSchedules(
                fromGoalId: Long,
                toGoalId: Long
            ) {}
        }

    private val sessions = object : SessionRepository {

        override suspend fun insertAll(
            sessions: List<MemorizationSession>
        ): List<Long> {

            events.add("sessions")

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
        ): List<MemorizationSession> = emptyList()

        override suspend fun getNextSessions(
            now: Instant,
            limit: Int
        ): List<MemorizationSession> = emptyList()

        override suspend fun updateStatus(
            sessionId: Long,
            status: SessionStatus,
            now: Instant
        ) {}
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

                return PrayerTimes(
                    fajr = date.atTime(5, 0)
                        .atZone(zone).toInstant(),

                    dhuhr = date.atTime(12, 0)
                        .atZone(zone).toInstant(),

                    isha = date.atTime(19, 0)
                        .atZone(zone).toInstant()
                )
            }
        }

    private val calculator = CalculatePlanUseCase(
        quranReader = FakeReader(),
        settingsRepository = settings,
        slotBuilder = SlotBuilder(prayerCalculator),
        clock = clock,
        getMasteredIds = { _, _, _ -> masteredIds }
    )

    private val deleteUseCase by lazy {
        DeleteGoalUseCase(
            goals = goals,
            sessions = sessions,
            transactionRunner = transactionRunner,
            scheduler = scheduler,
            clock = clock
        )
    }

    private val useCase = CreateGoalUseCase(
        calculatePlan = calculator,
        goals = goals,
        schedules = schedules,
        sessions = sessions,
        transactionRunner = transactionRunner,
        scheduler = scheduler,
        recordGoalCreated = { _, skippedIds ->

            historySkippedIds = skippedIds

            events.add("history")
        }
    )

    private fun request(): GoalPlanRequest {

        return GoalPlanRequest(
            userId = 1L,
            range = RangeResult.Valid(1, 20),
            startDate = startDate,
            deadlineDate = startDate.plusDays(4)
        )
    }

    private fun customSchedule(): ReminderSchedule {

        return ReminderSchedule(
            id = 0L,
            goalId = 0L,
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
    }

    @Test
    fun createGoalWithDefaultSchedules() = runBlocking {

        val result = useCase(
            "Target Hafalan",
            request()
        )

        assertTrue(result is CreateGoalResult.Created)

        assertEquals(1, storedGoals.size)
        assertEquals(2, storedSchedules.size)
        assertEquals(9, storedSessions.size)

        assertEquals(
            GoalStatus.ACTIVE,
            storedGoals.first().status
        )

        assertTrue(storedSessions.all {
            it.status == SessionStatus.SCHEDULED
        })
    }

    @Test
    fun sessionsUseRealScheduleIds() = runBlocking {

        useCase("Target Hafalan", request())

        val scheduleIds = storedSchedules
            .map { it.id }
            .toSet()

        assertTrue(storedSessions.all {
            it.scheduleId in scheduleIds &&
                    it.scheduleId > 0
        })
    }

    @Test
    fun createGoalWithCustomSchedule() = runBlocking {

        val result = useCase(
            "Target Hafalan",
            request().copy(
                schedules = listOf(customSchedule())
            )
        )

        assertTrue(result is CreateGoalResult.Created)

        assertEquals(1, storedSchedules.size)
        assertEquals(5, storedSessions.size)

        assertTrue(
            storedGoals.first().reminderConfigured
        )

        assertFalse(events.contains("defaults"))
        assertTrue(events.contains("configured"))
    }

    @Test
    fun historyAndAlarmFollowTransactionOrder() = runBlocking {

        useCase("Target Hafalan", request())

        assertEquals(
            listOf(
                "transaction_start",
                "goal",
                "defaults",
                "schedule",
                "schedule",
                "sessions",
                "history",
                "transaction_end",
                "reschedule"
            ),
            events
        )
    }

    @Test
    fun excludeMasteredAyahsFromSessions() = runBlocking {

        masteredIds = setOf(2, 6)

        useCase("Target Hafalan", request())

        assertEquals(
            20,
            storedGoals.first().totalAyah
        )

        assertEquals(60.0, storedGoals.first().totalWeight, 1e-9)

        assertEquals(
            18,
            storedSessions.sumOf {
                it.plannedAyahCount
            }
        )

        assertEquals(
            54.0,
            storedSessions.sumOf {
                it.plannedWeight
            },
            1e-9
        )

        assertEquals(
            listOf(2, 6),
            historySkippedIds
        )
    }

    @Test
    fun rejectInvalidDeadlineWithoutSaving() = runBlocking {

        val result = useCase(
            "Target Hafalan",
            request().copy(deadlineDate = startDate.minusDays(1))
        )

        assertTrue(
            result is CreateGoalResult.PreviewRejected
        )

        assertTrue(storedGoals.isEmpty())
        assertTrue(storedSchedules.isEmpty())
        assertTrue(storedSessions.isEmpty())

        assertFalse(events.contains("reschedule"))
    }

    @Test
    fun allowSecondGoalWithDifferentRange() = runBlocking {

        useCase("Target Pertama", request().copy(range = RangeResult.Valid(1, 10)))

        val result = useCase(
            "Target Kedua",
            request().copy(range = RangeResult.Valid(11, 20))
        )

        assertTrue(result is CreateGoalResult.Created)

        assertEquals(2, storedGoals.size)
        assertEquals(2, goals.getAllActive().size)
    }

    @Test
    fun rejectOverlappingRange() = runBlocking {

        useCase("Target Pertama", request().copy(range = RangeResult.Valid(1, 10)))

        val result = useCase(
            "Target Kedua",
            request().copy(range = RangeResult.Valid(10, 20))
        )

        assertEquals(
            CreateGoalResult.RangeOverlaps(1L, "Target Pertama"),
            result
        )

        assertEquals(1, storedGoals.size)
    }

    @Test
    fun rejectMoreThanFiveActiveGoals() = runBlocking {

        for (i in 0 until 5) {

            // 4 ayat untuk 9 slot memicu peringatan TOO_MANY_SLOTS, jadi diterima
            val result = useCase(
                "Target $i",
                request().copy(
                    range = RangeResult.Valid(i * 4 + 1, i * 4 + 4)
                ),
                acceptWarnings = true
            )

            assertTrue(result is CreateGoalResult.Created)
        }

        val sixth = useCase(
            "Target 6",
            request().copy(range = RangeResult.Valid(1, 2))
        )

        assertEquals(
            CreateGoalResult.TooManyActiveGoals(
                CreateGoalUseCase.MAX_ACTIVE_GOALS
            ),
            sixth
        )

        assertEquals(5, storedGoals.size)
    }

    @Test
    fun deleteGoalArchivesAndReschedules() = runBlocking {

        useCase("Target Pertama", request().copy(range = RangeResult.Valid(1, 10)))
        useCase("Target Kedua", request().copy(range = RangeResult.Valid(11, 20)))

        events.clear()

        val result = deleteUseCase(1L)

        assertEquals(DeleteGoalResult.Deleted(1L), result)

        assertEquals(
            listOf(2L),
            goals.getAllActive().map { it.id }
        )

        assertTrue(events.contains("archive"))
        assertTrue(events.contains("reschedule"))
    }

    @Test
    fun deleteUnknownOrInactiveGoal() = runBlocking {

        assertEquals(DeleteGoalResult.GoalNotFound, deleteUseCase(99L))

        useCase("Target", request())
        deleteUseCase(1L)

        assertEquals(DeleteGoalResult.GoalNotActive, deleteUseCase(1L))
    }

    @Test
    fun warningRequiresConfirmation() = runBlocking {

        val input = request().copy(
            capacityPerSession = 1.0
        )

        val result = useCase(
            "Target Hafalan",
            input
        )

        assertTrue(
            result is CreateGoalResult.RequiresConfirmation
        )

        assertTrue(storedGoals.isEmpty())

        val confirmed = useCase(
            "Target Hafalan",
            input,
            acceptWarnings = true
        )

        assertTrue(
            confirmed is CreateGoalResult.Created
        )

        assertTrue(storedGoals.first().isUnrealistic)
    }

    @Test
    fun keepGoalWhenAlarmSchedulingFails() = runBlocking {

        schedulerShouldFail = true

        val result = useCase(
            "Target Hafalan",
            request()
        ) as CreateGoalResult.Created

        assertTrue(result.reminderSchedulingFailed)
        assertEquals(1, storedGoals.size)
        assertEquals(9, storedSessions.size)
    }

    @Test
    fun rejectEmptyTitle() = runBlocking {

        val result = useCase("", request())

        assertEquals(
            CreateGoalResult.EmptyTitle,
            result
        )

        assertTrue(storedGoals.isEmpty())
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