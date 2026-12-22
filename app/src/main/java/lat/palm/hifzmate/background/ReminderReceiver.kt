package lat.palm.hifzmate.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp

/**
 * Penerima alarm (Langkah 6.6). Singkat: semua pekerjaan ada di [ReminderEventHandler].
 * Dependensi diambil dari AppContainer; tidak membuat repository sendiri.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1L)
        if (sessionId < 0) return

        val app = context.applicationContext as? HifzMateApp ?: return
        val graph = app.container.backgroundGraph
        if (graph == null) {
            Log.w(TAG, "backgroundGraph belum tersambung di AppContainer; alarm sesi $sessionId diabaikan")
            return
        }

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                ReminderEventHandler(graph, NotificationHelper(app)).handleAlarm(sessionId)
            } catch (e: Exception) {
                Log.e(TAG, "Gagal menangani alarm sesi $sessionId", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ReminderReceiver"
    }
}
