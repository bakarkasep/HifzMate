package lat.palm.hifzmate.domain.usecase

import lat.palm.hifzmate.domain.model.DeleteGoalResult
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduler
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.domain.repository.TransactionRunner
import java.util.concurrent.CancellationException

/**
 * Menghentikan ("menghapus") satu target aktif: target diarsipkan, sesi yang
 * belum berlangsung ditandai SUPERSEDED, dan alarmnya dibatalkan. Riwayat laporan
 * dan ayat yang sudah dihafal tetap tersimpan.
 */
class DeleteGoalUseCase(
    private val goals: GoalRepository,
    private val sessions: SessionRepository,
    private val transactionRunner: TransactionRunner,
    private val scheduler: ReminderScheduler,
    private val clock: Clock
) {

    suspend operator fun invoke(goalId: Long): DeleteGoalResult {

        val result: DeleteGoalResult = transactionRunner.run {

            val goal = goals.getById(goalId)
                ?: return@run DeleteGoalResult.GoalNotFound

            if (goal.status != GoalStatus.ACTIVE) {
                return@run DeleteGoalResult.GoalNotActive
            }

            val now = clock.now()

            goals.archive(goalId, now)
            sessions.supersedeFuture(goalId, now)

            DeleteGoalResult.Deleted(goalId)
        }

        if (result is DeleteGoalResult.Deleted) {

            try {
                scheduler.reschedule(goalId)

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                return result.copy(reminderSchedulingFailed = true)
            }
        }

        return result
    }
}
