package lat.palm.hifzmate.domain.model

import java.time.Instant

/** Jenis peristiwa yang dicatat di riwayat progres. Disimpan sebagai name. */
enum class ProgressEventType {
    GOAL_CREATED,
    GOAL_CHANGED,
    PLAN_RECALCULATED,
    GOAL_COMPLETED,
    SESSION_MISSED,

    /** Laporan hasil sesi pertama kali. Memakai recordId, prevStatus, newStatus, newAyahDelta. */
    SESSION_REPORTED,

    /** Koreksi atas laporan yang sudah ada; newAyahDelta bisa negatif. */
    REPORT_CORRECTED
}

/**
 * Satu baris riwayat progres suatu target.
 *
 * [idealWeight] = bobot yang masih harus dihafal per sesi tersisa (0.0 bila tidak ada sesi tersisa).
 * [newAyahDelta] bernilai 0 kecuali event laporan: jumlah ayat yang bertambah dikuasai (koreksi: selisih bersih, bisa negatif).
 */
data class ProgressEvent(
    val id: Long = 0,
    val goalId: Long,
    val sessionId: Long? = null,
    val type: ProgressEventType,
    val eventAt: Instant,
    val memorizedTotal: Int,
    val remainingAyah: Int,
    val remainingSessions: Int,
    val newAyahDelta: Int = 0,
    val idealWeight: Double,
    val calcVersion: Int,
    val note: String? = null,
    val recordId: Long? = null,
    val prevStatus: String? = null,
    val newStatus: String? = null
)
