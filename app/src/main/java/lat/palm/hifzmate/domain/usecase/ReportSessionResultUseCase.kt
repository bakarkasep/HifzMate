package lat.palm.hifzmate.domain.usecase

import java.util.concurrent.CancellationException
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*

/**
 * Menyimpan laporan pertama atau koreksi untuk sesi yang sudah dimulai.
 *
 * Tidak mengakses Room/Android: getMasteredIds memakai kontrak lambda yang juga
 * dipakai use case perencanaan, dan recordSessionReported dihubungkan ke ProgressRecorder.
 * Exception saat penyimpanan sengaja diteruskan agar TransactionRunner melakukan rollback.
 * Alarm dan kalkulasi ulang tidak pernah dipanggil di dalam transaksi laporan.
 */
class ReportSessionResultUseCase(
    private val goals: GoalRepository,
    private val sessions: SessionRepository,
    private val records: MemorizationRecordRepository,
    private val memorizedAyahs: MemorizedAyahRepository,
    private val quranReader: QuranReader,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
    private val scheduler: ReminderScheduler,
    private val recalculatePlan: suspend (Long) -> RecalculatePlanResult,
    private val getMasteredIds: suspend (Long, Int, Int) -> Set<Int>,
    private val recordSessionReported:
        suspend (MemorizationGoal, MemorizationRecord, SessionStatus, Int, Boolean) -> Unit
) {
    suspend operator fun invoke(
        sessionId: Long,
        report: SessionReport,
        note: String? = null
    ): ReportSessionResult {
        val saved = transactionRunner.run { save(sessionId, report, note) }
        if (saved is SaveResult.Rejected) {
            return ReportSessionResult.Rejected(saved.error)
        }
        saved as SaveResult.Saved

        // Kegagalan alarm tidak boleh membatalkan laporan atau menghalangi hitung ulang.
        var followUpFailed = false
        try {
            scheduler.cancelForSession(sessionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            followUpFailed = true
        }

        try {
            val result = recalculatePlan(saved.goalId)
            if (result !is RecalculatePlanResult.Success || result.reminderSchedulingFailed) {
                followUpFailed = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            followUpFailed = true
        }

        return saved.result.copy(replanFailed = followUpFailed)
    }

    private suspend fun save(
        sessionId: Long,
        report: SessionReport,
        note: String?
    ): SaveResult {
        // 1. Seluruh validasi memakai data terbaru di dalam transaksi.
        val session = sessions.getById(sessionId)
            ?: return SaveResult.Rejected(ReportError.SESSION_NOT_FOUND)
        val goal = goals.getById(session.goalId)
            ?: return SaveResult.Rejected(ReportError.GOAL_COMPLETED)
        if (goal.status != GoalStatus.ACTIVE) {
            return SaveResult.Rejected(ReportError.GOAL_COMPLETED)
        }

        val now = clock.now()
        if (now.isBefore(session.scheduledAt)) {
            return SaveResult.Rejected(ReportError.SESSION_NOT_REPORTABLE)
        }

        val previous = records.getBySession(sessionId)
        val corrected = when (session.status) {
            SessionStatus.SCHEDULED, SessionStatus.NOTIFIED, SessionStatus.MISSED -> {
                if (previous != null) return SaveResult.Rejected(ReportError.SESSION_NOT_REPORTABLE)
                false
            }
            SessionStatus.COMPLETED, SessionStatus.PARTIAL, SessionStatus.FAILED -> {
                if (previous == null || previous.reportStatus != session.status) {
                    return SaveResult.Rejected(ReportError.SESSION_NOT_REPORTABLE)
                }
                true
            }
            SessionStatus.SUPERSEDED -> return SaveResult.Rejected(ReportError.SESSION_NOT_REPORTABLE)
        }

        if (session.startAyahId <= 0 ||
            session.endAyahId < session.startAyahId ||
            session.startAyahId < goal.startAyahId ||
            session.endAyahId > goal.endAyahId
        ) {
            return SaveResult.Rejected(ReportError.SESSION_NOT_REPORTABLE)
        }
        val sessionRange = session.startAyahId..session.endAyahId

        // 2. Partial boleh berada di tengah atau akhir, bukan hanya dari awal.
        val (newStatus, range) = when (report) {
            SessionReport.Completed -> SessionStatus.COMPLETED to sessionRange
            is SessionReport.Partial -> {
                if (report.startAyahId > report.endAyahId ||
                    report.startAyahId !in sessionRange ||
                    report.endAyahId !in sessionRange
                ) {
                    return SaveResult.Rejected(ReportError.INVALID_PARTIAL_RANGE)
                }
                SessionStatus.PARTIAL to (report.startAyahId..report.endAyahId)
            }
            SessionReport.Failed -> SessionStatus.FAILED to null
        }

        // ID ayat melintasi dua database tanpa FK; pastikan seluruh ayat benar-benar ada.
        val newIds: List<Int> = if (range == null) {
            emptyList()
        } else {
            val ids = quranReader.getAyahsInRange(range.first, range.last)
                .map { it.id }.sorted()
            val expectedCount = range.last.toLong() - range.first.toLong() + 1
            if (ids.size.toLong() != expectedCount || ids.withIndex().any {
                    (index, id) -> id.toLong() != range.first.toLong() + index
                }) {
                return SaveResult.Rejected(
                    if (report is SessionReport.Partial) ReportError.INVALID_PARTIAL_RANGE
                    else ReportError.SESSION_NOT_REPORTABLE
                )
            }
            ids
        }

        // Validasi rentang lama sebelum menulis (termasuk kontrak null untuk FAILED).
        val oldStart = previous?.masteredStartAyahId
        val oldEnd = previous?.masteredEndAyahId
        val oldIds = if (previous == null) {
            emptyList()
        } else if (previous.reportStatus == SessionStatus.FAILED) {
            if (oldStart != null || oldEnd != null) {
                return SaveResult.Rejected(ReportError.SESSION_NOT_REPORTABLE)
            }
            emptyList()
        } else {
            if (oldStart == null || oldEnd == null || oldStart > oldEnd ||
                oldStart !in sessionRange || oldEnd !in sessionRange
            ) {
                return SaveResult.Rejected(ReportError.SESSION_NOT_REPORTABLE)
            }
            (oldStart..oldEnd).toList()
        }
        val newIdSet = newIds.toSet()
        val toRevoke = oldIds.filter { it !in newIdSet }

        // Hitung progres nyata, bukan panjang rentang lama/baru, karena ayat mungkin
        // sudah dikuasai oleh laporan atau target lain.
        val masteredBefore = countMastered(goal)

        // 3. Simpan record lebih dulu agar FK record_id tersedia bagi memorized_ayah.
        // Jumlah baru diisi setelah master() mengembalikan angka aktual, masih dalam
        // transaksi yang sama sehingga angka sementara tidak terlihat dari luar.
        val draft = MemorizationRecord(
            id = previous?.id ?: 0L,
            sessionId = sessionId,
            reportStatus = newStatus,
            masteredStartAyahId = range?.first,
            masteredEndAyahId = range?.last,
            newAyahCount = 0,
            note = note,
            correctionCount = if (corrected) requireNotNull(previous).correctionCount + 1 else 0,
            reportedAt = previous?.reportedAt ?: now,
            updatedAt = now
        )
        val recordId = if (previous == null) {
            records.insert(draft)
        } else {
            records.update(draft)
            previous.id
        }
        check(recordId > 0L) { "ID laporan tidak valid" }

        // 4. Status sesi dan perubahan penguasaan ayat dalam transaksi yang sama.
        sessions.updateStatus(sessionId, newStatus, now)
        if (toRevoke.isNotEmpty()) {
            // Kontrak PP-1: hanya ayat MASTERED milik recordId ini yang dicabut.
            memorizedAyahs.revoke(recordId, toRevoke, now)
        }
        val newlyMastered = if (newIds.isEmpty()) 0 else memorizedAyahs.master(
            userId = goal.userId,
            goalId = goal.id,
            recordId = recordId,
            ayahIds = newIds,
            now = now
        )
        check(newlyMastered in 0..newIds.size) { "Jumlah ayat baru tidak valid" }
        val finalRecord = draft.copy(id = recordId, newAyahCount = newlyMastered)
        records.update(finalRecord)

        // 5. Riwayat melihat status dan data FINAL. Koreksi bisa berdelta negatif.
        val masteredAfter = countMastered(goal)
        val delta = masteredAfter - masteredBefore
        recordSessionReported(goal, finalRecord, session.status, delta, corrected)

        val totalInRange = goal.endAyahId.toLong() - goal.startAyahId.toLong() + 1
        return SaveResult.Saved(
            goal.id,
            ReportSessionResult.Reported(
                recordId = recordId,
                sessionStatus = newStatus,
                newlyMasteredCount = newlyMastered,
                goalCompleted = totalInRange > 0 && masteredAfter.toLong() == totalInRange
            )
        )
    }

    private suspend fun countMastered(goal: MemorizationGoal): Int =
        getMasteredIds(goal.userId, goal.startAyahId, goal.endAyahId)
            .count { it in goal.startAyahId..goal.endAyahId }

    private sealed interface SaveResult {
        data class Saved(val goalId: Long, val result: ReportSessionResult.Reported) : SaveResult
        data class Rejected(val error: ReportError) : SaveResult
    }
}
