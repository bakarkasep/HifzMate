package lat.palm.hifzmate.background

import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduler
import lat.palm.hifzmate.domain.repository.SessionRepository

/**
 * Semua yang dibutuhkan receiver dan worker, dikumpulkan di satu tempat. AppContainer (milik Anggota 1)
 * yang membuatnya, jadi receiver dan worker tidak membuat repository sendiri (Langkah 6.6).
 *
 * Use case milik Anggota 2 dipasang sebagai lambda supaya paket ini tidak bergantung pada nama
 * kelasnya; hanya AppContainer yang menyebut kelas itu.
 */
class BackgroundGraph(
    val sessions: SessionRepository,
    val goals: GoalRepository,
    val clock: Clock,
    val scheduler: ReminderScheduler,
    /** SessionRangeFormatter.toRanges (Anggota 2). */
    val sessionRanges: suspend (startAyahId: Int, endAyahId: Int) -> List<SurahAyahRange>,
    /** MarkMissedSessionsUseCase (Anggota 2). */
    val markMissedSessions: suspend () -> Unit,
    /** RecalculatePlanUseCase (Anggota 2). */
    val recalculatePlan: suspend (goalId: Long) -> Unit
)

/** Isi pekerjaan latar belakang (tanpa Android), dipanggil oleh DailyPlanWorker dan RecalculateWorker. */
object BackgroundJobs {

    /**
     * Pekerjaan harian (Langkah 6.8): 1. tandai sesi lewat batas MISSED, 2. hitung ulang target aktif,
     * 3. perbarui jendela alarm.
     */
    suspend fun dailyPlan(g: BackgroundGraph) {
        g.markMissedSessions()
        g.goals.getAllActive().forEach { g.recalculatePlan(it.id) }
        g.scheduler.rescheduleAll()
    }

    /**
     * Hitung ulang sekali jalan, misalnya setelah jam atau zona waktu berubah (TC-33).
     * @param goalId null berarti semua target aktif
     */
    suspend fun recalculate(g: BackgroundGraph, goalId: Long?) {
        if (goalId != null) {
            g.recalculatePlan(goalId)
        } else {
            g.goals.getAllActive().forEach { g.recalculatePlan(it.id) }
        }
        g.scheduler.rescheduleAll()
    }
}
