package lat.palm.hifzmate.domain.repository

import lat.palm.hifzmate.domain.model.ProgressEvent

interface ProgressRepository {

    /** Menambah satu baris riwayat; mengembalikan id barunya. */
    suspend fun append(event: ProgressEvent): Long

    /** Riwayat satu target, terbaru lebih dulu. */
    suspend fun getByGoal(goalId: Long): List<ProgressEvent>
}
