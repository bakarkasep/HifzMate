package lat.palm.hifzmate.domain.usecase

import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.logic.*
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CalculatePlanUseCaseTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private val monday = LocalDate.of(2026, 1, 5)

    private val friday = monday.plusDays(4)

    private var currentTime = monday
        .atTime(10, 0)
        .atZone(zone)
        .toInstant()

    private var location: GeoLocation? = GeoLocation(
        latitude = -6.9175,
        longitude = 107.6191,
        zoneId = zone,
        cityName = "Bandung"
    )

    private var methodKey = "KEMENAG"

    private var masteredIds = emptySet<Int>()

    private val quranReader = FakeReader()

    private val clock = object : Clock {

        override fun now(): Instant = currentTime
    }

    private val settingsRepository =
        object : UserSettingsRepository {

            override suspend fun get(): UserSettings {
                return UserSettings(
                    location = location,
                    prayerMethodKey = methodKey
                )
            }

            override suspend fun saveLocation(l: GeoLocation) {
                location = l
            }

            override suspend fun saveMethod(key: String) {
                methodKey = key
            }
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
                        .atZone(location.zoneId)
                        .toInstant(),

                    dhuhr = date.atTime(12, 0)
                        .atZone(location.zoneId)
                        .toInstant(),

                    isha = date.atTime(19, 0)
                        .atZone(location.zoneId)
                        .toInstant()
                )
            }
        }

    private val useCase = CalculatePlanUseCase(
        quranReader = quranReader,
        settingsRepository = settingsRepository,
        slotBuilder = SlotBuilder(prayerCalculator),
        clock = clock,
        getMasteredIds = { _, startId, endId ->

            masteredIds.filter {
                it in startId..endId
            }.toSet()
        }
    )

    private fun request(): GoalPlanRequest {

        return GoalPlanRequest(
            userId = 1L,
            range = RangeResult.Valid(1, 20),
            startDate = monday,
            deadlineDate = friday
        )
    }

    private fun customSchedule(
        minute: Int = 480,
        enabled: Boolean = true
    ): ReminderSchedule {

        return ReminderSchedule(
            id = 0L,
            goalId = 0L,
            label = "Hafalan",
            kind = ScheduleKind.CUSTOM_TIME,
            prayerKey = null,
            offsetMinutes = 0,
            timeOfDayMinutes = minute,
            endRule = EndRule.FIXED_MINUTES,
            endMinutes = 30,
            isEnabled = enabled,
            source = ScheduleSource.USER,
            deletedAt = null
        )
    }

    @Test
    fun calculateNineAvailableSlots() = runBlocking {

        val result = useCase(request())

        assertTrue(result is GoalPlanResult.Ready)

        val ready = result as GoalPlanResult.Ready

        assertEquals(9, ready.availableSlotCount)
        assertEquals(9, ready.sessionCount)
        assertEquals(20, ready.remainingAyahCount)
        assertEquals(60.0, ready.remainingWeight, 1e-9)
        assertEquals(2, ready.schedules.size)
        assertFalse(ready.hasWarning)
    }

    @Test
    fun calculateBeforeFajr() = runBlocking {

        currentTime = monday.atTime(3, 0)
            .atZone(zone)
            .toInstant()

        val result = useCase(request())
                as GoalPlanResult.Ready

        assertEquals(10, result.availableSlotCount)
    }

    @Test
    fun rejectInvalidDeadline() = runBlocking {

        val result = useCase(
            request().copy(deadlineDate = monday.minusDays(1))
        )

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.INVALID_DEADLINE
            ),
            result
        )
    }

    @Test
    fun acceptDeadlineToday() = runBlocking {

        // Senin 10:00: Subuh sudah lewat, hanya Isya (19:00) yang tersisa
        val result = useCase(
            request().copy(deadlineDate = monday)
        )

        assertTrue(result is GoalPlanResult.Ready)

        assertEquals(
            1,
            (result as GoalPlanResult.Ready).availableSlotCount
        )
    }

    @Test
    fun freeHourScheduleNeedsNoLocation() = runBlocking {

        location = null

        val result = useCase(
            request().copy(
                schedules = listOf(customSchedule(minute = 1080))
            )
        )

        assertTrue(result is GoalPlanResult.Ready)

        assertTrue(
            (result as GoalPlanResult.Ready).sessionCount >= 1
        )
    }

    @Test
    fun prayerScheduleStillNeedsLocation() = runBlocking {

        location = null

        val result = useCase(
            request().copy(
                schedules = listOf(TargetSchedules.subuh())
            )
        )

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.LOCATION_REQUIRED
            ),
            result
        )
    }

    @Test
    fun rejectMissingLocation() = runBlocking {

        location = null

        val result = useCase(request())

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.LOCATION_REQUIRED
            ),
            result
        )
    }

    @Test
    fun rejectUnsupportedPrayerMethod() = runBlocking {

        methodKey = "UNKNOWN"

        val result = useCase(request())

        assertEquals(
            GoalPlanResult.UnsupportedPrayerMethod(
                "UNKNOWN"
            ),
            result
        )
    }

    @Test
    fun rejectEmptySchedules() = runBlocking {

        val result = useCase(
            request().copy(schedules = emptyList())
        )

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.NO_ACTIVE_SCHEDULE
            ),
            result
        )
    }

    @Test
    fun rejectDisabledSchedules() = runBlocking {

        val result = useCase(
            request().copy(
                schedules = listOf(
                    customSchedule(enabled = false)
                )
            )
        )

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.NO_ACTIVE_SCHEDULE
            ),
            result
        )
    }

    @Test
    fun rejectWhenNoTimeLeft() = runBlocking {

        currentTime = friday.atTime(20, 0)
            .atZone(zone)
            .toInstant()

        val result = useCase(request())

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.NO_TIME_LEFT
            ),
            result
        )
    }

    @Test
    fun excludeMasteredAyahs() = runBlocking {

        masteredIds = setOf(2, 6)

        val result = useCase(request())
                as GoalPlanResult.Ready

        assertEquals(
            listOf(2, 6),
            result.skippedAyahIds
        )

        assertEquals(18, result.remainingAyahCount)
        assertEquals(54.0, result.remainingWeight, 1e-9)

        assertFalse(result.remaining.any {
            it.id in masteredIds
        })
    }

    @Test
    fun rejectWhenAllAyahsMastered() = runBlocking {

        masteredIds = (1..20).toSet()

        val result = useCase(request())

        assertEquals(
            GoalPlanResult.Rejected(
                code = CreateGoalError.NOTHING_TO_MEMORIZE,
                skippedAyahIds = (1..20).toList()
            ),
            result
        )
    }

    @Test
    fun rejectInvalidRange() = runBlocking {

        val result = useCase(
            request().copy(
                range = RangeResult.Invalid(
                    "Rentang tidak valid"
                )
            )
        )

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.INVALID_RANGE
            ),
            result
        )
    }

    @Test
    fun rejectNonexistentAyah() = runBlocking {

        val result = useCase(
            request().copy(
                range = RangeResult.Valid(0, 20)
            )
        )

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.AYAH_NOT_FOUND
            ),
            result
        )
    }

    @Test
    fun allowPlanWithCapacityWarning() = runBlocking {

        val result = useCase(
            request().copy(capacityPerSession = 1.0)
        ) as GoalPlanResult.Ready

        assertTrue(result.hasWarning)

        assertTrue(result.plan.warnings.any {
            it.type ==
                    PlanWarningType.AVERAGE_OVER_CAPACITY
        })
    }

    @Test
    fun rejectInvalidCapacity() = runBlocking {

        val result = useCase(
            request().copy(capacityPerSession = 0.0)
        )

        assertEquals(
            GoalPlanResult.InvalidCapacity,
            result
        )
    }

    @Test
    fun rejectNonFiniteAndNegativeCapacity() = runBlocking {
        for (capacity in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -0.5)) {
            assertEquals(
                GoalPlanResult.InvalidCapacity,
                useCase(request().copy(capacityPerSession = capacity))
            )
        }
    }

    @Test
    fun acceptPositiveFractionalCapacityAsWarning() = runBlocking {
        val result = useCase(request().copy(capacityPerSession = 1.5)) as GoalPlanResult.Ready
        assertTrue(result.hasWarning)
        val warning = result.plan.warnings.single {
            it.type == PlanWarningType.AVERAGE_OVER_CAPACITY
        }
        assertEquals(1.5, requireNotNull(warning.capacity), 1e-9)
    }

    @Test
    fun rejectDuplicateSchedules() = runBlocking {

        val result = useCase(
            request().copy(
                schedules = listOf(
                    customSchedule(),
                    customSchedule()
                )
            )
        )

        assertEquals(
            GoalPlanResult.ScheduleRejected(
                ScheduleError.DUPLICATE_SCHEDULE
            ),
            result
        )
    }

    @Test
    fun rejectZeroLengthSlots() = runBlocking {

        val result = useCase(
            request().copy(
                schedules = listOf(
                    customSchedule(minute = 1439)
                )
            )
        )

        assertEquals(
            GoalPlanResult.Rejected(
                CreateGoalError.NO_TIME_LEFT
            ),
            result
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
        ): Boolean {

            return ayahs.any { it.id == id }
        }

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