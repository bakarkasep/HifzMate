package lat.palm.hifzmate.background

/**
 * Pintu ke AlarmManager. Dipisah dari ReminderSchedulerImpl supaya logika pemilihan dan
 * pembatalan alarm bisa diuji di laptop tanpa perangkat (implementasi nyata: AndroidAlarmGateway).
 *
 * Satu alarm per sesi; kunci alarm = id sesi (requestCode PendingIntent = id sesi).
 */
interface AlarmGateway {
    /** Android 12 ke atas: canScheduleExactAlarms(); di bawahnya selalu true. */
    fun canScheduleExactAlarms(): Boolean

    /** Alarm tepat waktu (tetap berbunyi saat Doze). Bisa melempar SecurityException bila izin dicabut. */
    fun setExact(sessionId: Long, atMillis: Long)

    /** Alarm tidak tepat (cadangan bila izin alarm tepat tidak ada). Waktu dapat bergeser. */
    fun setInexact(sessionId: Long, atMillis: Long)

    /** Batalkan alarm dan hapus PendingIntent-nya. Aman dipanggil untuk alarm yang tidak ada. */
    fun cancel(sessionId: Long)
}

/**
 * Catatan id sesi yang alarmnya sedang kita pasang. AlarmManager tidak punya daftar alarm,
 * jadi tanpa catatan ini alarm sesi lama (SUPERSEDED/dijawab) tidak tahu harus dibatalkan.
 */
interface AlarmRegistry {
    fun load(): Set<Long>
    fun save(ids: Set<Long>)
}
