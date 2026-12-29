package lat.palm.hifzmate.background

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import lat.palm.hifzmate.HifzMateApp

/**
 * Murajaah harian: bila ada item PENDING yang jatuh tempo (hari ini atau lebih lama), tampilkan satu
 * notifikasi ringkas. Tidak mengubah data apa pun.
 */
class RevisionReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as HifzMateApp).container
        return try {
            val today = container.clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
            val userId = container.currentUserId()
            val due = container.revisionRepository.getPending(userId)
                .count { !it.scheduledDate.isAfter(today) }
            if (due > 0) NotificationHelper(applicationContext).postRevisionDue(due)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Pengingat Murajaah gagal (percobaan ke-${runAttemptCount + 1})", e)
            if (runAttemptCount + 1 < MAX_WORK_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val TAG = "RevisionReminderWorker"
    }
}
