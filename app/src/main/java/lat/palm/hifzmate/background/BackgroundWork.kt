package lat.palm.hifzmate.background

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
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

    /**
     * Murajaah harian, sekitar [REVISION_REMINDER_HOUR]:00 waktu setempat. Aman dipanggil berkali-kali
     * (KEEP). Penundaan awal dihitung ke jam itu berikutnya; selanjutnya berulang tiap 24 jam.
     */
    fun registerRevisionDaily(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        var next = now.toLocalDate().atTime(LocalTime.of(REVISION_REMINDER_HOUR, 0))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next)
        val request = PeriodicWorkRequestBuilder<RevisionReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay.toMinutes(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_REVISION_DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
