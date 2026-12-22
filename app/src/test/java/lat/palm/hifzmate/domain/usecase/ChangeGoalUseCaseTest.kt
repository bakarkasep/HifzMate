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

class ChangeGoalUseCaseTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private val startDate = LocalDate.of(2026, 1, 5)

    private var currentTime = startDate.atTime(10, 0)
        .atZone(zone)
        .toInstant()

    private var masteredIds = setOf(1, 2)

    private var alarmFailureGoalId: Long? = null

    private val rescheduledGoals = mutableListOf<Long>()

    private val historyPairs =
        mutableListOf<Pair<Long, Long>>()

    private val storedGoals = mutableListOf(
        MemorizationGoal(
            id = 1L,
            userId = 1L,
            previousGoalId = null,
            title = "Target Lama",
            startJuz = 1,
            endJuz = 1,
            startAyahId = 1,
            endAyahId = 20,
            startDate = startDate.minusDays(1),
            deadlineDate = startDate.plusDays(4),
            totalAyah = 20,
            totalWeight = 60.0,
            capacityPerSession = null,
            status = GoalStatus.ACTIVE,
            calcVersion = 1,
            isUnrealistic = false,
            reminderConfigured = true,
            createdAt = currentTime.minusSeconds(86400),
            updatedAt = currentTime,
            completedAt = null
        )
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
        ),
        ReminderSchedule(
            id = 101L,
            goalId = 1L,
            label = "Hafalan Sore",
            kind = ScheduleKind.CUSTOM_TIME,
            prayerKey = null,
            offsetMinutes = 0,
            timeOfDayMinutes = 1080,
            endRule = EndRule.FIXED_MINUTES,
            endMinutes = 30,
            isEnabled = false,
            source = ScheduleSource.USER,
            deletedAt = null
        )
    )

    private fun oldSession(
        id: Long,
        date: LocalDate,
        status: SessionStatus
    ): MemorizationSession {

        val scheduled = date.atTime(12, 0)
            .atZone(zone)
            .toInstant()

        return MemorizationSession(
            id = id,
            goalId = 1L,
            sessionDate = date,
            scheduleId = 100L,
            scheduleLabel = "Hafalan Siang",
            startAyahId = 1,
            endAyahId = 2,
            plannedAyahCount = 2,
            plannedWeight = 6.0,
            scheduledAt = scheduled,
            windowEndAt = scheduled.plusSeconds(1800),
            status = status,
            calcVersion = 1,
            createdAt = scheduled.minusSeconds(3600),
            updatedAt = scheduled.minusSeconds(3600)
        )
    }

    private val storedSessions = mutableListOf(
        oldSession(
            500L,
            startDate,
            SessionStatus.SCHEDULED
        ),
        oldSession(
            501L,
            startDate.minusDays(1),
            SessionStatus.COMPLETED
        )
    )

    private val clock = object : Clock {

        override fun now(): Instant = currentTime
    }

    private val goals = object : GoalRepository {

        override suspend fun getActive(): MemorizationGoal? {

            return storedGoals.firstOrNull {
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

            return id
        }

        override suspend fun archive(
            goalId: Long,
            now: Instant
        ) {

            val index = storedGoals.indexOfFirst {
                it.id == goalId
            }

            storedGoals[index] =
                storedGoals[index].copy(
                    status = GoalStatus.ARCHIVED,
                    updatedAt = now
                )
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
                error("Tidak boleh memulihkan otomatis")
            }

            override suspend fun restoreDefaults(
                goalId: Long
            ) {}

            override suspend fun markConfigured(
                goalId: Long
            ) {}

            override suspend fun copyActiveSchedules(
                fromGoalId: Long,
                toGoalId: Long
            ) {

                getEnabled(fromGoalId).forEach {

                    insert(
                        it.copy(
                            id = 0L,
                            goalId = toGoalId
                        )
                    )
                }
            }
        }

    private val sessions = object : SessionRepository {

        override suspend fun insertAll(
            sessions: List<MemorizationSession>
        ): List<Long> {

            return sessions.map { session ->

                val id = storedSessions.size + 500L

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
        ): List<MemorizationSession> = emptyList()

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

            rescheduledGoals.add(goalId)

            if (goalId == alarmFailureGoalId) {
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

    private val calculator = CalculatePlanUseCase(
        quranReader = FakeReader(),
        settingsRepository = settings,
        slotBuilder = SlotBuilder(prayerCalculator),
        clock = clock,
        getMasteredIds = { _, _, _ -> masteredIds }
    )

    private val useCase = ChangeGoalUseCase(
        calculatePlan = calculator,
        goals = goals,
        schedules = schedules,
        sessions = sessions,
        transactionRunner = transactionRunner,
        scheduler = scheduler,
        mutex = Mutex(),
        recordGoalChanged = { old, new, _ ->

            historyPairs.add(old.id to new.id)
        }
    )

    private fun request(): GoalPlanRequest {

        return GoalPlanRequest(
            userId = 1L,
            range = RangeResult.Valid(1, 20),
            startDate = startDate,
            deadlineDate = startDate.plusDays(6)
        )
    }

    private suspend fun preview():
            ChangeGoalResult.Preview {

        return useCase.preview(
            goalId = 1L,
            newTitle = "Target Baru",
            request = request()
        ) as ChangeGoalResult.Preview
    }

    @Test
    fun previewDoesNotModifyData() = runBlocking {

        val result = preview()

        assertEquals(1, storedGoals.size)
        assertEquals(2, storedSchedules.size)
        assertEquals(2, storedSessions.size)

        assertEquals(
            GoalStatus.ACTIVE,
            storedGoals.first().status
        )

        assertEquals(1, result.previousOpenSessionCount)
        assertEquals(7, result.calculation.sessionCount)
        assertTrue(historyPairs.isEmpty())
        assertTrue(rescheduledGoals.isEmpty())
    }

    @Test
    fun rejectWithoutConfirmation() = runBlocking {

        val result = useCase.confirm(
            preview(),
            confirmed = false
        )

        assertEquals(
            ChangeGoalResult.ConfirmationRequired,
            result
        )

        assertEquals(1, storedGoals.size)
        assertTrue(historyPairs.isEmpty())
    }

    @Test
    fun archiveOldGoalAndCreateNewGoal() = runBlocking {

        val result = useCase.confirm(
            preview(),
            confirmed = true
        ) as ChangeGoalResult.Changed

        val oldGoal = goals.getById(1L)!!
        val newGoal = goals.getById(2L)!!

        assertEquals(GoalStatus.ARCHIVED, oldGoal.status)
        assertEquals(GoalStatus.ACTIVE, newGoal.status)
        assertEquals(60.0, newGoal.totalWeight, 1e-9)

        assertEquals(
            1L,
            newGoal.previousGoalId!!
        )

        assertEquals("Target Baru", newGoal.title)
        assertEquals(2L, result.newGoalId)

        assertEquals(
            startDate.plusDays(6),
            newGoal.deadlineDate
        )

        assertEquals(
            listOf(1L to 2L),
            historyPairs
        )
    }

    @Test
    fun preserveOldSessionsAndHistory() = runBlocking {

        useCase.confirm(preview(), true)

        assertEquals(
            SessionStatus.COMPLETED,
            sessions.getById(501L)?.status
        )

        assertEquals(
            SessionStatus.SUPERSEDED,
            sessions.getById(500L)?.status
        )

        assertEquals(
            2,
            storedSessions.count {
                it.goalId == 1L
            }
        )

        assertEquals(
            listOf(1L, 2L),
            rescheduledGoals
        )
    }

    @Test
    fun copyOnlyActiveSchedulesWithNewIds() = runBlocking {

        useCase.confirm(preview(), true)

        val copied = schedules.getAll(2L)

        assertEquals(1, copied.size)
        assertTrue(copied.first().id != 100L)

        assertEquals(
            "Hafalan Siang",
            copied.first().label
        )

        val newSessions = storedSessions.filter {
            it.goalId == 2L
        }

        assertTrue(newSessions.isNotEmpty())

        assertTrue(newSessions.all {
            it.scheduleId == copied.first().id
        })

        // Ubah jadwal lama
        storedSchedules[0] =
            storedSchedules[0].copy(
                label = "Jadwal Lama Diubah"
            )

        assertEquals(
            "Hafalan Siang",
            schedules.getAll(2L).first().label
        )
    }

    @Test
    fun requireNewPreviewWhenProgressChanges() = runBlocking {

        val original = preview()

        masteredIds = setOf(1, 2, 3)

        val result = useCase.confirm(original, true)

        assertTrue(
            result is ChangeGoalResult.PreviewChanged
        )

        assertEquals(1, storedGoals.size)

        val latest =
            (result as ChangeGoalResult.PreviewChanged)
                .updatedPreview

        val confirmed = useCase.confirm(latest, true)

        assertTrue(
            confirmed is ChangeGoalResult.Changed
        )

        assertEquals(
            17,
            storedSessions.filter {
                it.goalId == 2L
            }.sumOf {
                it.plannedAyahCount
            }
        )
    }

    @Test
    fun requireNewPreviewWhenScheduleChanges() = runBlocking {

        val original = preview()

        storedSchedules[0] =
            storedSchedules[0].copy(
                timeOfDayMinutes = 900
            )

        val result = useCase.confirm(original, true)

        assertTrue(
            result is ChangeGoalResult.PreviewChanged
        )

        assertEquals(1, storedGoals.size)
    }

    @Test
    fun allowConfirmationWhenPlanRemainsUnchanged() =
        runBlocking {

            val original = preview()

            currentTime = currentTime.plusSeconds(60)

            val result = useCase.confirm(
                original,
                true
            )

            assertTrue(
                result is ChangeGoalResult.Changed
            )
        }

    @Test
    fun rejectChangeWithoutActiveSchedules() = runBlocking {

        storedSchedules[0] =
            storedSchedules[0].copy(
                isEnabled = false
            )

        val result = useCase.preview(
            1L,
            "Target Baru",
            request()
        )

        assertEquals(
            ChangeGoalResult.PreviewRejected(
                GoalPlanResult.Rejected(
                    CreateGoalError.NO_ACTIVE_SCHEDULE
                )
            ),
            result
        )

        assertEquals(1, storedGoals.size)
    }

    @Test
    fun rejectRepeatedConfirmation() = runBlocking {

        val original = preview()

        useCase.confirm(original, true)

        val repeated = useCase.confirm(
            original,
            true
        )

        assertEquals(
            ChangeGoalResult.GoalNotActive,
            repeated
        )

        assertEquals(2, storedGoals.size)
    }

    @Test
    fun retainChangedGoalWhenAlarmFails() = runBlocking {

        alarmFailureGoalId = 1L

        val result = useCase.confirm(
            preview(),
            true
        ) as ChangeGoalResult.Changed

        assertTrue(
            result.reminderSchedulingFailed
        )

        assertEquals(2, storedGoals.size)

        assertEquals(
            listOf(1L, 2L),
            rescheduledGoals
        )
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