package lat.palm.hifzmate.background

/** Extra pada intent notifikasi ke MainActivity (Long). PP-3 menulis, PP-4 membaca (Lampiran B.4). */
const val EXTRA_SESSION_ID = "lat.palm.hifzmate.EXTRA_SESSION_ID"

/**
 * Jumlah sesi terdekat yang dipasang alarmnya (jendela bergulir).
 * BELUM DIPUTUSKAN (O-06): nilai SEMENTARA 10, ditetapkan tim setelah uji perangkat.
 * Alarm berikutnya dipasang lagi setiap alarm berbunyi dan oleh pekerjaan harian,
 * jadi jendela ini bergeser sendiri.
 */
const val DEFAULT_ALARM_WINDOW_SIZE = 10

/** Berapa kali WINDOW_SIZE sesi diambil dari repository sebelum disaring (status, target aktif). */
internal const val FETCH_FACTOR = 3

/** Kanal notifikasi (Langkah 6.4). Nama yang tampil ke pengguna ada di strings.xml (notif_channel_*). */
const val CHANNEL_REMINDER = "reminder_session"
const val CHANNEL_GOAL_DONE = "goal_completed"
const val CHANNEL_REVISION = "revision_daily"

/** Nama pekerjaan unik WorkManager (Langkah 6.8). */
const val WORK_DAILY_PLAN = "daily_plan"
const val WORK_RECALCULATE = "recalculate"
const val WORK_REVISION_DAILY = "revision_daily"

/** Jam (waktu setempat) notifikasi Murajaah harian; WorkManager tidak menjamin ketepatan menit. */
const val REVISION_REMINDER_HOUR = 6

/** Kunci data masukan RecalculateWorker (opsional; tanpa ini dipakai target aktif). */
const val KEY_GOAL_ID = "goal_id"

/** Percobaan ulang maksimum untuk worker sebelum dinyatakan gagal. */
const val MAX_WORK_ATTEMPTS = 3

/** Id notifikasi "Target Selesai" (hanya satu yang tampil sekaligus). */
const val NOTIF_ID_GOAL_DONE = Int.MAX_VALUE

/** Id notifikasi Murajaah harian (satu saja; yang baru menggantikan yang lama). */
const val NOTIF_ID_REVISION = Int.MAX_VALUE - 1

/** Extra pada intent notifikasi Murajaah agar MainActivity membuka layar Murajaah. */
const val EXTRA_OPEN_REVISION = "lat.palm.hifzmate.EXTRA_OPEN_REVISION"

/**
 * requestCode PendingIntent = id sesi (Langkah 6.3). requestCode bertipe Int sedangkan id sesi Long;
 * aman selama id tidak melebihi batas Int, dan di sini dijaga eksplisit.
 */
fun requestCodeOf(sessionId: Long): Int {
    require(sessionId in 0..Int.MAX_VALUE) { "Id sesi $sessionId melebihi batas Int untuk requestCode" }
    return sessionId.toInt()
}
