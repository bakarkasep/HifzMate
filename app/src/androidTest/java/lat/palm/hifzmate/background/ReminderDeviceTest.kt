package lat.palm.hifzmate.background

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import lat.palm.hifzmate.R
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.model.SurahAyahRange
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tes di perangkat/emulator untuk bagian PP-3 yang butuh Android sungguhan:
 * PendingIntent alarm (I3-1, I3-2), kanal notifikasi, dan isi notifikasi (judul dan "Nama Surah, ayat A sampai B (K ayat)").
 *
 * Tes ini TIDAK memerlukan repository Anggota 1 atau use case Anggota 2. Alarm dipasang jauh di masa depan
 * dan dibersihkan di @After, jadi tidak membunyikan apa pun.
 */
@RunWith(AndroidJUnit4::class)
class ReminderDeviceTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val gateway = AndroidAlarmGateway(context)
    private val testIds = listOf(9001L, 9002L, 9003L)

    @Before
    fun setUp() {
        NotificationHelper.createChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @After
    fun tearDown() {
        testIds.forEach { gateway.cancel(it) }
        val manager = context.getSystemService(NotificationManager::class.java)
        testIds.forEach { manager.cancel(it.toInt()) }
    }

    /**
     * `notify` bekerja asinkron, jadi notifikasi baru muncul di `activeNotifications` sesaat
     * kemudian. Menunggu sampai 3 detik mencegah tes gagal acak (dulu terlihat pada TC36).
     */
    private fun awaitNotification(id: Int, timeoutMs: Long = 3000): StatusBarNotification? {
        val manager = context.getSystemService(NotificationManager::class.java)
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            manager.activeNotifications.firstOrNull { it.id == id }?.let { return it }
            if (SystemClock.uptimeMillis() >= deadline) return null
            Thread.sleep(50)
        }
    }

    private fun alarmExists(sessionId: Long): Boolean {
        val intent = Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_SESSION_ID, sessionId)
        return PendingIntent.getBroadcast(
            context, requestCodeOf(sessionId), intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) != null
    }

    private fun fakeSession(id: Long, label: String = "Subuh") = MemorizationSession(
        id = id, goalId = 1, sessionDate = LocalDate.now(), scheduleId = 1, scheduleLabel = label,
        startAyahId = 6081, endAyahId = 6085, plannedAyahCount = 5, plannedWeight = 20.0,
        scheduledAt = Instant.now(), windowEndAt = Instant.now().plusSeconds(3600),
        status = SessionStatus.SCHEDULED, calcVersion = 1, createdAt = Instant.now(), updatedAt = Instant.now()
    )

    @Test
    fun alarmDipasangLaluDibatalkan_I3_1_I3_2() {
        val farFuture = System.currentTimeMillis() + 24L * 3600 * 1000
        testIds.forEachIndexed { i, id ->
            val at = farFuture + i * 60_000L
            if (gateway.canScheduleExactAlarms()) gateway.setExact(id, at) else gateway.setInexact(id, at)
        }
        testIds.forEach { assertTrue("PendingIntent sesi $it harus terdaftar", alarmExists(it)) }   // I3-1

        gateway.cancel(9002L)

        assertTrue("PendingIntent sesi 9002 harus hilang", !alarmExists(9002L))   // I3-2
        assertTrue(alarmExists(9001L))
        assertTrue(alarmExists(9003L))
    }

    @Test
    fun membatalkanAlarmYangTidakAdaTidakCrash() {
        gateway.cancel(9999L)
    }

    @Test
    fun duaKanalNotifikasiTerbuatDenganNamaDariResource() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        val manager = context.getSystemService(NotificationManager::class.java)
        assertEquals(
            context.getString(R.string.notif_channel_reminder_name),
            manager.getNotificationChannel(CHANNEL_REMINDER)?.name?.toString()
        )
        assertEquals(
            context.getString(R.string.notif_channel_goal_name),
            manager.getNotificationChannel(CHANNEL_GOAL_DONE)?.name?.toString()
        )
    }

    @Test
    fun notifikasiMemakaiLabelJadwalDanRentangAyah() {
        assumeTrue(NotificationManagerCompat.from(context).areNotificationsEnabled())

        val posted = NotificationHelper(context)
            .postSessionReminder(fakeSession(9001, label = "Setelah Maghrib"), listOf(SurahAyahRange(93, 2, 6)))

        assertTrue(posted)
        val n = awaitNotification(9001)
        assertNotNull(n)
        val extras = n!!.notification.extras
        assertEquals("Setelah Maghrib", extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Ad-Duha, ayat 2 sampai 6 (5 ayat)", extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    @Test
    fun sesiLintasSurahSatuBarisPerSurah() {
        assumeTrue(NotificationManagerCompat.from(context).areNotificationsEnabled())

        NotificationHelper(context).postSessionReminder(
            fakeSession(9002),
            listOf(SurahAyahRange(2, 285, 286), SurahAyahRange(3, 1, 10))
        )

        val n = awaitNotification(9002)
        assertNotNull(n)
        assertEquals(
            "Al-Baqarah, ayat 285 sampai 286 (2 ayat)\nAli 'Imran, ayat 1 sampai 10 (10 ayat)",
            n!!.notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        )
    }

    @Test
    fun ketukNotifikasiMembawaIdSesi_TC36() {
        assumeTrue(NotificationManagerCompat.from(context).areNotificationsEnabled())

        NotificationHelper(context).postSessionReminder(fakeSession(9003), emptyList())

        val n = awaitNotification(9003)
        assertNotNull(n)
        assertEquals(
            context.getString(R.string.notif_text_fallback),
            n!!.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        )
        assertNotNull(n.notification.contentIntent)
    }

    @Test
    fun statusIzinTidakCrashDanKonsisten() {
        val state = getReminderPermissionState(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) assertTrue(state.exactAlarmGranted)
    }
}
