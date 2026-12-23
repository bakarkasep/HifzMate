package lat.palm.hifzmate.domain.repository

import java.time.Instant

/** DRAF kontrak dari PP-1 untuk use case Lapor Hasil. Panggil di dalam TransactionRunner. */
interface MemorizedAyahRepository {

    /**
     * Menandai ayat MASTERED. Ayat yang sudah MASTERED tidak diubah (termasuk yang dikuasai
     * lewat target lama). Ayat yang pernah REVOKED dihidupkan lagi pada baris yang sama.
     * Mengembalikan jumlah ayat yang BARU dikuasai.
     */
    suspend fun master(
        userId: Long,
        goalId: Long,
        recordId: Long,
        ayahIds: List<Int>,
        now: Instant
    ): Int

    /** Mencabut ayat MASTERED milik laporan [recordId] yang ada di [ayahIds]. */
    suspend fun revoke(recordId: Long, ayahIds: List<Int>, now: Instant)
}
