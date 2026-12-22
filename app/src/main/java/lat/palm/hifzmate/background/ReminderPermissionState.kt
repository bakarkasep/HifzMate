package lat.palm.hifzmate.background

/**
 * Status izin pengingat untuk Anggota 4 (banner di Dashboard dan dialog izin, Langkah 6.9).
 * PP-3 hanya menyediakan status; layar dan dialog milik Anggota 4.
 */
data class ReminderPermissionState(
    /**
     * Notifikasi benar-benar bisa tampil. Android 13+: izin POST_NOTIFICATIONS diberikan (dan
     * notifikasi aplikasi tidak dimatikan di pengaturan); di bawahnya: notifikasi tidak dimatikan di pengaturan.
     */
    val notificationsGranted: Boolean,
    /** Android 12+: canScheduleExactAlarms(); di bawahnya true. Bila false, waktu pengingat dapat bergeser. */
    val exactAlarmGranted: Boolean,
    /** Aplikasi dikecualikan dari optimasi baterai. */
    val batteryOptimizationIgnored: Boolean
)

internal const val SDK_S = 31          // Android 12

/** Aturan murni pembentuk status (tanpa Android), supaya bisa diuji di laptop. */
internal fun resolveReminderPermissionState(
    sdkInt: Int,
    notificationsEnabled: Boolean,
    canScheduleExactAlarms: Boolean,
    ignoringBatteryOptimizations: Boolean
): ReminderPermissionState = ReminderPermissionState(
    notificationsGranted = notificationsEnabled,
    exactAlarmGranted = sdkInt < SDK_S || canScheduleExactAlarms,
    batteryOptimizationIgnored = ignoringBatteryOptimizations
)
