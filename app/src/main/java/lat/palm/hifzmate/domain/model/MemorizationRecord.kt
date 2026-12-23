package lat.palm.hifzmate.domain.model

import java.time.Instant

/**
 * Laporan hasil satu sesi (satu baris per sesi).
 *
 * [reportStatus] hanya COMPLETED, PARTIAL, atau FAILED. Rentang ayat yang dikuasai
 * ([masteredStartAyahId]..[masteredEndAyahId]) null bila tidak ada ayat yang dikuasai.
 * [correctionCount] bertambah setiap laporan dikoreksi.
 *
 * DRAF kontrak dari PP-1; PP-2 boleh menyesuaikan (lihat KONTRAK_Lapor_Hasil_untuk_PP2.md).
 */
data class MemorizationRecord(
    val id: Long = 0,
    val sessionId: Long,
    val reportStatus: SessionStatus,
    val masteredStartAyahId: Int? = null,
    val masteredEndAyahId: Int? = null,
    val newAyahCount: Int,
    val note: String? = null,
    val correctionCount: Int = 0,
    val reportedAt: Instant,
    val updatedAt: Instant
)
