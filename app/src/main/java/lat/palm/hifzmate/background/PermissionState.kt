package lat.palm.hifzmate.background

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat

/**
 * Status izin pengingat saat ini (Langkah 6.9). Tidak membuat layar: Anggota 4 yang menampilkan
 * banner dan dialog izin berdasarkan nilai ini. Aturan pembentuk nilai ada di [resolveReminderPermissionState].
 */
fun getReminderPermissionState(context: Context): ReminderPermissionState {
    val app = context.applicationContext
    val alarmManager = app.getSystemService(AlarmManager::class.java)
    val powerManager = app.getSystemService(PowerManager::class.java)
    return resolveReminderPermissionState(
        sdkInt = Build.VERSION.SDK_INT,
        notificationsEnabled = NotificationManagerCompat.from(app).areNotificationsEnabled(),
        canScheduleExactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms(),
        ignoringBatteryOptimizations = powerManager.isIgnoringBatteryOptimizations(app.packageName)
    )
}
