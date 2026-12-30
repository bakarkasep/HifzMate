package lat.palm.hifzmate.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ManageReminderScheduleUseCaseTest {

    private val now = Instant.parse("2026-01-01T00:00:00Z")

    private val events = mutableListOf<String>()

    private val repository = FakeScheduleRepository(events)

    private val clock = object : Clock {
        override fun now(): Instant = now
    }

    private val transactionRunner = object : TransactionRunner {

        override suspend fun <T> run(
            block: suspend () -> T
        ): T {
            val snapshot = repository.snapshot()

            events.add("transaction_start")

            try {
                val result = block()

                events.add("transaction_end")

                return result

            } catch (error: Throwable) {

                repository.restoreSnapshot(snapshot)

                events.add("transaction_rollback")

                throw error
            }
        }
    }

    private val scheduler = object : ReminderScheduler {

        override suspend fun reschedule(goalId: Long) {
            events.add("reschedule")
        }

        override suspend fun cancelForSession(sessionId: Long) {}

        override suspend fun rescheduleAll() {}
    }

    private val useCase = ManageReminderScheduleUseCase(
        schedules = repository,
        transactionRunner = transactionRunner,
        clock = clock,
        recalculator = {
            events.add("recalculate")
        },
        scheduler = scheduler
    )

    private fun draft(
        minute: Int = 480,
        label: String = "Hafalan Pagi",
        enabled: Boolean = true
    ): ReminderSchedule {

        return ReminderSchedule(
            id = 0L,
            goalId = 1L,
            label = label,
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
    fun addValidSchedule() = runBlocking {

        val result = useCase.add(1L, draft())

        assertEquals(Outcome.Success, result)
        assertEquals(1, repository.getAll(1L).size)

        assertEquals(
            listOf(
                "transaction_start",
                "insert",
                "configured",
                "transaction_end",
                "recalculate",
                "reschedule"
            ),
            events
        )
    }

    @Test
    fun rejectEmptyLabel() = runBlocking {

        val result = useCase.add(
            1L,
            draft(label = "")
        )

        assertEquals(
            Outcome.Failure(ScheduleError.EMPTY_LABEL),
            result
        )

        assertTrue(repository.getAll(1L).isEmpty())
        assertFalse(events.contains("recalculate"))
        assertFalse(events.contains("reschedule"))
    }

    @Test
    fun rejectDuplicateSchedule() = runBlocking {

        useCase.add(1L, draft())
        events.clear()

        val result = useCase.add(1L, draft())

        assertEquals(
            Outcome.Failure(
                ScheduleError.DUPLICATE_SCHEDULE
            ),
            result
        )

        assertEquals(1, repository.getAll(1L).size)
        assertFalse(events.contains("reschedule"))
    }

    @Test
    fun rejectEighthActiveSchedule() = runBlocking {

        repeat(7) { index ->
            useCase.add(
                1L,
                draft(minute = 480 + index * 60)
            )
        }

        val result = useCase.add(
            1L,
            draft(minute = 900)
        )

        assertEquals(
            Outcome.Failure(
                ScheduleError.MAX_ACTIVE_REACHED
            ),
            result
        )

        assertEquals(7, repository.countEnabled(1L))
    }

    @Test
    fun updateExistingSchedule() = runBlocking {

        useCase.add(1L, draft())

        val existing = repository.getAll(1L).first()

        val result = useCase.update(
            existing.copy(label = "Hafalan Baru")
        )

        assertEquals(Outcome.Success, result)

        assertEquals(
            "Hafalan Baru",
            repository.getAll(1L).first().label
        )
    }

    @Test
    fun enableSchedule() = runBlocking {

        useCase.add(
            1L,
            draft(enabled = false)
        )

        val schedule = repository.getAll(1L).first()

        val result = useCase.setEnabled(
            1L,
            schedule.id,
            true
        )

        assertEquals(Outcome.Success, result)
        assertEquals(1, repository.countEnabled(1L))
    }

    @Test
    fun disableLastSchedule() = runBlocking {

        useCase.add(1L, draft())

        val schedule = repository.getAll(1L).first()

        events.clear()

        val result = useCase.setEnabled(
            1L,
            schedule.id,
            false
        )

        assertEquals(Outcome.Success, result)
        assertEquals(0, repository.countEnabled(1L))
        assertFalse(events.contains("restore_defaults"))
        assertTrue(events.contains("recalculate"))
        assertTrue(events.contains("reschedule"))
    }

    @Test
    fun rejectEnablingDuplicateSchedule() = runBlocking {

        useCase.add(1L, draft())

        useCase.add(
            1L,
            draft(enabled = false)
        )

        val disabledSchedule = repository.getAll(1L)
            .first { !it.isEnabled }

        val result = useCase.setEnabled(
            1L,
            disabledSchedule.id,
            true
        )

        assertEquals(
            Outcome.Failure(
                ScheduleError.DUPLICATE_SCHEDULE
            ),
            result
        )

        assertEquals(1, repository.countEnabled(1L))
    }

    @Test
    fun deleteSchedule() = runBlocking {

        useCase.add(1L, draft())

        val schedule = repository.getAll(1L).first()

        events.clear()

        val result = useCase.delete(
            1L,
            schedule.id
        )

        assertEquals(Outcome.Success, result)
        assertTrue(repository.getAll(1L).isEmpty())

        assertFalse(events.contains("restore_defaults"))
        assertTrue(events.contains("soft_delete"))
        assertTrue(events.contains("recalculate"))
        assertTrue(events.contains("reschedule"))
    }

    @Test
    fun restoreDefaultSchedules() = runBlocking {

        val result = useCase.restoreDefaults(1L)

        assertEquals(Outcome.Success, result)

        assertEquals(
            listOf(
                "transaction_start",
                "restore_defaults",
                "configured",
                "transaction_end",
                "recalculate",
                "reschedule"
            ),
            events
        )
    }

    @Test
    fun restoreDefaultsCreatesTwoActiveDefaults() = runBlocking {

        assertEquals(Outcome.Success, useCase.restoreDefaults(1L))

        val active = repository.getEnabled(1L)

        assertEquals(2, active.size)
        assertEquals(setOf(PrayerKey.FAJR, PrayerKey.ISHA), active.map { it.prayerKey }.toSet())
        assertTrue(active.all { it.source == ScheduleSource.DEFAULT })

        // Pemulihan berulang tidak menduplikasi jadwal bawaan.
        assertEquals(Outcome.Success, useCase.restoreDefaults(1L))
        assertEquals(2, repository.countEnabled(1L))
    }

    @Test
    fun restoreDefaultsPreservesThreeCustomSchedules() = runBlocking {

        repeat(3) { index ->
            assertEquals(
                Outcome.Success,
                useCase.add(1L, draft(minute = 480 + index * 60))
            )
        }

        assertEquals(Outcome.Success, useCase.restoreDefaults(1L))
        val active = repository.getEnabled(1L)

        assertEquals(5, active.size)
        assertEquals(3, active.count { it.source == ScheduleSource.USER })
        assertEquals(2, active.count { it.source == ScheduleSource.DEFAULT })
    }

    @Test
    fun restoreDefaultsRollsBackWhenLimitExceeded() = runBlocking {

        repeat(6) { index ->
            assertEquals(
                Outcome.Success,
                useCase.add(1L, draft(minute = 480 + index * 60))
            )
        }

        val before = repository.getAll(1L)

        events.clear()

        assertEquals(
            Outcome.Failure(ScheduleError.MAX_ACTIVE_REACHED),
            useCase.restoreDefaults(1L)
        )

        assertEquals(before, repository.getAll(1L))
        assertEquals(6, repository.countEnabled(1L))
        assertTrue(events.contains("transaction_rollback"))
        assertFalse(events.contains("configured"))
        assertFalse(events.contains("recalculate"))
        assertFalse(events.contains("reschedule"))
    }

    @Test
    fun restoreDefaultsRollsBackDuplicatePrayerSchedule() = runBlocking {

        val customFajr = draft().copy(
            label = "Subuh khusus",
            kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR,
            timeOfDayMinutes = null,
            endRule = EndRule.UNTIL_DHUHR,
            endMinutes = null
        )

        assertEquals(Outcome.Success, useCase.add(1L, customFajr))

        val before = repository.getAll(1L)

        events.clear()

        assertEquals(
            Outcome.Failure(ScheduleError.DUPLICATE_SCHEDULE),
            useCase.restoreDefaults(1L)
        )

        assertEquals(before, repository.getAll(1L))
        assertTrue(events.contains("transaction_rollback"))
        assertFalse(events.contains("recalculate"))
        assertFalse(events.contains("reschedule"))
    }

    private class FakeScheduleRepository(
        private val events: MutableList<String>
    ) : ReminderScheduleRepository {

        private val items = mutableListOf<ReminderSchedule>()

        private var nextId = 1L

        fun snapshot(): Pair<List<ReminderSchedule>, Long> =
            items.toList() to nextId

        fun restoreSnapshot(snapshot: Pair<List<ReminderSchedule>, Long>) {
            items.clear()
            items.addAll(snapshot.first)
            nextId = snapshot.second
        }

        override fun observeByGoal(
            goalId: Long
        ): Flow<List<ReminderSchedule>> = flow {
            emit(getAll(goalId))
        }

        override suspend fun getAll(
            goalId: Long
        ): List<ReminderSchedule> {

            return items.filter {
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
        ): Int {

            return getEnabled(goalId).size
        }

        override suspend fun insert(
            schedule: ReminderSchedule
        ): Long {

            val id = nextId++

            items.add(schedule.copy(id = id))

            events.add("insert")

            return id
        }

        override suspend fun update(
            schedule: ReminderSchedule
        ) {

            val index = items.indexOfFirst {
                it.id == schedule.id
            }

            items[index] = schedule

            events.add("update")
        }

        override suspend fun softDelete(
            scheduleId: Long,
            now: Instant
        ) {

            val index = items.indexOfFirst {
                it.id == scheduleId
            }

            items[index] = items[index].copy(
                deletedAt = now
            )

            events.add("soft_delete")
        }

        override suspend fun ensureDefaults(
            goalId: Long
        ) {}

        override suspend fun restoreDefaults(
            goalId: Long
        ) {
            events.add("restore_defaults")

            val fajr = ReminderSchedule(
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

            val isha = fajr.copy(
                label = "Isya",
                prayerKey = PrayerKey.ISHA,
                endRule = EndRule.END_OF_DAY
            )

            for (defaultSchedule in listOf(fajr, isha)) {

                val index = items.indexOfFirst {
                    it.goalId == goalId &&
                        it.source == ScheduleSource.DEFAULT &&
                        it.prayerKey == defaultSchedule.prayerKey
                }

                if (index >= 0) {
                    items[index] = defaultSchedule.copy(
                        id = items[index].id
                    )
                } else {
                    items.add(defaultSchedule.copy(id = nextId++))
                }
            }
        }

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
}