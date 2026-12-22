package lat.palm.hifzmate.domain.usecase

import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import java.time.Instant

class MarkMissedSessionsUseCase(
    private val sessions: SessionRepository,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
    private val recordSessionMissed:
    suspend (MemorizationSession, Instant) -> Unit
) {

    suspend operator fun invoke(): MarkMissedResult {

        return transactionRunner.run {

            val now = clock.now()

            val candidates = sessions
                .getOpenPastWindow(now)
                .distinctBy { it.id }

            val missedSessionIds =
                mutableListOf<Long>()

            val affectedGoalIds =
                mutableSetOf<Long>()

            for (candidate in candidates) {

                // Ambil kondisi sesi terbaru
                val session = sessions.getById(
                    candidate.id
                ) ?: continue

                // Hanya sesi yang belum dilaporkan
                val isOpen =
                    session.status == SessionStatus.SCHEDULED ||
                            session.status == SessionStatus.NOTIFIED

                if (!isOpen) {
                    continue
                }

                // Pastikan batas waktu sudah terlewati
                if (!session.windowEndAt.isBefore(now)) {
                    continue
                }

                // Ubah status menjadi MISSED
                sessions.updateStatus(
                    sessionId = session.id,
                    status = SessionStatus.MISSED,
                    now = now
                )

                // Catat riwayat SESSION_MISSED
                recordSessionMissed(
                    session,
                    now
                )

                missedSessionIds.add(session.id)

                affectedGoalIds.add(session.goalId)
            }

            MarkMissedResult(
                sessionIds = missedSessionIds.toList(),
                affectedGoalIds = affectedGoalIds.toSet()
            )
        }
    }
}