package lat.palm.hifzmate.background

/** Apa yang harus dikerjakan BootReceiver untuk satu jenis siaran. */
data class BootPlan(
    /** Pasang ulang alarm sesi terdekat. */
    val rescheduleAll: Boolean,
    /** Antrekan RecalculateWorker (jadwal bawaan mengikuti waktu salat, bergeser bila jam atau zona berubah). */
    val enqueueRecalculate: Boolean,
    /** Pastikan pekerjaan harian terdaftar. */
    val ensureDailyWorker: Boolean
)

/** Keputusan murni (tanpa Android) untuk BootReceiver (Langkah 6.7), supaya bisa diuji di laptop. */
object BootEventPlanner {
    const val ACTION_BOOT_COMPLETED = "android.intent.action.BOOT_COMPLETED"
    const val ACTION_TIME_SET = "android.intent.action.TIME_SET"
    const val ACTION_TIMEZONE_CHANGED = "android.intent.action.TIMEZONE_CHANGED"
    const val ACTION_MY_PACKAGE_REPLACED = "android.intent.action.MY_PACKAGE_REPLACED"
    const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
        "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

    /** null untuk aksi yang tidak dikenal (receiver diekspor, jadi aksi asing harus diabaikan). */
    fun planFor(action: String?): BootPlan? = when (action) {
        ACTION_BOOT_COMPLETED, ACTION_MY_PACKAGE_REPLACED ->
            BootPlan(rescheduleAll = true, enqueueRecalculate = false, ensureDailyWorker = true)

        ACTION_TIME_SET, ACTION_TIMEZONE_CHANGED ->
            BootPlan(rescheduleAll = true, enqueueRecalculate = true, ensureDailyWorker = false)

        ACTION_EXACT_ALARM_PERMISSION_CHANGED ->
            BootPlan(rescheduleAll = true, enqueueRecalculate = false, ensureDailyWorker = false)

        else -> null
    }
}
