package lat.palm.hifzmate.background

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlin.coroutines.cancellation.CancellationException
import lat.palm.hifzmate.HifzMateApp

/**
 * Pekerjaan harian (Langkah 6.8): tandai sesi lewat batas MISSED, hitung ulang target aktif, perbarui jendela alarm.
 * Isinya ada di [BackgroundJobs.dailyPlan].
 */
class DailyPlanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val graph = (applicationContext as HifzMateApp).container.backgroundGraph
        if (graph == null) {
            Log.w(TAG, "backgroundGraph belum tersambung di AppContainer; tidak ada yang dikerjakan")
            return Result.success()
        }
        return try {
            BackgroundJobs.dailyPlan(graph)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Pekerjaan harian gagal (percobaan ke-${runAttemptCount + 1})", e)
            if (runAttemptCount + 1 < MAX_WORK_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val TAG = "DailyPlanWorker"
    }
}
