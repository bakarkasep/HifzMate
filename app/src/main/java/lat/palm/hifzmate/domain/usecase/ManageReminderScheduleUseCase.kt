package lat.palm.hifzmate.domain.usecase

import lat.palm.hifzmate.domain.logic.ScheduleValidator
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*

class ManageReminderScheduleUseCase(
    private val schedules: ReminderScheduleRepository,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
    private val recalculator: suspend (Long) -> Unit,
    private val scheduler: ReminderScheduler,
    private val durationRange: IntRange? = null
) {

    suspend fun add(
        goalId: Long,
        draft: ReminderSchedule
    ): Outcome<ScheduleError> = mutate(goalId) {

        val candidate = draft.copy(
            id = 0L,
            goalId = goalId,
            source = ScheduleSource.USER,
            deletedAt = null
        )

        val result = ScheduleValidator.validate(
            candidate = candidate,
            existingSchedules = schedules.getAll(goalId),
            durationRange = durationRange
        )

        if (result == Outcome.Success) {
            schedules.insert(candidate)
        }

        result
    }

    suspend fun update(
        schedule: ReminderSchedule
    ): Outcome<ScheduleError> = mutate(schedule.goalId) {

        val existing = getSchedule(
            schedule.goalId,
            schedule.id
        )

        val candidate = schedule.copy(
            source = existing.source,
            deletedAt = existing.deletedAt
        )

        val result = ScheduleValidator.validate(
            candidate = candidate,
            existingSchedules = schedules.getAll(
                candidate.goalId
            ),
            editingScheduleId = candidate.id,
            durationRange = durationRange
        )

        if (result == Outcome.Success) {
            schedules.update(candidate)
        }

        result
    }

    suspend fun setEnabled(
        goalId: Long,
        scheduleId: Long,
        enabled: Boolean
    ): Outcome<ScheduleError> = mutate(goalId) {

        val existing = getSchedule(goalId, scheduleId)

        val candidate = existing.copy(
            isEnabled = enabled
        )

        val result = if (enabled) {
            ScheduleValidator.validate(
                candidate = candidate,
                existingSchedules = schedules.getAll(goalId),
                editingScheduleId = scheduleId,
                durationRange = durationRange
            )
        } else {
            Outcome.Success
        }

        if (result == Outcome.Success) {
            schedules.update(candidate)
        }

        result
    }

    suspend fun delete(
        goalId: Long,
        scheduleId: Long
    ): Outcome<ScheduleError> = mutate(goalId) {

        getSchedule(goalId, scheduleId)

        schedules.softDelete(
            scheduleId,
            clock.now()
        )

        Outcome.Success
    }

    // Pemulihan wajib memenuhi aturan jumlah dan duplikasi jadwal.
    // Exception internal memastikan TransactionRunner melakukan rollback.
    suspend fun restoreDefaults(
        goalId: Long
    ): Outcome<ScheduleError> {

        return try {
            mutate(goalId) {
                schedules.restoreDefaults(goalId)

                val restored = schedules.getAll(goalId)

                for (candidate in restored.filter {
                    it.isEnabled && it.deletedAt == null
                }) {
                    val validation = ScheduleValidator.validate(
                        candidate = candidate,
                        existingSchedules = restored,
                        editingScheduleId = candidate.id,
                        durationRange = durationRange
                    )

                    if (validation is Outcome.Failure) {
                        throw RestoreRejected(validation.code)
                    }
                }

                Outcome.Success
            }

        } catch (rejected: RestoreRejected) {

            Outcome.Failure(rejected.code)
        }
    }

    private class RestoreRejected(
        val code: ScheduleError
    ) : RuntimeException()

    private suspend fun getSchedule(
        goalId: Long,
        scheduleId: Long
    ): ReminderSchedule {

        return requireNotNull(
            schedules.getAll(goalId).find {
                it.id == scheduleId &&
                        it.deletedAt == null
            }
        ) {
            "Schedule $scheduleId not found in goal $goalId"
        }
    }

    private suspend fun mutate(
        goalId: Long,
        operation: suspend () -> Outcome<ScheduleError>
    ): Outcome<ScheduleError> {

        val result = transactionRunner.run {

            val outcome = operation()

            if (outcome == Outcome.Success) {
                schedules.markConfigured(goalId)
            }

            outcome
        }

        if (result == Outcome.Success) {
            recalculator(goalId)
            scheduler.reschedule(goalId)
        }

        return result
    }
}