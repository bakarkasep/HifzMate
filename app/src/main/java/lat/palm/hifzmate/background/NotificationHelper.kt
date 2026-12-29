package lat.palm.hifzmate.background

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import lat.palm.hifzmate.MainActivity
import lat.palm.hifzmate.R
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.ui.common.SurahNames

/**
 * Menampilkan notifikasi (Langkah 6.4).
 *  - Judul = schedule_label sesi (bukan "Subuh" atau "Isya" yang ditanam).
 *  - Isi = nama surah dan rentang ayat: "Ad-Duha, ayat 2 sampai 6 (5 ayat)"; sesi lintas surah satu baris per surah.
 *  - Tidak ada desimal halaman. Nama surah dari daftar tetap [SurahNames].
 *  - Ketuk notifikasi membuka MainActivity dengan EXTRA_SESSION_ID (diarahkan Anggota 4 ke layar konfirmasi).
 */
class NotificationHelper(context: Context) : NotificationPoster {

    private val appContext = context.applicationContext

    override fun postSessionReminder(session: MemorizationSession, ranges: List<SurahAyahRange>): Boolean {
        if (!canPost(CHANNEL_REMINDER)) return false
        createChannels(appContext)   // idempotent; mencegah "kanal belum dibuat sebelum notify"

        val lines = ranges.map { formatRange(it) }
        val builder = NotificationCompat.Builder(appContext, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_stat_hifzmate)
            .setContentTitle(session.scheduleLabel)
            .setContentText(
                if (lines.isEmpty()) appContext.getString(R.string.notif_text_fallback)
                else lines.joinToString(", ")
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)   // alarm ganda untuk sesi yang sama tidak membunyikan dua kali
            .setContentIntent(openSessionIntent(session.id))
        if (lines.size > 1) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        }
        return notifyOrFalse(requestCodeOf(session.id), builder)
    }

    /** Pengingat Murajaah harian: [dueCount] item menunggu. Ketuk membuka layar Murajaah. */
    fun postRevisionDue(dueCount: Int): Boolean {
        if (dueCount <= 0) return false
        if (!canPost(CHANNEL_REVISION)) return false
        createChannels(appContext)

        val open = Intent(appContext, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_REVISION, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = PendingIntent.getActivity(
            appContext, NOTIF_ID_REVISION, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(appContext, CHANNEL_REVISION)
            .setSmallIcon(R.drawable.ic_stat_hifzmate)
            .setContentTitle(appContext.getString(R.string.notif_revision_title))
            .setContentText(appContext.getString(R.string.notif_revision_text, dueCount))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
        return notifyOrFalse(NOTIF_ID_REVISION, builder)
    }

    override fun postGoalCompleted(goalTitle: String): Boolean {
        if (!canPost(CHANNEL_GOAL_DONE)) return false
        createChannels(appContext)

        val open = Intent(appContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = PendingIntent.getActivity(
            appContext, NOTIF_ID_GOAL_DONE, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(appContext, CHANNEL_GOAL_DONE)
            .setSmallIcon(R.drawable.ic_stat_hifzmate)
            .setContentTitle(appContext.getString(R.string.notif_goal_done_title))
            .setContentText(appContext.getString(R.string.notif_goal_done_text, goalTitle))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
        return notifyOrFalse(NOTIF_ID_GOAL_DONE, builder)
    }

    /** Izin ditolak (Android 13+), notifikasi dimatikan, atau kanalnya diblokir pengguna: lewati tanpa crash (TC-31). */
    private fun canPost(channelId: String): Boolean {
        val manager = NotificationManagerCompat.from(appContext)
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannelCompat(channelId)
        return channel == null || channel.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    @SuppressLint("MissingPermission")   // izin sudah diperiksa di canPost (areNotificationsEnabled)
    private fun notifyOrFalse(id: Int, builder: NotificationCompat.Builder): Boolean =
        try {
            NotificationManagerCompat.from(appContext).notify(id, builder.build())
            true
        } catch (e: SecurityException) {
            false
        }

    private fun openSessionIntent(sessionId: Long): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java)
            .putExtra(EXTRA_SESSION_ID, sessionId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // requestCode unik per sesi: intent berbeda hanya pada extra tidak dianggap berbeda oleh sistem
        return PendingIntent.getActivity(
            appContext, requestCodeOf(sessionId), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun formatRange(r: SurahAyahRange): String {
        val count = r.lastAyah - r.firstAyah + 1
        return if (count <= 1) {
            appContext.getString(R.string.notif_range_single, SurahNames.get(r.surahId), r.firstAyah)
        } else {
            appContext.getString(R.string.notif_range_format, SurahNames.get(r.surahId), r.firstAyah, r.lastAyah, count)
        }
    }

    companion object {
        /**
         * Membuat dua kanal: "Pengingat Hafalan" dan "Target Selesai". Dipanggil dari HifzMateApp.onCreate.
         * minSdk 24 sedangkan kanal ada mulai API 26, jadi dibungkus pemeriksaan versi.
         */
        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_REMINDER,
                    context.getString(R.string.notif_channel_reminder_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = context.getString(R.string.notif_channel_reminder_desc) }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_REVISION,
                    context.getString(R.string.notif_channel_revision_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = context.getString(R.string.notif_channel_revision_desc) }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_GOAL_DONE,
                    context.getString(R.string.notif_channel_goal_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = context.getString(R.string.notif_channel_goal_desc) }
            )
        }
    }
}
