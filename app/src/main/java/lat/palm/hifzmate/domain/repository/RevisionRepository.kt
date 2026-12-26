package lat.palm.hifzmate.domain.repository

import java.time.Instant
import java.time.LocalDate
import lat.palm.hifzmate.domain.model.RevisionItem

/** Murajaah dipisah total dari hafalan: tidak menyentuh memorized_ayah, progres, maupun rencana. */
interface RevisionRepository {

    /** Menyimpan semua item; mengembalikan id sesuai urutan masukan. */
    suspend fun insertAll(items: List<RevisionItem>): List<Long>

    suspend fun getById(id: Long): RevisionItem?

    /** Status PENDING, urut tanggal lalu tahap. Termasuk yang tanggalnya sudah lewat. */
    suspend fun getPending(userId: Long): List<RevisionItem>

    suspend fun getByDate(userId: Long, date: LocalDate): List<RevisionItem>

    /** Status DONE, terbaru lebih dulu. */
    suspend fun getDone(userId: Long, limit: Int): List<RevisionItem>

    suspend fun markDone(id: Long, at: Instant)
}
