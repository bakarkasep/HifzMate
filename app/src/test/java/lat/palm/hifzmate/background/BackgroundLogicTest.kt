package lat.palm.hifzmate.background

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tes BootEventPlanner (TC-32, TC-33), BackgroundJobs (TC-35), dan aturan status izin (TC-30, TC-31). */
class BackgroundLogicTest {

    // ---- BootEventPlanner ----

    @Test
    fun rebootDanPembaruanAplikasiMemasangUlangAlarmDanMemastikanWorkerHarian_TC32() {
        for (action in listOf(BootEventPlanner.ACTION_BOOT_COMPLETED, BootEventPlanner.ACTION_MY_PACKAGE_REPLACED)) {
            val plan = BootEventPlanner.planFor(action)!!
            assertTrue(plan.rescheduleAll)
            assertTrue(plan.ensureDailyWorker)
            assertFalse(plan.enqueueRecalculate)
        }
    }

    @Test
    fun ubahJamDanZonaWaktuMemasangUlangDanMenghitungUlang_TC33() {
        for (action in listOf(BootEventPlanner.ACTION_TIME_SET, BootEventPlanner.ACTION_TIMEZONE_CHANGED)) {
            val plan = BootEventPlanner.planFor(action)!!
            assertTrue(plan.rescheduleAll)
            assertTrue(plan.enqueueRecalculate)
        }
    }

    @Test
    fun perubahanIzinAlarmTepatHanyaMemasangUlang() {
        val plan = BootEventPlanner.planFor(BootEventPlanner.ACTION_EXACT_ALARM_PERMISSION_CHANGED)!!
        assertTrue(plan.rescheduleAll)
        assertFalse(plan.enqueueRecalculate)
        assertFalse(plan.ensureDailyWorker)
    }

    @Test
    fun aksiAsingDanNullDiabaikan() {
        assertNull(BootEventPlanner.planFor("com.contoh.AKSI_ASING"))
        assertNull(BootEventPlanner.planFor(null))
        assertNotNull(BootEventPlanner.planFor("android.intent.action.BOOT_COMPLETED"))
    }

    // ---- BackgroundJobs ----

    private fun graph(
        goals: FakeGoalRepository, scheduler: RecordingScheduler, log: MutableList<String>
    ) = BackgroundGraph(
        sessions = FakeSessionRepository(), goals = goals, clock = FakeClock(), scheduler = scheduler,
        sessionRanges = { _, _ -> emptyList() },
        markMissedSessions = { log += "markMissed" },
        recalculatePlan = { log += "recalculate($it)" }
    )

    @Test
    fun pekerjaanHarianUrutanTandaiMissedHitungUlangPerbaruiAlarm_TC35() = runBlocking {
        val log = ArrayList<String>()
        val scheduler = RecordingScheduler()
        val g = graph(FakeGoalRepository(goal(7)), scheduler, log)

        BackgroundJobs.dailyPlan(g)

        assertEquals(listOf("markMissed", "recalculate(7)"), log)
        assertEquals(listOf("rescheduleAll"), scheduler.calls)
    }

    @Test
    fun pekerjaanHarianTanpaTargetAktifTetapMenandaiMissedDanMenyelaraskanAlarm() = runBlocking {
        val log = ArrayList<String>()
        val scheduler = RecordingScheduler()
        val g = graph(FakeGoalRepository(active = null), scheduler, log)

        BackgroundJobs.dailyPlan(g)

        assertEquals(listOf("markMissed"), log)
        assertEquals(listOf("rescheduleAll"), scheduler.calls)
    }

    @Test
    fun hitungUlangSekaliJalanMemakaiIdEksplisitAtauTargetAktif() = runBlocking {
        val log = ArrayList<String>()
        val g = graph(FakeGoalRepository(goal(7)), RecordingScheduler(), log)

        BackgroundJobs.recalculate(g, goalId = 3)
        BackgroundJobs.recalculate(g, goalId = null)

        assertEquals(listOf("recalculate(3)", "recalculate(7)"), log)
    }

    @Test
    fun hitungUlangTanpaTargetTidakMemanggilUseCaseTetapMenyelaraskanAlarm() = runBlocking {
        val log = ArrayList<String>()
        val scheduler = RecordingScheduler()
        val g = graph(FakeGoalRepository(active = null), scheduler, log)

        BackgroundJobs.recalculate(g, goalId = null)

        assertTrue(log.isEmpty())
        assertEquals(listOf("rescheduleAll"), scheduler.calls)
    }

    // ---- Status izin ----

    @Test
    fun statusIzinAndroid11KeBawahAlarmTepatSelaluTrue() {
        val s = resolveReminderPermissionState(30, notificationsEnabled = true, canScheduleExactAlarms = false, ignoringBatteryOptimizations = false)
        assertTrue(s.exactAlarmGranted)
        assertTrue(s.notificationsGranted)
        assertFalse(s.batteryOptimizationIgnored)
    }

    @Test
    fun statusIzinAndroid12IzinAlarmTepatDitolak_TC30() {
        val s = resolveReminderPermissionState(31, notificationsEnabled = true, canScheduleExactAlarms = false, ignoringBatteryOptimizations = false)
        assertFalse(s.exactAlarmGranted)
    }

    @Test
    fun statusIzinAndroid13NotifikasiDitolak_TC31() {
        val s = resolveReminderPermissionState(33, notificationsEnabled = false, canScheduleExactAlarms = true, ignoringBatteryOptimizations = true)
        assertFalse(s.notificationsGranted)
        assertTrue(s.exactAlarmGranted)
        assertTrue(s.batteryOptimizationIgnored)
    }
}
