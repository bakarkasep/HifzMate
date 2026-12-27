package lat.palm.hifzmate.domain.usecase

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lat.palm.hifzmate.domain.logic.*
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import java.time.Instant
import java.util.concurrent.CancellationException

class RecalculatePlanUseCase(
    private val goals: GoalRepository,
    private val schedules: ReminderScheduleRepository,
    private val sessions: SessionRepository,
    private val quranReader: QuranReader,
    private val settingsRepository: UserSettingsRepository,
    private val slotBuilder: SlotBuilder,
    private val markMissed: MarkMissedSessionsUseCase,
    private val transactionRunner: TransactionRunner,
    private val scheduler: ReminderScheduler,
    private val clock: Clock,
    private val mutex: Mutex,
    private val getMasteredIds:
    suspend (Long, Int, Int) -> Set<Int>,
    private val recordRecalculated:
    suspend (MemorizationGoal, List<Verse>, Plan) -> Unit,
    private val recordGoalCompleted:
    suspend (MemorizationGoal) -> Unit,
    private val methodResolver: (String) -> MethodParams? = {
            key -> PrayerMethods.KEMENAG.takeIf {
        it.key == key
    }
    }
) {

    suspend operator fun invoke(
        goalId: Long,
        rescheduleReminder: Boolean = true
    ): RecalculatePlanResult = mutex.withLock {

        // Tandai sesi yang sudah terlewat
        val missed = markMissed()

        val now = clock.now()

        val result = transactionRunner.run {
            recalculate(goalId, now, missed)
        }

        // Jadwalkan alarm setelah transaksi selesai
        if (
            result is RecalculatePlanResult.Success &&
            rescheduleReminder
        ) {

            try {
                scheduler.reschedule(goalId)

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                return@withLock result.copy(
                    reminderSchedulingFailed = true
                )
            }
        }

        result
    }

    private suspend fun recalculate(
        goalId: Long,
        now: Instant,
        missed: MarkMissedResult
    ): RecalculatePlanResult {

        // 1. Ambil target
        val goal = goals.getById(goalId)
            ?: return RecalculatePlanResult.GoalNotFound

        if (goal.status != GoalStatus.ACTIVE) {
            return RecalculatePlanResult.GoalNotActive
        }

        // 2. Ambil materi hafalan
        val ayahs = quranReader.getAyahsInRange(
            goal.startAyahId,
            goal.endAyahId
        ).sortedBy { it.id }

        val expectedCount =
            goal.endAyahId.toLong() - goal.startAyahId + 1

        if (
            expectedCount <= 0 ||
            ayahs.size.toLong() != expectedCount ||
            ayahs.withIndex().any { (index, ayah) ->
                ayah.id.toLong() !=
                        goal.startAyahId.toLong() + index
            }
        ) {
            return RecalculatePlanResult.InvalidAyahRange
        }

        // 3. Keluarkan ayat yang sudah MASTERED
        val masteredIds = getMasteredIds(
            goal.userId,
            goal.startAyahId,
            goal.endAyahId
        )

        val remaining = ayahs
            .filter { it.id !in masteredIds }
            .map { it.toVerse() }

        // 4. Ambil sesi terdahulu
        val existing = sessions
            .existingByKey(goalId)
            .filterValues {
                it.status != SessionStatus.SUPERSEDED
            }

        val oldOpen = existing.values
            .distinctBy { it.id }
            .mapNotNull {
                sessions.getById(it.id)
            }
            .filter {

                it.goalId == goalId &&
                        (
                                it.status == SessionStatus.SCHEDULED ||
                                        it.status == SessionStatus.NOTIFIED
                                ) &&
                        it.windowEndAt.isAfter(now)
            }

        // 5. Selesaikan target jika seluruh ayat dikuasai
        if (remaining.isEmpty()) {

            for (session in oldOpen) {

                sessions.updateStatus(
                    session.id,
                    SessionStatus.SUPERSEDED,
                    now
                )
            }

            goals.markCompleted(goalId, now)

            recordGoalCompleted(
                goal.copy(
                    status = GoalStatus.COMPLETED,
                    updatedAt = now,
                    completedAt = now
                )
            )

            return RecalculatePlanResult.Success(
                goalId = goalId,
                plan = Plan.Completed,
                calcVersion = goal.calcVersion,
                changed = true
            )
        }

        // 6. Ambil jadwal aktif
        val activeSchedules =
            schedules.getEnabled(goalId).filter {
                it.isEnabled && it.deletedAt == null
            }

        val plan: Plan

        if (activeSchedules.isEmpty()) {

            plan = Plan.NoActiveSchedule

        } else {

            // 7. Ambil lokasi dan metode waktu salat
            val settings = settingsRepository.get()

            // Lokasi dan metode hanya wajib untuk jadwal berbasis waktu salat
            val needsLocation =
                TargetSchedules.needsLocation(activeSchedules)

            val location = settings.location

            if (needsLocation && location == null) {
                return RecalculatePlanResult.LocationRequired
            }

            val method: MethodParams? = if (needsLocation) {
                methodResolver(
                    settings.prayerMethodKey
                ) ?: return RecalculatePlanResult
                    .UnsupportedPrayerMethod(
                        settings.prayerMethodKey
                    )
            } else {
                null
            }

            val zone = location?.zoneId
                ?: java.time.ZoneId.systemDefault()

            val today = now.atZone(zone)
                .toLocalDate()

            val firstDate = maxOf(
                today,
                goal.startDate
            )

            // Pertahankan waktu sesi yang telah dimulai
            // dan informasi sesi yang telah ditutup.
            val existingForSlots = existing.filterValues {

                it.status in setOf(
                    SessionStatus.COMPLETED,
                    SessionStatus.PARTIAL,
                    SessionStatus.FAILED,
                    SessionStatus.MISSED
                ) || !it.scheduledAt.isAfter(now)
            }

            // 8. Bangun ulang slot
            val slots = slotBuilder.build(
                schedules = activeSchedules,
                existing = existingForSlots,
                startDate = firstDate,
                deadline = goal.deadlineDate,
                location = location,
                method = method,
                zone = zone
            )

            val pageWordTotals = quranReader.getPageWordTotals(
                ayahs.map { it.page }.toSet()
            )

            // 9. Hitung ulang pembagian materi
            plan = planSessions(
                remaining = remaining,
                slots = slots,
                activeScheduleCount = activeSchedules.size,
                t = now,
                capacity = goal.capacityPerSession,
                pageWordTotals = pageWordTotals
            )
        }

        val newVersion = goal.calcVersion + 1

        val isUnrealistic = when (plan) {

            is Plan.Scheduled -> plan.hasWarning

            Plan.NoTimeLeft -> true

            else -> false
        }

        // 10. Bentuk sesi pengganti
        val replacements = if (plan is Plan.Scheduled) {

            plan.assignments.map { (slot, segment) ->

                val previous = existing[
                    slot.date to slot.scheduleId
                ]

                val alreadyNotified =
                    previous?.status == SessionStatus.NOTIFIED &&
                            previous.scheduledAt == slot.scheduledAt &&
                            !slot.scheduledAt.isAfter(now) &&
                            slot.windowEndAt.isAfter(now)

                MemorizationSession(
                    id = 0L,
                    goalId = goalId,
                    sessionDate = slot.date,
                    scheduleId = slot.scheduleId,
                    scheduleLabel = slot.scheduleLabel,
                    startAyahId = segment.firstId,
                    endAyahId = segment.lastId,
                    plannedAyahCount = remaining.count {
                        it.id in
                                segment.firstId..segment.lastId
                    },
                    plannedWeight = segment.weight,
                    scheduledAt = slot.scheduledAt,
                    windowEndAt = slot.windowEndAt,
                    status = if (alreadyNotified) {
                        SessionStatus.NOTIFIED
                    } else {
                        SessionStatus.SCHEDULED
                    },
                    calcVersion = newVersion,
                    createdAt = previous?.createdAt ?: now,
                    updatedAt = now
                )
            }

        } else {
            emptyList()
        }

        val oldByKey = oldOpen.associateBy {
            it.sessionDate to it.scheduleId
        }

        // 11. Cegah kalkulasi ulang yang sama
        val samePlan =
            oldOpen.size == replacements.size &&
                    replacements.all { replacement ->

                        val previous = oldByKey[
                            replacement.sessionDate to
                                    replacement.scheduleId
                        ]

                        previous != null &&
                                sameAssignment(previous, replacement)
                    }

        if (
            samePlan &&
            goal.isUnrealistic == isUnrealistic &&
            goalId !in missed.affectedGoalIds
        ) {

            return RecalculatePlanResult.Success(
                goalId = goalId,
                plan = plan,
                calcVersion = goal.calcVersion,
                changed = false
            )
        }

        // Pertahankan sesi NOTIFIED yang masih berlangsung
        // apabila pembagian materinya tidak berubah.
        val retainedKeys = replacements.mapNotNull {
                replacement ->

            val key = replacement.sessionDate to
                    replacement.scheduleId

            val previous = oldByKey[key]

            if (
                previous != null &&
                previous.status == SessionStatus.NOTIFIED &&
                !previous.scheduledAt.isAfter(now) &&
                previous.windowEndAt.isAfter(now) &&
                sameAssignment(previous, replacement)
            ) {
                key
            } else {
                null
            }
        }.toSet()

        // 12. Tandai sesi lama sebagai SUPERSEDED
        for (session in oldOpen) {

            val key = session.sessionDate to
                    session.scheduleId

            if (key !in retainedKeys) {

                sessions.updateStatus(
                    session.id,
                    SessionStatus.SUPERSEDED,
                    now
                )
            }
        }

        // 13. Simpan sesi baru tanpa menduplikasi sesi
        val newSessions = replacements.filter {

            val key = it.sessionDate to it.scheduleId

            key !in retainedKeys
        }

        if (newSessions.isNotEmpty()) {
            sessions.insertAll(newSessions)
        }

        // 14. Perbarui versi kalkulasi
        goals.updateCalc(
            goalId = goalId,
            calcVersion = newVersion,
            isUnrealistic = isUnrealistic,
            now = now
        )

        // 15. Simpan riwayat kalkulasi ulang
        recordRecalculated(
            goal.copy(
                calcVersion = newVersion,
                isUnrealistic = isUnrealistic,
                updatedAt = now
            ),
            remaining,
            plan
        )

        return RecalculatePlanResult.Success(
            goalId = goalId,
            plan = plan,
            calcVersion = newVersion,
            changed = true
        )
    }

    private fun sameAssignment(
        previous: MemorizationSession,
        replacement: MemorizationSession
    ): Boolean {

        return previous.copy(
            id = replacement.id,
            calcVersion = replacement.calcVersion,
            updatedAt = replacement.updatedAt
        ) == replacement
    }
}