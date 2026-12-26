package lat.palm.hifzmate.domain.usecase

import java.time.LocalDate
import java.time.ZoneId
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.RevisionRepository
import lat.palm.hifzmate.domain.repository.TransactionRunner

/**
 * Membuat jadwal murajaah secara manual: satu baris per jeda yang dipilih.
 * Rentang ayat bebas (tidak harus sudah dikuasai). Tidak mengubah progres, rencana, atau alarm hafalan.
 */
class CreateRevisionPlanUseCase(
    private val getActiveGoal: suspend () -> MemorizationGoal?,
    private val ayahExists: suspend (Int) -> Boolean,
    private val revisions: RevisionRepository,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
    private val zone: ZoneId = ZoneId.systemDefault()
) {
    suspend operator fun invoke(
        startAyahId: Int,
        endAyahId: Int,
        intervals: Set<RevisionInterval>,
        sourceSessionId: Long? = null,
        baseDate: LocalDate? = null
    ): CreateRevisionResult {
        if (intervals.isEmpty()) return CreateRevisionResult.Rejected(RevisionError.NO_INTERVAL_SELECTED)
        if (startAyahId > endAyahId) return CreateRevisionResult.Rejected(RevisionError.INVALID_RANGE)
        val goal = getActiveGoal()
            ?: return CreateRevisionResult.Rejected(RevisionError.NO_ACTIVE_GOAL)
        if (!ayahExists(startAyahId) || !ayahExists(endAyahId)) {
            return CreateRevisionResult.Rejected(RevisionError.AYAH_NOT_FOUND)
        }

        val now = clock.now()
        val base = baseDate ?: now.atZone(zone).toLocalDate()
        val items = intervals.sortedBy { it.days }.mapIndexed { index, interval ->
            RevisionItem(
                userId = goal.userId,
                goalId = goal.id,
                sourceSessionId = sourceSessionId,
                startAyahId = startAyahId,
                endAyahId = endAyahId,
                scheduledDate = base.plusDays(interval.days),
                stage = index + 1,
                status = RevisionStatus.PENDING,
                createdAt = now
            )
        }

        val ids = transactionRunner.run { revisions.insertAll(items) }
        return CreateRevisionResult.Created(items.mapIndexed { i, item -> item.copy(id = ids[i]) })
    }
}
