package lat.palm.hifzmate.background

import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.model.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tes tahap I3-1 sampai I3-5 (Langkah 6.11) pada logika penjadwal, dengan AlarmManager palsu. */
class ReminderSchedulerImplTest {

    private lateinit var sessions: FakeSessionRepository
    private lateinit var goals: FakeGoalRepository
    private lateinit var clock: FakeClock
    private lateinit var alarms: FakeAlarmGateway
    private lateinit var registry: InMemoryAlarmRegistry
    private val errors = ArrayList<String>()

    @Before
    fun setUp() {
        sessions = FakeSessionRepository()
        goals = FakeGoalRepository()
        clock = FakeClock()
        alarms = FakeAlarmGateway()
        registry = InMemoryAlarmRegistry()
        errors.clear()
    }

    private fun scheduler(windowSize: Int = DEFAULT_ALARM_WINDOW_SIZE) =
        ReminderSchedulerImpl(sessions, goals, clock, alarms, registry, windowSize) { msg, _ -> errors += msg }

    private fun ms(minutes: Long) = minutesAfterNow(minutes).toEpochMilli()

    @Test
    fun tigaSesiMemasangTigaAlarm_I3_1() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)), session(3, minutesAfterNow(30)))

        scheduler().reschedule(goalId = 1)

        assertEquals(setOf(1L, 2L, 3L), alarms.active.keys)
        assertEquals(mapOf(1L to ms(10), 2L to ms(20), 3L to ms(30)), alarms.active)
        assertEquals(setOf(1L, 2L, 3L), registry.ids)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun cancelForSessionMenghapusAlarmTerkait_I3_2_TC34() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)), session(3, minutesAfterNow(30)))
        val s = scheduler()
        s.reschedule(1)

        s.cancelForSession(2)

        assertEquals(setOf(1L, 3L), alarms.active.keys)
        assertTrue(2L in alarms.cancelled)
        assertEquals(setOf(1L, 3L), registry.ids)
    }

    @Test
    fun sesiSupersededDibatalkanDanPenggantiDipasang_I3_3_TC37_TC72() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)))
        val s = scheduler()
        s.reschedule(1)

        // hitung ulang: sesi 2 digantikan sesi 4 pada waktu baru
        sessions.put(session(2, minutesAfterNow(20), status = SessionStatus.SUPERSEDED), session(4, minutesAfterNow(25)))
        s.reschedule(1)

        assertEquals(setOf(1L, 4L), alarms.active.keys)
        assertTrue("alarm sesi lama harus dibatalkan", 2L in alarms.cancelled)
        assertEquals(ms(25), alarms.active[4L])
        assertEquals(setOf(1L, 4L), registry.ids)
    }

    @Test
    fun semuaSesiDigantikanTidakAdaAlarmSamaSekali_I3_5_TC64() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)))
        val s = scheduler()
        s.reschedule(1)
        assertEquals(2, alarms.active.size)

        // semua jadwal dinonaktifkan: hitung ulang menandai sesi masa depan SUPERSEDED dan tidak membuat sesi baru
        sessions.supersedeFuture(1, clock.now())
        s.reschedule(1)

        assertTrue(alarms.active.isEmpty())
        assertTrue(registry.ids.isEmpty())
    }

    @Test
    fun hanyaSesiTerbukaDanBelumLewatYangDiberiAlarm() = runBlocking {
        sessions.put(
            session(1, minutesAfterNow(10), status = SessionStatus.SCHEDULED),
            session(2, minutesAfterNow(11), status = SessionStatus.NOTIFIED),
            session(3, minutesAfterNow(12), status = SessionStatus.COMPLETED),
            session(4, minutesAfterNow(13), status = SessionStatus.PARTIAL),
            session(5, minutesAfterNow(14), status = SessionStatus.FAILED),
            session(6, minutesAfterNow(15), status = SessionStatus.MISSED),
            session(7, minutesAfterNow(16), status = SessionStatus.SUPERSEDED),
            session(8, NOW) // tepat sekarang: sudah tidak "belum lewat"
        )

        scheduler().rescheduleAll()

        assertEquals(setOf(1L, 2L), alarms.active.keys)
    }

    @Test
    fun jendelaBergulirHanyaMemuatSesiTerdekat() = runBlocking {
        for (i in 1L..6L) sessions.put(session(i, minutesAfterNow(i * 10)))

        scheduler(windowSize = 3).rescheduleAll()

        assertEquals(setOf(1L, 2L, 3L), alarms.active.keys)
    }

    @Test
    fun jendelaBergeserKetikaSesiBerlalu() = runBlocking {
        for (i in 1L..6L) sessions.put(session(i, minutesAfterNow(i * 10)))
        val s = scheduler(windowSize = 3)
        s.rescheduleAll()

        // sesi 1 sudah berbunyi dan dijawab; sekarang 15 menit kemudian
        sessions.put(session(1, minutesAfterNow(10), status = SessionStatus.COMPLETED))
        clock.current = minutesAfterNow(15)
        s.rescheduleAll()

        assertEquals(setOf(2L, 3L, 4L), alarms.active.keys)
        assertTrue(1L in alarms.cancelled)
    }

    @Test
    fun alarmSesiYangSudahBerlaluDibersihkan() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)))
        val s = scheduler()
        s.rescheduleAll()

        clock.current = minutesAfterNow(15)   // sesi 1 sudah lewat waktunya
        s.rescheduleAll()

        assertEquals(setOf(2L), alarms.active.keys)
        assertEquals(setOf(2L), registry.ids)
    }

    @Test
    fun tidakAdaTargetAktifBerartiTidakAdaAlarm() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)))
        val s = scheduler()
        s.rescheduleAll()
        assertEquals(1, alarms.active.size)

        goals.active = null
        s.rescheduleAll()

        assertTrue(alarms.active.isEmpty())
        assertTrue(registry.ids.isEmpty())
    }

    @Test
    fun sesiTargetLainTidakDiberiAlarm() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10), goalId = 1), session(2, minutesAfterNow(20), goalId = 99))

        scheduler().rescheduleAll()

        assertEquals(setOf(1L), alarms.active.keys)
    }

    @Test
    fun izinAlarmTepatTidakAdaMemakaiAlarmTidakTepat_TC30() = runBlocking {
        alarms.exactAllowed = false
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)))

        scheduler().rescheduleAll()

        assertTrue(alarms.exact.isEmpty())
        assertEquals(setOf(1L, 2L), alarms.inexact.keys)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun izinDicabutMendadakTidakCrashDanMemakaiCadangan_TC30() = runBlocking {
        alarms.securityExceptionOnExact = true   // canScheduleExactAlarms() masih true, tetapi setExact menolak
        sessions.put(session(1, minutesAfterNow(10)))

        scheduler().rescheduleAll()

        assertEquals(setOf(1L), alarms.inexact.keys)
        assertEquals(setOf(1L), registry.ids)
    }

    @Test
    fun dipanggilBerulangTidakMenggandakanAlarm_TC34() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)))
        val s = scheduler()

        s.reschedule(1)
        s.reschedule(1)
        s.rescheduleAll()

        assertEquals(2, alarms.active.size)
        assertEquals(setOf(1L, 2L), registry.ids)
    }

    @Test
    fun sesiDuplikatDariRepositoryHanyaSatuAlarm() = runBlocking {
        val repoWithDuplicates = object : SessionRepositoryDelegate(sessions) {
            override suspend fun getNextSessions(now: java.time.Instant, limit: Int) =
                super.getNextSessions(now, limit) + super.getNextSessions(now, limit)
        }
        sessions.put(session(1, minutesAfterNow(10)))

        ReminderSchedulerImpl(repoWithDuplicates, goals, clock, alarms, registry).rescheduleAll()

        assertEquals(1, alarms.exact.size)
    }

    @Test
    fun gagalMemasangSatuAlarmTidakMenggagalkanYangLain() = runBlocking {
        alarms.failForSessionIds = hashSetOf(2L)
        sessions.put(session(1, minutesAfterNow(10)), session(2, minutesAfterNow(20)), session(3, minutesAfterNow(30)))

        scheduler().rescheduleAll()

        assertEquals(setOf(1L, 3L), alarms.active.keys)
        assertEquals(setOf(1L, 3L), registry.ids)   // yang gagal tidak dicatat sebagai terpasang
        assertEquals(1, errors.size)
    }

    @Test
    fun alarmDiPasangDenganWaktuSesiDalamMilidetikUtc() = runBlocking {
        sessions.put(session(1, minutesAfterNow(10)))

        scheduler().rescheduleAll()

        assertEquals(minutesAfterNow(10).toEpochMilli(), alarms.exact[1L])
    }

    @Test
    fun requestCodeAmanUntukIdBesarDitolakEksplisit() {
        assertEquals(5, requestCodeOf(5L))
        var rejected = false
        try {
            requestCodeOf(Int.MAX_VALUE.toLong() + 1)
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
