package lat.palm.hifzmate.domain.usecase

import lat.palm.hifzmate.domain.logic.*
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import java.time.ZoneId

class GetDashboardStateUseCase(
    private val goals: GoalRepository,
    private val schedules: ReminderScheduleRepository,
    private val sessions: SessionRepository,
    private val quranReader: QuranReader,
    private val settingsRepository: UserSettingsRepository,
    private val slotBuilder: SlotBuilder,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
    private val getMasteredIds:
    suspend (Long, Int, Int) -> Set<Int>,
    private val getReminderPermissions:
    suspend () -> DashboardReminderPermissions,
    private val methodResolver: (String) -> MethodParams? = {
            key -> PrayerMethods.KEMENAG.takeIf {
        it.key == key
    }
    }
) {

    suspend operator fun invoke(): DashboardState {

        return transactionRunner.run {

            val settings = settingsRepository.get()

            // 1. Periksa apakah ada target aktif
            val goal = goals.getActive()
                ?: return@run DashboardState.NoActiveGoal(
                    locationRequired = settings.location == null
                )

            val now = clock.now()

            // 2. Ambil seluruh ayat target
            val ayahs = quranReader.getAyahsInRange(
                goal.startAyahId,
                goal.endAyahId
            ).sortedBy { it.id }

            val expectedCount =
                goal.endAyahId.toLong() -
                        goal.startAyahId + 1

            if (
                expectedCount <= 0 ||
                ayahs.size.toLong() != expectedCount ||
                ayahs.withIndex().any { (index, ayah) ->
                    ayah.id.toLong() !=
                            goal.startAyahId.toLong() + index
                }
            ) {

                return@run DashboardState.DataError(
                    goal.id,
                    CreateGoalError.AYAH_NOT_FOUND
                )
            }

            // 3. Hitung progres hafalan
            val masteredIds = getMasteredIds(
                goal.userId,
                goal.startAyahId,
                goal.endAyahId
            )

            val masteredCount = ayahs.count {
                it.id in masteredIds
            }

            val remainingAyahs = ayahs.filter {
                it.id !in masteredIds
            }

            val remaining = remainingAyahs.map {
                it.toVerse()
            }

            // 4. Ambil jadwal aktif
            val activeSchedules =
                schedules.getEnabled(goal.id).filter {
                    it.isEnabled && it.deletedAt == null
                }

            val activeScheduleIds =
                activeSchedules.map { it.id }.toSet()

            // 5. Ambil sesi yang tersimpan
            val existing = sessions
                .existingByKey(goal.id)
                .filterValues {
                    it.status != SessionStatus.SUPERSEDED
                }

            // 6. Cari sesi berikutnya
            val nextSession = existing.values
                .distinctBy { it.id }
                .mapNotNull {
                    sessions.getById(it.id)
                }
                .filter { session ->

                    session.goalId == goal.id &&
                            session.scheduleId in
                            activeScheduleIds &&
                            (
                                    session.status ==
                                            SessionStatus.SCHEDULED ||
                                            session.status ==
                                            SessionStatus.NOTIFIED
                                    ) &&
                            session.windowEndAt.isAfter(now) &&
                            session.windowEndAt.isAfter(
                                session.scheduledAt
                            ) &&
                            remainingAyahs.any {
                                it.id in
                                        session.startAyahId..
                                        session.endAyahId
                            }
                }
                .sortedWith(
                    compareBy<MemorizationSession> {
                        it.scheduledAt
                    }.thenBy {
                        it.id
                    }
                )
                .firstOrNull()

            // 7. Siapkan rentang ayat untuk tampilan
            val nextSessionRanges =
                if (nextSession != null) {

                    formatRanges(
                        remainingAyahs.filter {
                            it.id in
                                    nextSession.startAyahId..
                                    nextSession.endAyahId
                        }
                    )

                } else {
                    emptyList()
                }

            // 8. Periksa kondisi jadwal dan peringatan
            var warnings = emptyList<PlanWarning>()

            var availableSlotCount = 0

            val location = settings.location

            val method = methodResolver(
                settings.prayerMethodKey
            )

            // Lokasi dan metode hanya wajib untuk jadwal berbasis waktu salat
            val needsLocation =
                TargetSchedules.needsLocation(activeSchedules)

            val scheduleStatus = when {

                remaining.isEmpty() ->

                    DashboardScheduleStatus
                        .GOAL_COMPLETION_PENDING

                activeSchedules.isEmpty() ->

                    DashboardScheduleStatus
                        .NO_ACTIVE_SCHEDULE

                needsLocation && location == null ->

                    DashboardScheduleStatus
                        .LOCATION_REQUIRED

                needsLocation && method == null ->

                    DashboardScheduleStatus
                        .UNSUPPORTED_PRAYER_METHOD

                else -> {

                    val zone = location?.zoneId
                        ?: ZoneId.systemDefault()

                    val today = now
                        .atZone(zone)
                        .toLocalDate()

                    val existingForSlots =
                        existing.filterValues {

                            it.status in setOf(
                                SessionStatus.COMPLETED,
                                SessionStatus.PARTIAL,
                                SessionStatus.FAILED,
                                SessionStatus.MISSED
                            ) ||
                                    !it.scheduledAt.isAfter(now)
                        }

                    val slots = slotBuilder.build(
                        schedules = activeSchedules,
                        existing = existingForSlots,
                        startDate = maxOf(
                            today,
                            goal.startDate
                        ),
                        deadline = goal.deadlineDate,
                        location = location,
                        method = method,
                        zone = zone
                    )

                    val pageWordTotals =
                        quranReader.getPageWordTotals(
                            remainingAyahs.map { it.page }.toSet()
                        )

                    availableSlotCount =
                        availableSlots(slots, now).size

                    when (
                        val plan = planSessions(
                            remaining = remaining,
                            slots = slots,
                            activeScheduleCount =
                                activeSchedules.size,
                            t = now,
                            capacity = goal.capacityPerSession,
                            pageWordTotals = pageWordTotals
                        )
                    ) {

                        Plan.Completed ->
                            DashboardScheduleStatus
                                .GOAL_COMPLETION_PENDING

                        Plan.NoActiveSchedule ->
                            DashboardScheduleStatus
                                .NO_ACTIVE_SCHEDULE

                        Plan.NoTimeLeft ->
                            DashboardScheduleStatus
                                .NO_TIME_LEFT

                        is Plan.Scheduled -> {

                            warnings = plan.warnings

                            if (nextSession == null) {

                                DashboardScheduleStatus
                                    .PLAN_NOT_READY

                            } else {

                                DashboardScheduleStatus
                                    .NORMAL
                            }
                        }
                    }
                }
            }

            // 9. Ambil status izin dari PP-3
            val permissions = getReminderPermissions()

            // 10. Kembalikan seluruh data dashboard
            DashboardState.Ready(
                goal = goal,
                totalAyah = ayahs.size,
                masteredAyahCount = masteredCount,
                nextSession = nextSession,
                nextSessionRanges = nextSessionRanges,
                activeScheduleCount = activeSchedules.size,
                availableSlotCount = availableSlotCount,
                scheduleStatus = scheduleStatus,
                warnings = warnings,
                permissions = permissions
            )
        }
    }

    private fun formatRanges(
        ayahs: List<QuranAyah>
    ): List<SurahAyahRange> {

        val ranges = mutableListOf<SurahAyahRange>()

        for (ayah in ayahs) {

            val previous = ranges.lastOrNull()

            if (
                previous != null &&
                previous.surahId == ayah.surahId &&
                previous.lastAyah + 1 == ayah.ayahNumber
            ) {

                ranges[ranges.lastIndex] =
                    previous.copy(
                        lastAyah = ayah.ayahNumber
                    )

            } else {

                ranges.add(
                    SurahAyahRange(
                        surahId = ayah.surahId,
                        firstAyah = ayah.ayahNumber,
                        lastAyah = ayah.ayahNumber
                    )
                )
            }
        }

        return ranges
    }
}