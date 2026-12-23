package lat.palm.hifzmate.domain.repository

import lat.palm.hifzmate.domain.model.MemorizationRecord

/** DRAF kontrak dari PP-1 untuk use case Lapor Hasil. */
interface MemorizationRecordRepository {

    suspend fun getBySession(sessionId: Long): MemorizationRecord?

    /** Menyimpan laporan baru; mengembalikan id. Gagal bila sesi itu sudah punya laporan. */
    suspend fun insert(record: MemorizationRecord): Long

    suspend fun update(record: MemorizationRecord)
}
