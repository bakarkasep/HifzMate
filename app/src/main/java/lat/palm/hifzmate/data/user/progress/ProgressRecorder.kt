package lat.palm.hifzmate.data.user.progress

import java.time.Instant
import lat.palm.hifzmate.data.user.dao.MemorizedAyahDao
import lat.palm.hifzmate.data.user.dao.SessionDao
import lat.palm.hifzmate.data.user.mapper.toMillis
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationRecord
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.Plan
import lat.palm.hifzmate.domain.model.ProgressEvent
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ProgressRepository

/** Perhitungan angka riwayat, dipisah agar bisa diuji tanpa database. */
object ProgressMath {

    fun remainingAyah(totalAyah: Int, memorized: Int): Int = maxOf(0, totalAyah - memorized)

    /** Bobot tersisa per sesi tersisa; 0.0 bila tidak ada sesi tersisa atau tidak ada bobot. */
    fun idealWeight(remainingWeight: Double, remainingSessions: Int): Double =
        if (remainingSessions <= 0 || !remainingWeight.isFinite() || remainingWeight <= 0.0) {
            0.0
        } else {
            remainingWeight / remainingSessions
        }
}

/**
 * Mencatat riwayat progres. Kelima fungsi publiknya cocok dengan lambda record* di use case PP-2:
 *   recordGoalCreated   = recorder::goalCreated
 *   recordGoalChanged   = recorder::goalChanged
 *   recordRecalculated  = recorder::planRecalculated
 *   recordGoalCompleted = recorder::goalCompleted
 *   recordSessionMissed = recorder::sessionMissed
 *
 * Fungsi-fungsi ini dipanggil di dalam transaksi use case, jadi hanya memakai DAO (tanpa
 * transaksi sendiri).
 */
class ProgressRecorder(
    private val progress: ProgressRepository,
    private val goals: GoalRepository,
    private val sessionDao: SessionDao,
    private val memorizedAyahDao: MemorizedAyahDao,
    private val clock: Clock
) {

    private class Stats(
        val memorized: Int,
        val remainingAyah: Int,
        val remainingSessions: Int,
        val idealWeight: Double
    )

    suspend fun goalCreated(goal: MemorizationGoal, skippedAyahIds: List<Int>) {
        val now = clock.now()
        append(
            goal, ProgressEventType.GOAL_CREATED, now, stats(goal, now, null),
            note = skippedNote(skippedAyahIds)
        )
    }

    /** Event dicatat pada target BARU; [old] hanya dirujuk di catatan. */
    suspend fun goalChanged(
        old: MemorizationGoal,
        new: MemorizationGoal,
        skippedAyahIds: List<Int>
    ) {
        val now = clock.now()
        val skipped = skippedNote(skippedAyahIds)
        val note = listOfNotNull("target sebelumnya #${old.id}", skipped).joinToString("; ")
        append(new, ProgressEventType.GOAL_CHANGED, now, stats(new, now, null), note = note)
    }

    /** [plan] tidak dipakai; ayat tersisa dan bobotnya diambil dari [remaining]. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun planRecalculated(goal: MemorizationGoal, remaining: List<Verse>, plan: Plan) {
        val now = clock.now()
        append(goal, ProgressEventType.PLAN_RECALCULATED, now, stats(goal, now, remaining))
    }

    suspend fun goalCompleted(goal: MemorizationGoal) {
        val now = clock.now()
        val memorized = memorizedAyahDao.countMasteredInRange(
            goal.userId, goal.startAyahId, goal.endAyahId
        )
        append(
            goal, ProgressEventType.GOAL_COMPLETED, now,
            Stats(memorized, remainingAyah = 0, remainingSessions = 0, idealWeight = 0.0)
        )
    }

    suspend fun sessionMissed(session: MemorizationSession, now: Instant) {
        // FK RESTRICT menjamin target ada; bila tidak, lewati agar pekerjaan latar tidak gagal.
        val goal = goals.getById(session.goalId) ?: return
        append(
            goal, ProgressEventType.SESSION_MISSED, now, stats(goal, now, null),
            sessionId = session.id
        )
    }

    /**
     * Dipanggil SETELAH laporan dan ayat dikuasai ditulis (dalam transaksi yang sama), supaya
     * jumlah dikuasai sudah mencerminkan laporan ini. [newAyahDelta] untuk koreksi adalah selisih
     * bersih (boleh negatif).
     */
    suspend fun sessionReported(
        goal: MemorizationGoal,
        record: MemorizationRecord,
        prevStatus: SessionStatus,
        newAyahDelta: Int,
        corrected: Boolean
    ) {
        val now = clock.now()
        append(
            goal,
            if (corrected) ProgressEventType.REPORT_CORRECTED else ProgressEventType.SESSION_REPORTED,
            now, stats(goal, now, null),
            sessionId = record.sessionId,
            newAyahDelta = newAyahDelta,
            recordId = record.id,
            prevStatus = prevStatus.name,
            newStatus = record.reportStatus.name
        )
    }

    private suspend fun stats(
        goal: MemorizationGoal,
        now: Instant,
        remainingVerses: List<Verse>?
    ): Stats {
        val memorized = memorizedAyahDao.countMasteredInRange(
            goal.userId, goal.startAyahId, goal.endAyahId
        )
        val sessionsLeft = sessionDao.countRemaining(goal.id, now.toMillis())
        val weight = remainingVerses?.sumOf { it.weight }
            ?: sessionDao.sumRemainingWeight(goal.id, now.toMillis())
        return Stats(
            memorized = memorized,
            remainingAyah = remainingVerses?.size
                ?: ProgressMath.remainingAyah(goal.totalAyah, memorized),
            remainingSessions = sessionsLeft,
            idealWeight = ProgressMath.idealWeight(weight, sessionsLeft)
        )
    }

    private suspend fun append(
        goal: MemorizationGoal,
        type: ProgressEventType,
        now: Instant,
        s: Stats,
        sessionId: Long? = null,
        note: String? = null,
        newAyahDelta: Int = 0,
        recordId: Long? = null,
        prevStatus: String? = null,
        newStatus: String? = null
    ) {
        progress.append(
            ProgressEvent(
                goalId = goal.id,
                sessionId = sessionId,
                type = type,
                eventAt = now,
                memorizedTotal = s.memorized,
                remainingAyah = s.remainingAyah,
                remainingSessions = s.remainingSessions,
                newAyahDelta = newAyahDelta,
                idealWeight = s.idealWeight,
                calcVersion = goal.calcVersion,
                note = note,
                recordId = recordId,
                prevStatus = prevStatus,
                newStatus = newStatus
            )
        )
    }

    private fun skippedNote(ids: List<Int>): String? =
        if (ids.isEmpty()) null else "${ids.size} ayat dilewati"
}
