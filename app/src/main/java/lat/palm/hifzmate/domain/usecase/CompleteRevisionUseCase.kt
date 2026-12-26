package lat.palm.hifzmate.domain.usecase

import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.RevisionRepository
import lat.palm.hifzmate.domain.repository.TransactionRunner

/** PENDING -> DONE. Tidak ada efek samping ke progres hafalan. */
class CompleteRevisionUseCase(
    private val revisions: RevisionRepository,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock
) {
    suspend operator fun invoke(revisionId: Long): CompleteRevisionResult =
        transactionRunner.run {
            val item = revisions.getById(revisionId)
                ?: return@run CompleteRevisionResult.Rejected(RevisionError.ITEM_NOT_FOUND)
            if (item.status == RevisionStatus.DONE) {
                return@run CompleteRevisionResult.Rejected(RevisionError.ALREADY_DONE)
            }
            val now = clock.now()
            revisions.markDone(revisionId, now)
            CompleteRevisionResult.Completed(
                item.copy(status = RevisionStatus.DONE, completedAt = now)
            )
        }
}
