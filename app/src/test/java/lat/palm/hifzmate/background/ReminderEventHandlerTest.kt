package lat.palm.hifzmate.background

import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.model.SurahAyahRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tes receiver: TC-29, TC-31, TC-34, TC-37, tahap I3-4. */
class ReminderEventHandlerTest {

    private lateinit var sessions: FakeSessionRepository
    private lateinit var goals: FakeGoalRepository
    private lateinit var scheduler: RecordingScheduler
    private lateinit var poster: RecordingPoster
    private val rangeCalls = ArrayList<Pair<Int, Int>>()
    private var rangesResult: () -> List<SurahAyahRange> = { listOf(SurahAyahRange(93, 2, 6)) }

    @Before
    fun setUp() {
        sessions = FakeSessionRepository()
        goals = FakeGoalRepository()
        scheduler = RecordingScheduler()
        poster = RecordingPoster()
        rangeCalls.clear()
        rangesResult = { listOf(SurahAyahRange(93, 2, 6)) }
    }

    private fun handler() = ReminderEventHandler(
        BackgroundGraph(
            sessions = sessions, goals = goals, clock = FakeClock(), scheduler = scheduler,
            sessionRanges = { s, e -> rangeCalls += s to e; rangesResult() },
            markMissedSessions = {}, recalculatePlan = {}
        ),
        poster
    )

    @Test
    fun padaWaktuSesiNotifikasiTampilSekaliDanStatusNotified_TC29() = runBlocking {
        sessions.put(session(1, NOW, startAyahId = 6081, endAyahId = 6085, label = "Subuh"))

        val outcome = handler().handleAlarm(1)

        assertEquals(AlarmOutcome.NOTIFIED, outcome)
        assertEquals(1, poster.posted.size)
        assertEquals("Subuh", poster.posted[0].session.scheduleLabel)
        assertEquals(listOf(SurahAyahRange(93, 2, 6)), poster.posted[0].ranges)
        assertEquals(listOf(6081 to 6085), rangeCalls)
        assertEquals(SessionStatus.NOTIFIED, sessions.rows[1L]!!.status)
        assertEquals(listOf("reschedule(1)"), scheduler.calls)   // alarm berikutnya dipasang
    }

    @Test
    fun sesiSudahNotifiedTetapTampilTanpaMenulisStatusLagi() = runBlocking {
        sessions.put(session(1, NOW, status = SessionStatus.NOTIFIED))

        val outcome = handler().handleAlarm(1)

        assertEquals(AlarmOutcome.NOTIFIED, outcome)
        assertTrue(sessions.statusUpdates.isEmpty())
    }

    @Test
    fun sesiYangSudahDijawabAtauDigantikanTidakDinotifikasi_I3_4_TC34_TC37() = runBlocking {
        val closed = listOf(
            SessionStatus.COMPLETED, SessionStatus.PARTIAL, SessionStatus.FAILED,
            SessionStatus.MISSED, SessionStatus.SUPERSEDED
        )
        closed.forEachIndexed { i, status -> sessions.put(session(i + 1L, NOW, status = status)) }

        closed.indices.forEach { i ->
            assertEquals(AlarmOutcome.SKIPPED, handler().handleAlarm(i + 1L))
        }

        assertTrue(poster.posted.isEmpty())
        assertTrue(sessions.statusUpdates.isEmpty())
        closed.forEachIndexed { i, status -> assertEquals(status, sessions.rows[i + 1L]!!.status) }
    }

    @Test
    fun sesiTidakAdaDiabaikanDanAlarmDiselaraskan() = runBlocking {
        val outcome = handler().handleAlarm(404)

        assertEquals(AlarmOutcome.SKIPPED, outcome)
        assertTrue(poster.posted.isEmpty())
        assertEquals(listOf("rescheduleAll"), scheduler.calls)
    }

    @Test
    fun targetTidakAktifTidakDinotifikasi() = runBlocking {
        goals.byId[1L] = goal(1, GoalStatus.ARCHIVED)
        sessions.put(session(1, NOW))

        assertEquals(AlarmOutcome.SKIPPED, handler().handleAlarm(1))
        assertTrue(poster.posted.isEmpty())
        assertEquals(SessionStatus.SCHEDULED, sessions.rows[1L]!!.status)
    }

    @Test
    fun izinNotifikasiDitolakTidakCrashDanStatusTidakBerubah_TC31() = runBlocking {
        poster.accept = false
        sessions.put(session(1, NOW))

        val outcome = handler().handleAlarm(1)

        assertEquals(AlarmOutcome.NOT_POSTED, outcome)
        assertEquals(SessionStatus.SCHEDULED, sessions.rows[1L]!!.status)
        assertEquals(listOf("reschedule(1)"), scheduler.calls)
    }

    @Test
    fun rentangGagalDihitungTetapNotifikasiDenganIsiCadangan() = runBlocking {
        rangesResult = { throw IllegalStateException("Ayat tidak ada") }
        sessions.put(session(1, NOW))

        val outcome = handler().handleAlarm(1)

        assertEquals(AlarmOutcome.NOTIFIED, outcome)
        assertTrue(poster.posted[0].ranges.isEmpty())
    }

    @Test
    fun sesiLintasSurahMeneruskanSatuRentangPerSurah() = runBlocking {
        rangesResult = { listOf(SurahAyahRange(2, 285, 286), SurahAyahRange(3, 1, 10)) }
        sessions.put(session(1, NOW))

        handler().handleAlarm(1)

        assertEquals(2, poster.posted[0].ranges.size)
    }
}
