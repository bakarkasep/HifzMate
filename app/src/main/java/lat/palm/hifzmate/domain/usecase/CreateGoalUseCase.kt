package lat.palm.hifzmate.domain.usecase

import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import java.util.concurrent.CancellationException

class CreateGoalUseCase(
    private val calculatePlan: CalculatePlanUseCase,
    private val goals: GoalRepository,
    private val schedules: ReminderScheduleRepository,
    private val sessions: SessionRepository,
    private val transactionRunner: TransactionRunner,
    private val scheduler: ReminderScheduler,
    private val recordGoalCreated:
    suspend (MemorizationGoal, List<Int>) -> Unit
) {

    suspend operator fun invoke(
        title: String,
        request: GoalPlanRequest,
        acceptWarnings: Boolean = false
    ): CreateGoalResult {

        if (title.isBlank()) {
            return CreateGoalResult.EmptyTitle
        }

        val result: CreateGoalResult =
            transactionRunner.run {

                // 1. Batasi jumlah target aktif dan cegah ayat yang sama
                //    dihafal di dua target sekaligus
                val activeGoals = goals.getAllActive()

                if (activeGoals.size >= MAX_ACTIVE_GOALS) {

                    return@run CreateGoalResult.TooManyActiveGoals(
                        MAX_ACTIVE_GOALS
                    )
                }

                val newRange = request.range as? RangeResult.Valid

                if (newRange != null) {

                    val clash = activeGoals.firstOrNull {
                        newRange.startId <= it.endAyahId &&
                                it.startAyahId <= newRange.endId
                    }

                    if (clash != null) {

                        return@run CreateGoalResult.RangeOverlaps(
                            clash.id,
                            clash.title
                        )
                    }
                }

                // 2. Hitung ulang pratinjau
                val preview = calculatePlan(request)

                if (preview !is GoalPlanResult.Ready) {

                    return@run CreateGoalResult.PreviewRejected(
                        preview
                    )
                }

                // 3. Konfirmasi jika ada peringatan
                if (
                    preview.hasWarning &&
                    !acceptWarnings
                ) {
                    return@run CreateGoalResult
                        .RequiresConfirmation(preview)
                }

                val now = preview.calculatedAt

                // 4. Buat target hafalan
                val goal = MemorizationGoal(
                    id = 0L,
                    userId = request.userId,
                    previousGoalId = null,
                    title = title.trim(),
                    startJuz = preview.ayahs.first().juz,
                    endJuz = preview.ayahs.last().juz,
                    startAyahId = preview.range.startId,
                    endAyahId = preview.range.endId,
                    startDate = request.startDate,
                    deadlineDate = request.deadlineDate,
                    totalAyah = preview.ayahs.size,
                    totalWeight = preview.ayahs.sumOf {
                        it.wordCount.toDouble()
                    },
                    capacityPerSession =
                        request.capacityPerSession,
                    status = GoalStatus.ACTIVE,
                    calcVersion = 1,
                    isUnrealistic = preview.hasWarning,
                    reminderConfigured =
                        request.schedules != null,
                    createdAt = now,
                    updatedAt = now,
                    completedAt = null
                )

                // 5. Simpan target
                val goalId = goals.insert(goal)

                check(goalId > 0)

                val savedGoal = goal.copy(
                    id = goalId
                )

                // 6. Simpan jadwal dan petakan ID
                val scheduleMapping = saveSchedules(
                    goalId = goalId,
                    request = request,
                    preview = preview
                )

                // 7. Buat seluruh sesi hafalan
                val newSessions =
                    preview.plan.assignments.map {
                            (slot, segment) ->

                        val savedSchedule =
                            checkNotNull(
                                scheduleMapping[slot.scheduleId]
                            )

                        val plannedCount =
                            preview.remaining.count {
                                it.id in
                                        segment.firstId..segment.lastId
                            }

                        MemorizationSession(
                            id = 0L,
                            goalId = goalId,
                            sessionDate = slot.date,
                            scheduleId = savedSchedule.id,
                            scheduleLabel = savedSchedule.label,
                            startAyahId = segment.firstId,
                            endAyahId = segment.lastId,
                            plannedAyahCount = plannedCount,
                            plannedWeight = segment.weight,
                            scheduledAt = slot.scheduledAt,
                            windowEndAt = slot.windowEndAt,
                            status = SessionStatus.SCHEDULED,
                            calcVersion = 1,
                            createdAt = now,
                            updatedAt = now
                        )
                    }

                // 8. Simpan seluruh sesi
                sessions.insertAll(newSessions)

                // 9. Catat riwayat GOAL_CREATED
                recordGoalCreated(
                    savedGoal,
                    preview.skippedAyahIds
                )

                CreateGoalResult.Created(
                    goalId = goalId,
                    warnings = preview.plan.warnings,
                    skippedAyahIds = preview.skippedAyahIds
                )
            }

        // 10. Jadwalkan alarm setelah transaksi selesai
        if (result is CreateGoalResult.Created) {

            try {
                scheduler.reschedule(result.goalId)

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                return result.copy(
                    reminderSchedulingFailed = true
                )
            }
        }

        return result
    }

    companion object {

        /** Batas target aktif bersamaan. */
        const val MAX_ACTIVE_GOALS = 5
    }

    private suspend fun saveSchedules(
        goalId: Long,
        request: GoalPlanRequest,
        preview: GoalPlanResult.Ready
    ): Map<Long, ReminderSchedule> {

        // Gunakan jadwal bawaan jika belum dikonfigurasi
        if (request.schedules == null) {

            schedules.ensureDefaults(goalId)

            val savedSchedules = schedules.getAll(goalId)

            return preview.schedules.associate { draft ->

                val saved = checkNotNull(
                    savedSchedules.singleOrNull {

                        it.kind == draft.kind &&
                                it.prayerKey == draft.prayerKey &&
                                it.offsetMinutes == draft.offsetMinutes &&
                                it.endRule == draft.endRule &&
                                it.endMinutes == draft.endMinutes &&
                                it.timeOfDayMinutes ==
                                draft.timeOfDayMinutes &&
                                it.isEnabled == draft.isEnabled &&
                                it.source == ScheduleSource.DEFAULT &&
                                it.deletedAt == null
                    }
                )

                check(saved.id > 0)

                draft.id to saved
            }
        }

        // Jika pengguna mengatur jadwal sendiri
        val mapping = preview.schedules.associate { draft ->

            val candidate = draft.copy(
                id = 0L,
                goalId = goalId
            )

            val savedId = schedules.insert(candidate)

            check(savedId > 0)

            draft.id to candidate.copy(id = savedId)
        }

        schedules.markConfigured(goalId)

        return mapping
    }
}