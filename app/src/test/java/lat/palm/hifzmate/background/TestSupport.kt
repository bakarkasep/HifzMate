package lat.palm.hifzmate.background

import java.time.Instant
import java.time.LocalDate
import lat.palm.hifzmate.domain.model.ExistingSession
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduler
import lat.palm.hifzmate.domain.repository.SessionRepository
import java.time.LocalDate as Date

/** Waktu "sekarang" tetap untuk semua tes PP-3. */
val NOW: Instant = Instant.parse("2026-12-20T00:00:00Z")

fun minutesAfterNow(m: Long): Instant = NOW.plusSeconds(m * 60)

fun goal(id: Long = 1, status: GoalStatus = GoalStatus.ACTIVE) = MemorizationGoal(
    id = id, userId = 1, previousGoalId = null, title = "Juz 30",
    startJuz = 30, endJuz = 30, startAyahId = 6000, endAyahId = 6236,
    startDate = LocalDate.of(2026, 12, 20), deadlineDate = LocalDate.of(2027, 6, 20),
    totalAyah = 237, totalWeight = 1000.0, capacityPerSession = null,
    status = status, calcVersion = 1, isUnrealistic = false, reminderConfigured = false,
    createdAt = NOW, updatedAt = NOW, completedAt = null
)

fun session(
    id: Long,
    at: Instant,
    goalId: Long = 1,
    status: SessionStatus = SessionStatus.SCHEDULED,
    label: String = "Subuh",
    startAyahId: Int = 6081,
    endAyahId: Int = 6085
) = MemorizationSession(
    id = id, goalId = goalId, sessionDate = Date.of(2026, 12, 20),
    scheduleId = 10, scheduleLabel = label,
    startAyahId = startAyahId, endAyahId = endAyahId, plannedAyahCount = endAyahId - startAyahId + 1, plannedWeight = 20.0,
    scheduledAt = at, windowEndAt = at.plusSeconds(3600),
    status = status, calcVersion = 1, createdAt = NOW, updatedAt = NOW
)

class FakeClock(var current: Instant = NOW) : Clock {
    override fun now(): Instant = current
}

/** AlarmManager palsu: mencatat alarm yang aktif. */
class FakeAlarmGateway(var exactAllowed: Boolean = true) : AlarmGateway {
    val exact = LinkedHashMap<Long, Long>()
    val inexact = LinkedHashMap<Long, Long>()
    val cancelled = ArrayList<Long>()
    var securityExceptionOnExact = false
    var failForSessionIds = HashSet<Long>()

    /** id sesi -> waktu (ms) dari semua alarm yang masih aktif, tepat maupun tidak tepat. */
    val active: Map<Long, Long> get() = LinkedHashMap<Long, Long>().also { it.putAll(exact); it.putAll(inexact) }

    override fun canScheduleExactAlarms() = exactAllowed

    override fun setExact(sessionId: Long, atMillis: Long) {
        if (sessionId in failForSessionIds) throw IllegalStateException("gagal memasang $sessionId")
        if (securityExceptionOnExact) throw SecurityException("izin alarm tepat dicabut")
        inexact.remove(sessionId)
        exact[sessionId] = atMillis
    }

    override fun setInexact(sessionId: Long, atMillis: Long) {
        if (sessionId in failForSessionIds) throw IllegalStateException("gagal memasang $sessionId")
        exact.remove(sessionId)
        inexact[sessionId] = atMillis
    }

    override fun cancel(sessionId: Long) {
        cancelled += sessionId
        exact.remove(sessionId)
        inexact.remove(sessionId)
    }
}

class InMemoryAlarmRegistry(var ids: Set<Long> = emptySet()) : AlarmRegistry {
    override fun load(): Set<Long> = ids
    override fun save(ids: Set<Long>) {
        this.ids = ids.toSet()
    }
}

/** Mengikuti perilaku DAO nyata di repo: tidak menyaring status selain SUPERSEDED (jadi penyaringan di penjadwal ikut teruji). */
class FakeSessionRepository : SessionRepository {
    val rows = LinkedHashMap<Long, MemorizationSession>()
    val statusUpdates = ArrayList<Triple<Long, SessionStatus, Instant>>()

    fun put(vararg sessions: MemorizationSession) = sessions.forEach { rows[it.id] = it }

    override suspend fun insertAll(sessions: List<MemorizationSession>): List<Long> {
        sessions.forEach { rows[it.id] = it }
        return sessions.map { it.id }
    }

    override suspend fun getById(id: Long) = rows[id]

    override suspend fun existingByKey(goalId: Long): Map<Pair<LocalDate, Long>, ExistingSession> = emptyMap()

    override suspend fun supersedeFuture(goalId: Long, now: Instant) {
        rows.replaceAll { _, s ->
            if (s.goalId == goalId && s.scheduledAt.isAfter(now) &&
                (s.status == SessionStatus.SCHEDULED || s.status == SessionStatus.NOTIFIED)
            ) s.copy(status = SessionStatus.SUPERSEDED) else s
        }
    }

    override suspend fun getOpenPastWindow(now: Instant) = emptyList<MemorizationSession>()

    override suspend fun getNextSessions(now: Instant, limit: Int): List<MemorizationSession> =
        rows.values
            .filter { !it.scheduledAt.isBefore(now) && it.status != SessionStatus.SUPERSEDED }
            .sortedBy { it.scheduledAt }
            .take(limit)

    override suspend fun updateStatus(sessionId: Long, status: SessionStatus, now: Instant) {
        statusUpdates += Triple(sessionId, status, now)
        rows[sessionId]?.let { rows[sessionId] = it.copy(status = status, updatedAt = now) }
    }
}

class FakeGoalRepository(var active: MemorizationGoal? = goal()) : GoalRepository {
    val byId = LinkedHashMap<Long, MemorizationGoal>()

    init {
        active?.let { byId[it.id] = it }
    }

    override suspend fun getActive() = active
    override suspend fun getById(id: Long) = byId[id]
    override suspend fun insert(goal: MemorizationGoal): Long = goal.id.also { byId[it] = goal }
    override suspend fun archive(goalId: Long, now: Instant) {}
    override suspend fun updateCalc(goalId: Long, calcVersion: Int, isUnrealistic: Boolean, now: Instant) {}
    override suspend fun markCompleted(goalId: Long, now: Instant) {}
}

/** Mencatat pemanggilan penjadwal (untuk tes handler dan worker). */
class RecordingScheduler : ReminderScheduler {
    val calls = ArrayList<String>()
    override suspend fun reschedule(goalId: Long) { calls += "reschedule($goalId)" }
    override suspend fun cancelForSession(sessionId: Long) { calls += "cancel($sessionId)" }
    override suspend fun rescheduleAll() { calls += "rescheduleAll" }
}

class RecordingPoster(var accept: Boolean = true) : NotificationPoster {
    class Posted(val session: MemorizationSession, val ranges: List<SurahAyahRange>)

    val posted = ArrayList<Posted>()
    val goalDone = ArrayList<String>()

    override fun postSessionReminder(session: MemorizationSession, ranges: List<SurahAyahRange>): Boolean {
        if (!accept) return false
        posted += Posted(session, ranges)
        return true
    }

    override fun postGoalCompleted(goalTitle: String): Boolean {
        if (!accept) return false
        goalDone += goalTitle
        return true
    }
}

/** Pembungkus SessionRepository yang bisa diubah perilakunya per tes. */
open class SessionRepositoryDelegate(private val d: SessionRepository) : SessionRepository by d
