package lat.palm.hifzmate.background

import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduler
import lat.palm.hifzmate.domain.repository.SessionRepository

/**
 * Memasang dan membatalkan alarm per sesi (Langkah 6.3 dan 6.5).
 *
 * Aturan alarm:
 *  - satu alarm per sesi (kunci = id sesi);
 *  - hanya untuk target ACTIVE dan sesi berstatus SCHEDULED atau NOTIFIED yang waktunya belum lewat;
 *  - hanya [windowSize] sesi terdekat (jendela bergulir, O-06);
 *  - tidak membuat alarm "jadwal bawaan" sendiri: bila semua jadwal nonaktif, sesi masa depan
 *    sudah SUPERSEDED oleh hitung ulang sehingga tidak ada alarm sama sekali (TC-64);
 *  - waktu sesi tidak dihitung di sini; hanya dibaca dari sesi yang sudah ada (Anggota 2 yang menghitung).
 *
 * Setiap pemanggilan (reschedule, rescheduleAll) menyelaraskan alarm dengan keadaan database:
 * alarm yang sudah tidak diinginkan dibatalkan, yang diinginkan dipasang ulang (requestCode sama
 * berarti menggantikan, jadi tidak ada alarm ganda). Karena itu aman dipanggil berkali-kali.
 */
class ReminderSchedulerImpl(
    private val sessions: SessionRepository,
    private val goals: GoalRepository,
    private val clock: Clock,
    private val alarms: AlarmGateway,
    private val registry: AlarmRegistry,
    private val windowSize: Int = DEFAULT_ALARM_WINDOW_SIZE,
    private val logError: (message: String, error: Throwable) -> Unit = { _, _ -> }
) : ReminderScheduler {

    init {
        require(windowSize >= 1) { "windowSize minimal 1" }
    }

    // Beberapa tempat memanggil sekaligus (receiver, worker, use case); satu per satu agar
    // catatan alarm tidak saling menimpa.
    private val mutex = Mutex()

    /**
     * Dipanggil setelah hitung ulang atau perubahan jadwal (ManageReminderScheduleUseCase) dan
     * setelah alarm berbunyi. Jendela alarm selalu milik target aktif, jadi [goalId] hanya
     * dipertahankan demi kontrak: bila target itu bukan lagi yang aktif, alarmnya ikut dibatalkan.
     */
    override suspend fun reschedule(goalId: Long) {
        sync()
    }

    /** Dipakai BootReceiver dan pekerjaan harian. */
    override suspend fun rescheduleAll() {
        sync()
    }

    override suspend fun cancelForSession(sessionId: Long) {
        mutex.withLock {
            alarms.cancel(sessionId)
            registry.save(registry.load() - sessionId)
        }
    }

    private suspend fun sync() {
        mutex.withLock {
            val now = clock.now()
            val desired = selectWindow(now)
            val kept = LinkedHashSet<Long>()

            // 1. batalkan alarm yang tidak diinginkan lagi (SUPERSEDED, sudah dijawab, sudah berbunyi, target nonaktif)
            val desiredIds = desired.mapTo(HashSet()) { it.id }
            for (staleId in registry.load() - desiredIds) {
                try {
                    alarms.cancel(staleId)
                } catch (e: Exception) {
                    logError("Gagal membatalkan alarm sesi $staleId", e)
                }
            }

            // 2. pasang (atau perbarui) alarm sesi yang diinginkan
            for (s in desired) {
                try {
                    setAlarm(s)
                    kept += s.id
                } catch (e: Exception) {
                    logError("Gagal memasang alarm sesi ${s.id}", e)
                }
            }
            registry.save(kept)
        }
    }

    private suspend fun selectWindow(now: Instant): List<MemorizationSession> {
        val activeIds = goals.getAllActive()
            .filter { it.status == GoalStatus.ACTIVE }
            .mapTo(HashSet()) { it.id }
        if (activeIds.isEmpty()) return emptyList()
        return sessions.getNextSessions(now, windowSize * FETCH_FACTOR)
            .asSequence()
            .filter { it.goalId in activeIds }
            .filter { it.status == SessionStatus.SCHEDULED || it.status == SessionStatus.NOTIFIED }
            .filter { it.scheduledAt.isAfter(now) }
            .distinctBy { it.id }
            .sortedBy { it.scheduledAt }
            .take(windowSize)
            .toList()
    }

    /** Alarm tepat bila diizinkan; bila tidak (atau izin dicabut mendadak), pakai alarm tidak tepat (TC-30). */
    private fun setAlarm(s: MemorizationSession) {
        val at = s.scheduledAt.toEpochMilli()
        if (alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExact(s.id, at)
                return
            } catch (e: SecurityException) {
                logError("Izin alarm tepat dicabut, memakai alarm tidak tepat untuk sesi ${s.id}", e)
            }
        }
        alarms.setInexact(s.id, at)   // waktu dapat bergeser; UI menjelaskan lewat status izin
    }
}
