package lat.palm.hifzmate.domain.usecase

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import java.time.Instant
import java.util.concurrent.CancellationException

class ChangeGoalUseCase(
    private val calculatePlan: CalculatePlanUseCase,
    private val goals: GoalRepository,
    private val schedules: ReminderScheduleRepository,
    private val sessions: SessionRepository,
    private val transactionRunner: TransactionRunner,
    private val scheduler: ReminderScheduler,
    private val mutex: Mutex,
    private val recordGoalChanged:
    suspend (
        MemorizationGoal,
        MemorizationGoal,
        List<Int>
    ) -> Unit
) {

    // Tahap pertama: pratinjau tanpa menyimpan
    suspend fun preview(
        goalId: Long,
        newTitle: String,
        request: GoalPlanRequest
    ): ChangeGoalResult {

        if (newTitle.isBlank()) {
            return ChangeGoalResult.EmptyTitle
        }

        val oldGoal = goals.getById(goalId)
            ?: return ChangeGoalResult.GoalNotFound

        if (
            oldGoal.status != GoalStatus.ACTIVE ||
            goals.getAllActive().none { it.id == goalId }
        ) {
            return ChangeGoalResult.GoalNotActive
        }

        // Gunakan jadwal aktif dari target lama
        val inheritedSchedules =
            schedules.getEnabled(goalId).filter {
                it.isEnabled && it.deletedAt == null
            }

        val newRequest = request.copy(
            userId = oldGoal.userId,
            schedules = inheritedSchedules
        )

        val calculation = calculatePlan(newRequest)

        if (calculation !is GoalPlanResult.Ready) {

            return ChangeGoalResult.PreviewRejected(
                calculation
            )
        }

        val openCount = getOpenSessions(
            goalId,
            calculation.calculatedAt
        ).size

        return ChangeGoalResult.Preview(
            oldGoal = oldGoal,
            newTitle = newTitle.trim(),
            request = newRequest,
            calculation = calculation,
            previousOpenSessionCount = openCount
        )
    }

    // Tahap kedua: konfirmasi perubahan
    suspend fun confirm(
        preview: ChangeGoalResult.Preview,
        confirmed: Boolean
    ): ChangeGoalResult {

        if (!confirmed) {
            return ChangeGoalResult.ConfirmationRequired
        }

        return mutex.withLock {

            val result: ChangeGoalResult =
                transactionRunner.run {

                    // Hitung kembali untuk mencegah
                    // penyimpanan pratinjau yang sudah lama.
                    val fresh = this@ChangeGoalUseCase.preview(
                        goalId = preview.oldGoal.id,
                        newTitle = preview.newTitle,
                        request = preview.request
                    )

                    if (fresh !is ChangeGoalResult.Preview) {
                        return@run fresh
                    }

                    if (!samePreview(preview, fresh)) {

                        return@run ChangeGoalResult.PreviewChanged(
                            fresh
                        )
                    }

                    val oldGoal = fresh.oldGoal
                    val calculation = fresh.calculation
                    val now = calculation.calculatedAt

                    // Arsipkan target lama
                    goals.archive(oldGoal.id, now)

                    // Tandai sesi lama yang masih terbuka
                    for (session in getOpenSessions(
                        oldGoal.id,
                        now
                    )) {

                        sessions.updateStatus(
                            session.id,
                            SessionStatus.SUPERSEDED,
                            now
                        )
                    }

                    // Buat target baru
                    val newGoal = oldGoal.copy(
                        id = 0L,
                        previousGoalId = oldGoal.id,
                        title = fresh.newTitle,
                        startJuz =
                            calculation.ayahs.first().juz,
                        endJuz =
                            calculation.ayahs.last().juz,
                        startAyahId =
                            calculation.range.startId,
                        endAyahId =
                            calculation.range.endId,
                        startDate =
                            fresh.request.startDate,
                        deadlineDate =
                            fresh.request.deadlineDate,
                        totalAyah =
                            calculation.ayahs.size,
                        totalWeight =
                            calculation.ayahs.sumOf {
                                it.wordCount.toDouble()
                            },
                        capacityPerSession =
                            fresh.request.capacityPerSession,
                        status = GoalStatus.ACTIVE,
                        calcVersion = 1,
                        isUnrealistic =
                            calculation.hasWarning,
                        reminderConfigured = true,
                        createdAt = now,
                        updatedAt = now,
                        completedAt = null
                    )

                    val newGoalId = goals.insert(newGoal)

                    check(newGoalId > 0)

                    // Salin jadwal aktif target lama
                    schedules.copyActiveSchedules(
                        fromGoalId = oldGoal.id,
                        toGoalId = newGoalId
                    )

                    schedules.markConfigured(newGoalId)

                    val copiedSchedules =
                        schedules.getEnabled(newGoalId)

                    check(
                        copiedSchedules.size ==
                                calculation.schedules.size
                    )

                    // Petakan ID jadwal pratinjau
                    // ke ID jadwal yang tersimpan.
                    val scheduleMapping =
                        calculation.schedules.associate {
                                draft ->

                            val saved = checkNotNull(
                                copiedSchedules.singleOrNull {
                                        candidate ->

                                    candidate == draft.copy(
                                        id = candidate.id,
                                        goalId = newGoalId
                                    )
                                }
                            )

                            check(saved.id > 0)

                            draft.id to saved
                        }

                    // Buat sesi target baru
                    val newSessions =
                        calculation.plan.assignments.map {
                                (slot, segment) ->

                            val savedSchedule =
                                checkNotNull(
                                    scheduleMapping[
                                        slot.scheduleId
                                    ]
                                )

                            MemorizationSession(
                                id = 0L,
                                goalId = newGoalId,
                                sessionDate = slot.date,
                                scheduleId = savedSchedule.id,
                                scheduleLabel =
                                    savedSchedule.label,
                                startAyahId =
                                    segment.firstId,
                                endAyahId =
                                    segment.lastId,
                                plannedAyahCount =
                                    calculation.remaining.count {
                                        it.id in
                                                segment.firstId..
                                                segment.lastId
                                    },
                                plannedWeight =
                                    segment.weight,
                                scheduledAt =
                                    slot.scheduledAt,
                                windowEndAt =
                                    slot.windowEndAt,
                                status =
                                    SessionStatus.SCHEDULED,
                                calcVersion = 1,
                                createdAt = now,
                                updatedAt = now
                            )
                        }

                    sessions.insertAll(newSessions)

                    // Catat riwayat GOAL_CHANGED
                    recordGoalChanged(
                        oldGoal.copy(
                            status = GoalStatus.ARCHIVED,
                            updatedAt = now
                        ),
                        newGoal.copy(id = newGoalId),
                        calculation.skippedAyahIds
                    )

                    ChangeGoalResult.Changed(
                        previousGoalId = oldGoal.id,
                        newGoalId = newGoalId,
                        warnings = calculation.plan.warnings,
                        skippedAyahIds =
                            calculation.skippedAyahIds
                    )
                }

            // Perbarui pengingat kedua target
            // setelah transaksi selesai.
            if (result is ChangeGoalResult.Changed) {

                var schedulingFailed = false

                for (goalId in listOf(
                    result.previousGoalId,
                    result.newGoalId
                )) {

                    try {
                        scheduler.reschedule(goalId)

                    } catch (e: CancellationException) {

                        throw e

                    } catch (e: Exception) {

                        schedulingFailed = true
                    }
                }

                result.copy(
                    reminderSchedulingFailed =
                        schedulingFailed
                )

            } else {
                result
            }
        }
    }

    private suspend fun getOpenSessions(
        goalId: Long,
        now: Instant
    ): List<ExistingSession> {

        return sessions.existingByKey(goalId)
            .values
            .distinctBy { it.id }
            .filter {

                (
                        it.status == SessionStatus.SCHEDULED ||
                                it.status == SessionStatus.NOTIFIED
                        ) && it.windowEndAt.isAfter(now)
            }
    }

    private fun samePreview(
        previous: ChangeGoalResult.Preview,
        fresh: ChangeGoalResult.Preview
    ): Boolean {

        return previous.oldGoal == fresh.oldGoal &&
                previous.newTitle == fresh.newTitle &&
                previous.request == fresh.request &&
                previous.previousOpenSessionCount ==
                fresh.previousOpenSessionCount &&
                previous.calculation.copy(
                    calculatedAt =
                        fresh.calculation.calculatedAt
                ) == fresh.calculation
    }
}