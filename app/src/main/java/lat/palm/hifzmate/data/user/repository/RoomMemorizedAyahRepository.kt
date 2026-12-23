package lat.palm.hifzmate.data.user.repository

import java.time.Instant
import lat.palm.hifzmate.data.user.dao.MemorizedAyahDao
import lat.palm.hifzmate.data.user.entity.MemorizedAyahEntity
import lat.palm.hifzmate.data.user.mapper.toMillis
import lat.palm.hifzmate.domain.model.MemorizedAyahStatus
import lat.palm.hifzmate.domain.repository.MemorizedAyahRepository

/**
 * Tidak memakai @Upsert: keunikan tabel ada di (user_id, ayah_id), bukan di primary key,
 * sehingga baris yang sudah ada harus di-UPDATE dan baris baru di-INSERT secara terpisah.
 * Tidak membuka transaksi sendiri; dipanggil di dalam transaksi use case.
 */
class RoomMemorizedAyahRepository(
    private val dao: MemorizedAyahDao
) : MemorizedAyahRepository {

    override suspend fun master(
        userId: Long,
        goalId: Long,
        recordId: Long,
        ayahIds: List<Int>,
        now: Instant
    ): Int {
        val ids = ayahIds.distinct()
        if (ids.isEmpty()) return 0
        val ms = now.toMillis()
        val existing = ids.chunked(CHUNK)
            .flatMap { dao.getByAyahIds(userId, it) }
            .associateBy { it.ayahId }

        val toInsert = ArrayList<MemorizedAyahEntity>()
        val toRevive = ArrayList<MemorizedAyahEntity>()
        for (id in ids) {
            val row = existing[id]
            when {
                row == null -> toInsert += MemorizedAyahEntity(
                    userId = userId, ayahId = id, goalId = goalId, recordId = recordId,
                    status = MemorizedAyahStatus.MASTERED.name, masteredAt = ms
                )
                row.status == MemorizedAyahStatus.MASTERED.name -> Unit // sudah dikuasai
                else -> toRevive += row.copy(
                    goalId = goalId, recordId = recordId,
                    status = MemorizedAyahStatus.MASTERED.name, masteredAt = ms, revokedAt = null
                )
            }
        }
        if (toInsert.isNotEmpty()) dao.insertAll(toInsert)
        if (toRevive.isNotEmpty()) dao.updateAll(toRevive)
        return toInsert.size + toRevive.size
    }

    override suspend fun revoke(recordId: Long, ayahIds: List<Int>, now: Instant) {
        if (ayahIds.isEmpty()) return
        val target = ayahIds.toSet()
        val ms = now.toMillis()
        val rows = dao.getByRecord(recordId)
            .filter { it.ayahId in target && it.status == MemorizedAyahStatus.MASTERED.name }
            .map { it.copy(status = MemorizedAyahStatus.REVOKED.name, revokedAt = ms) }
        if (rows.isNotEmpty()) dao.updateAll(rows)
    }

    private companion object {
        const val CHUNK = 500 // jauh di bawah batas variabel SQLite
    }
}
