package lat.palm.hifzmate.background

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** Mendaftarkan pekerjaan WorkManager (Langkah 6.8). WorkManager tidak menjamin ketepatan menit; bukan pengganti alarm. */
object BackgroundWork {

    /** Pekerjaan harian. Aman dipanggil berkali-kali (KEEP: yang sudah terdaftar dibiarkan). Dari HifzMateApp.onCreate. */
    fun registerDaily(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyPlanWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_DAILY_PLAN, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /**
     * Hitung ulang sekali jalan. KEEP: bila sudah ada yang antre, tidak ditumpuk (use case tetap memakai mutex).
     * @param goalId null berarti target aktif
     */
    fun enqueueRecalculate(context: Context, goalId: Long? = null) {
        val builder = OneTimeWorkRequestBuilder<RecalculateWorker>()
        if (goalId != null) builder.setInputData(workDataOf(KEY_GOAL_ID to goalId))
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_RECALCULATE, ExistingWorkPolicy.KEEP, builder.build())
    }
}
