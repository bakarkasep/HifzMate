package lat.palm.hifzmate.background

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlin.coroutines.cancellation.CancellationException
import lat.palm.hifzmate.HifzMateApp

/**
 * Hitung ulang sekali jalan (Langkah 6.8), misalnya setelah jam atau zona waktu berubah.
 * Dijalankan di worker, BUKAN di dalam receiver (receiver hanya punya waktu singkat).
 */
class RecalculateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val graph = (applicationContext as HifzMateApp).container.backgroundGraph
        if (graph == null) {
            Log.w(TAG, "backgroundGraph belum tersambung di AppContainer; tidak ada yang dikerjakan")
            return Result.success()
        }
        val goalId = inputData.getLong(KEY_GOAL_ID, -1L).takeIf { it >= 0 }
        return try {
            BackgroundJobs.recalculate(graph, goalId)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Hitung ulang gagal (percobaan ke-${runAttemptCount + 1})", e)
            if (runAttemptCount + 1 < MAX_WORK_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val TAG = "RecalculateWorker"
    }
}
