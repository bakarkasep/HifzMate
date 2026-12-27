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

class GetDashboardStateUseCaseTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private val startDate = LocalDate.of(2026, 1, 5)

    private var currentTime = startDate.atTime(10, 0)
        .atZone(zone)
        .toInstant()

    private var masteredIds = setOf(2, 4, 99)

    private var location: GeoLocation? = GeoLocation(
        latitude = -6.9175,
        longitude = 107.6191,
        zoneId = zone,
        cityName = "Bandung"
    )

    private var methodKey = "KEMENAG"

    private var permissions = DashboardReminderPermissions(
        notificationsGranted = true,
        exactAlarmGranted = true,
        batteryOptimizationIgnored = true
    )

    private var goal: MemorizationGoal? = MemorizationGoal(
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
        createdAt = currentTime,
        updatedAt = currentTime,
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

    private fun session(
        id: Long = 1000L,
        date: LocalDate = startDate,
        status: SessionStatus = SessionStatus.SCHEDULED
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
            endAyahId = 5,
            plannedAyahCount = 5,
            plannedWeight = 15.0,
            scheduledAt = scheduled,
            windowEndAt = scheduled.plusSeconds(1800),
            status = status,
            calcVersion = 1,
            createdAt = scheduled.minusSeconds(3600),
            updatedAt = scheduled.minusSeconds(3600)
        )
    }

    private val storedSessions =
        mutableListOf(session())

    private val clock = object : Clock {

        override fun now(): Instant = currentTime
    }

    private val goals = object : GoalRepository {

        override suspend fun getActive(): MemorizationGoal? {

            return goal?.takeIf {
                it.status == GoalStatus.ACTIVE
            }
        }

        override suspend fun getById(
            id: Long
        ): MemorizationGoal? {

            return goal?.takeIf { it.id == id }
        }

        override suspend fun insert(
            goal: MemorizationGoal
        ): Long = error("Dashboard tidak boleh menulis")

        override suspend fun archive(
            goalId: Long,
            now: Instant
        ) {
            error("Dashboard tidak boleh menulis")
        }

        override suspend fun updateCalc(
            goalId: Long,
            calcVersion: Int,
            isUnrealistic: Boolean,
            now: Instant
        ) {
            error("Dashboard tidak boleh menulis")
        }

        override suspend fun markCompleted(
            goalId: Long,
            now: Instant
        ) {
            error("Dashboard tidak boleh menulis")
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
            ): Long = error("Tidak boleh menulis")

            override suspend fun update(
                schedule: ReminderSchedule
            ) {
                error("Tidak boleh menulis")
            }

            override suspend fun softDelete(
                scheduleId: Long,
                now: Instant
            ) {
                error("Tidak boleh menulis")
            }

            override suspend fun ensureDefaults(
                goalId: Long
            ) {
                error("Tidak boleh memulihkan otomatis")
            }

            override suspend fun restoreDefaults(
                goalId: Long
            ) {
                error("Tidak boleh memulihkan otomatis")
            }

            override suspend fun markConfigured(
                goalId: Long
            ) {
                error("Tidak boleh menulis")
            }

            override suspend fun copyActiveSchedules(
                fromGoalId: Long,
                toGoalId: Long
            ) {
                error("Tidak boleh menulis")
            }
        }

    private val sessions = object : SessionRepository {

        override suspend fun insertAll(
            sessions: List<MemorizationSession>
        ): List<Long> = error("Tidak boleh menulis")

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
        ) {
            error("Tidak boleh menulis")
        }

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
            error("Tidak boleh menulis")
        }
    }

    private val settings =
        object : UserSettingsRepository {

            override suspend fun get(): UserSettings {

                return UserSettings(
                    location = location,
                    prayerMethodKey = methodKey
                )
            }

            override suspend fun saveLocation(
                l: GeoLocation
            ) {
                error("Dashboard tidak boleh menulis")
            }

            override suspend fun saveMethod(
                key: String
            ) {
                error("Dashboard tidak boleh menulis")
            }
        }

    private val prayerCalculator =
        object : PrayerTimeCalculator {

            override fun calculate(
                date: LocalDate,
                location: GeoLocation,
                method: MethodParams
            ): PrayerTimes {

                error("Jadwal khusus tidak memerlukan waktu salat")
            }
        }

    private val transactionRunner =
        object : TransactionRunner {

            override suspend fun <T> run(
                block: suspend () -> T
            ): T = block()
        }

    private val useCase = GetDashboardStateUseCase(
        goals = goals,
        schedules = schedules,
        sessions = sessions,
        quranReader = FakeReader(),
        settingsRepository = settings,
        slotBuilder = SlotBuilder(prayerCalculator),
        transactionRunner = transactionRunner,
        clock = clock,
        getMasteredIds = { _, _, _ -> masteredIds },
        getReminderPermissions = { permissions }
    )

    @Test
    fun calculateDashboardProgress() = runBlocking {

        val result = useCase() as DashboardState.Ready

        assertEquals(20, result.totalAyah)
        assertEquals(2, result.masteredAyahCount)
        assertEquals(18, result.remainingAyahCount)

        assertEquals(
            10.0,
            result.progressPercent,
            0.001
        )

        assertEquals(
            DashboardScheduleStatus.NORMAL,
            result.scheduleStatus
        )
    }

    @Test
    fun excludeMasteredAyahsFromNextSession() =
        runBlocking {

            val result = useCase() as DashboardState.Ready

            assertEquals(
                3,
                result.nextSessionAyahCount
            )

            assertEquals(
                listOf(1, 3, 5),
                result.nextSessionRanges.map {
                    it.firstAyah
                }
            )
        }

    @Test
    fun selectEarliestAvailableSession() = runBlocking {

        storedSessions.clear()

        storedSessions.add(
            session(
                id = 1001L,
                date = startDate.plusDays(2)
            )
        )

        storedSessions.add(
            session(
                id = 1002L,
                date = startDate.minusDays(1)
            )
        )

        storedSessions.add(
            session(
                id = 1003L,
                status = SessionStatus.SUPERSEDED
            )
        )

        storedSessions.add(
            session(id = 1000L)
        )

        val result = useCase() as DashboardState.Ready

        assertEquals(
            1000L,
            result.nextSession!!.id
        )
    }

    @Test
    fun handleNoActiveGoal() = runBlocking {

        goal = null

        assertEquals(
            DashboardState.NoActiveGoal(
                locationRequired = false
            ),
            useCase()
        )
    }

    @Test
    fun requestLocationOnFirstSetup() = runBlocking {

        goal = null

        location = null

        assertEquals(
            DashboardState.NoActiveGoal(
                locationRequired = true
            ),
            useCase()
        )
    }

    @Test
    fun showNoActiveScheduleWarning() = runBlocking {

        storedSchedules[0] =
            storedSchedules[0].copy(
                isEnabled = false
            )

        val result = useCase() as DashboardState.Ready

        assertEquals(
            DashboardScheduleStatus.NO_ACTIVE_SCHEDULE,
            result.scheduleStatus
        )

        assertTrue(result.showNoActiveScheduleWarning)
        assertFalse(result.showNoTimeLeftWarning)
        assertNull(result.nextSession)
    }

    @Test
    fun showNoTimeLeftWarning() = runBlocking {

        currentTime = startDate.plusDays(5)
            .atTime(10, 0)
            .atZone(zone)
            .toInstant()

        val result = useCase() as DashboardState.Ready

        assertEquals(
            DashboardScheduleStatus.NO_TIME_LEFT,
            result.scheduleStatus
        )

        assertTrue(result.showNoTimeLeftWarning)

        assertFalse(
            result.showNoActiveScheduleWarning
        )
    }

    @Test
    fun handlePlanNotReady() = runBlocking {

        storedSessions.clear()

        val result = useCase() as DashboardState.Ready

        assertEquals(
            DashboardScheduleStatus.PLAN_NOT_READY,
            result.scheduleStatus
        )

        assertEquals(5, result.availableSlotCount)
        assertNull(result.nextSession)
    }

    @Test
    fun showGoalCompletionPending() = runBlocking {

        masteredIds = (1..20).toSet()

        val result = useCase() as DashboardState.Ready

        assertEquals(
            DashboardScheduleStatus.GOAL_COMPLETION_PENDING,
            result.scheduleStatus
        )

        assertEquals(
            100.0,
            result.progressPercent,
            0.001
        )

        assertNull(result.nextSession)
    }

    @Test
    fun showPermissionWarnings() = runBlocking {

        permissions = DashboardReminderPermissions(
            notificationsGranted = false,
            exactAlarmGranted = false,
            batteryOptimizationIgnored = false
        )

        val result = useCase() as DashboardState.Ready

        assertTrue(result.showNotificationWarning)
        assertTrue(result.showExactAlarmWarning)

        assertEquals(
            DashboardScheduleStatus.NORMAL,
            result.scheduleStatus
        )
    }

    @Test
    fun forAllActiveReturnsOneStatePerActiveGoal() = runBlocking {

        val states = useCase.forAllActive()

        assertEquals(1, states.size)
        assertTrue(states.single() is DashboardState.Ready)
    }

    @Test
    fun showCapacityWarning() = runBlocking {

        goal = goal!!.copy(
            capacityPerSession = 1.0
        )

        val result = useCase() as DashboardState.Ready

        assertTrue(result.warnings.any {

            it.type ==
                    PlanWarningType.AVERAGE_OVER_CAPACITY
        })
    }

    @Test
    fun handleMissingLocation() = runBlocking {

        // Lokasi hanya wajib untuk jadwal berbasis waktu salat
        storedSchedules[0] = storedSchedules[0].copy(
            kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR,
            timeOfDayMinutes = null,
            endRule = EndRule.UNTIL_DHUHR,
            endMinutes = null
        )

        location = null

        val result = useCase() as DashboardState.Ready

        assertEquals(
            DashboardScheduleStatus.LOCATION_REQUIRED,
            result.scheduleStatus
        )
    }

    @Test
    fun handleUnsupportedPrayerMethod() = runBlocking {

        // Lokasi hanya wajib untuk jadwal berbasis waktu salat
        storedSchedules[0] = storedSchedules[0].copy(
            kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR,
            timeOfDayMinutes = null,
            endRule = EndRule.UNTIL_DHUHR,
            endMinutes = null
        )

        methodKey = "UNKNOWN"

        val result = useCase() as DashboardState.Ready

        assertEquals(
            DashboardScheduleStatus.UNSUPPORTED_PRAYER_METHOD,
            result.scheduleStatus
        )
    }

    @Test
    fun handleInvalidAyahData() = runBlocking {

        goal = goal!!.copy(startAyahId = 0)

        assertEquals(
            DashboardState.DataError(
                goalId = 1L,
                code = CreateGoalError.AYAH_NOT_FOUND
            ),
            useCase()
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