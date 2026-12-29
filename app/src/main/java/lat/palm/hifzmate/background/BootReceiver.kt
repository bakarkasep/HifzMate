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
 * Menghidupkan lagi alarm setelah perangkat dinyalakan ulang, jam atau zona waktu berubah, aplikasi
 * diperbarui, atau izin alarm tepat berubah (Langkah 6.7). Keputusan per aksi ada di [BootEventPlanner].
 *
 * Receiver ini diekspor (wajib untuk siaran sistem), jadi aksi yang tidak dikenal diabaikan.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val plan = BootEventPlanner.planFor(intent.action) ?: return
        val app = context.applicationContext as? HifzMateApp ?: return

        if (plan.ensureDailyWorker) {
            BackgroundWork.registerDaily(app)
            BackgroundWork.registerRevisionDaily(app)
        }
        // TIME_SET dan TIMEZONE_CHANGED: jadwal bawaan mengikuti waktu salat, jadi dihitung ulang (TC-33)
        if (plan.enqueueRecalculate) BackgroundWork.enqueueRecalculate(app)

        val graph = app.container.backgroundGraph
        if (graph == null) {
            Log.w(TAG, "backgroundGraph belum tersambung di AppContainer; alarm tidak dipasang ulang")
            return
        }
        if (!plan.rescheduleAll) return

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                graph.scheduler.rescheduleAll()
            } catch (e: Exception) {
                Log.e(TAG, "Gagal memasang ulang alarm (${intent.action})", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
