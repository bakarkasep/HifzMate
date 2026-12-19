package lat.palm.hifzmate.background

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduler
import lat.palm.hifzmate.domain.repository.SessionRepository

private const val TAG = "HifzMateAlarm"

/**
 * AlarmManager sungguhan. Satu PendingIntent per sesi, requestCode = id sesi, FLAG_IMMUTABLE
 * (wajib untuk targetSdk 31 ke atas). Memasang alarm dengan requestCode yang sama menggantikan
 * alarm lama, jadi tidak ada alarm ganda untuk satu sesi.
 */
class AndroidAlarmGateway(
    context: Context,
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
) : AlarmGateway {

    private val appContext = context.applicationContext

    override fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    override fun setExact(sessionId: Long, atMillis: Long) {
        val pi = pendingIntentFor(sessionId, create = true) ?: return
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
    }

    override fun setInexact(sessionId: Long, atMillis: Long) {
        val pi = pendingIntentFor(sessionId, create = true) ?: return
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)   // waktu dapat bergeser
    }

    override fun cancel(sessionId: Long) {
        // FLAG_NO_CREATE: tidak membuat PendingIntent baru hanya untuk membatalkannya.
        val pi = pendingIntentFor(sessionId, create = false) ?: return
        alarmManager.cancel(pi)
        pi.cancel()   // hapus PendingIntent-nya juga (bukti uji I3-2: PendingIntent hilang)
    }

    private fun pendingIntentFor(sessionId: Long, create: Boolean): PendingIntent? {
        val intent = Intent(appContext, ReminderReceiver::class.java).putExtra(EXTRA_SESSION_ID, sessionId)
        val mode = if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(appContext, requestCodeOf(sessionId), intent, mode or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** Catatan id sesi beralarm di SharedPreferences (tidak mengubah skema database). */
class SharedPrefsAlarmRegistry(context: Context) : AlarmRegistry {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): Set<Long> =
        prefs.getStringSet(KEY_IDS, null)?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

    override fun save(ids: Set<Long>) {
        // commit (sinkron) karena proses bisa dimatikan segera setelah receiver selesai
        prefs.edit().putStringSet(KEY_IDS, ids.map { it.toString() }.toSet()).commit()
    }

    private companion object {
        const val PREFS_NAME = "hifzmate_reminder_alarms"
        const val KEY_IDS = "session_ids"
    }
}

/** Membuat ReminderScheduler sungguhan. Dipanggil dari AppContainer (satu-satunya tempat membuat dependensi). */
fun createReminderScheduler(
    context: Context,
    sessions: SessionRepository,
    goals: GoalRepository,
    clock: Clock,
    windowSize: Int = DEFAULT_ALARM_WINDOW_SIZE
): ReminderScheduler = ReminderSchedulerImpl(
    sessions = sessions,
    goals = goals,
    clock = clock,
    alarms = AndroidAlarmGateway(context),
    registry = SharedPrefsAlarmRegistry(context),
    windowSize = windowSize,
    logError = { message, error -> Log.e(TAG, message, error) }
)
