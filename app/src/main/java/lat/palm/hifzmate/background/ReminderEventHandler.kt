package lat.palm.hifzmate.background

import kotlin.coroutines.cancellation.CancellationException
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SessionStatus

/** Hasil penanganan satu alarm. */
enum class AlarmOutcome {
    /** Notifikasi tampil dan sesi berstatus NOTIFIED (TC-29). */
    NOTIFIED,

    /** Notifikasi tidak tampil (izin ditolak, dll.); sesi tetap SCHEDULED, tidak crash (TC-31). */
    NOT_POSTED,

    /** Tidak ada yang ditampilkan: sesi sudah dijawab, SUPERSEDED, tidak ada, atau target tidak aktif (TC-34, TC-37). */
    SKIPPED
}

/**
 * Isi ReminderReceiver (Langkah 6.6), dipisah dari Android supaya bisa diuji di laptop.
 * Receiver harus singkat: di sini hanya memeriksa status, menampilkan notifikasi, menandai NOTIFIED,
 * dan memasang alarm berikutnya. Hitung ulang berat TIDAK dikerjakan di sini (itu pekerjaan worker).
 */
class ReminderEventHandler(
    private val graph: BackgroundGraph,
    private val poster: NotificationPoster
) {

    suspend fun handleAlarm(sessionId: Long): AlarmOutcome {
        val session = graph.sessions.getById(sessionId)
        val outcome = if (session == null) AlarmOutcome.SKIPPED else notifyIfOpen(session)

        // alarm berikutnya (jendela bergulir); tanpa sesi, selaraskan semuanya
        if (session != null) graph.scheduler.reschedule(session.goalId) else graph.scheduler.rescheduleAll()
        return outcome
    }

    private suspend fun notifyIfOpen(session: MemorizationSession): AlarmOutcome {
        // hanya sesi yang belum dijawab (TC-34, TC-37)
        if (session.status != SessionStatus.SCHEDULED && session.status != SessionStatus.NOTIFIED) {
            return AlarmOutcome.SKIPPED
        }
        val goal = graph.goals.getById(session.goalId)
        if (goal == null || goal.status != GoalStatus.ACTIVE) return AlarmOutcome.SKIPPED

        // Nama surah belum tersedia di database (O-11): yang tampil nomor surah. Bila rentang gagal
        // dihitung, tetap tampilkan notifikasi dengan isi cadangan; jangan menjatuhkan receiver.
        val ranges = try {
            graph.sessionRanges(session.startAyahId, session.endAyahId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }

        if (!poster.postSessionReminder(session, ranges)) return AlarmOutcome.NOT_POSTED

        if (session.status == SessionStatus.SCHEDULED) {
            graph.sessions.updateStatus(session.id, SessionStatus.NOTIFIED, graph.clock.now())
        }
        return AlarmOutcome.NOTIFIED
    }
}
