package lat.palm.hifzmate.domain.usecase

import lat.palm.hifzmate.domain.logic.*
import lat.palm.hifzmate.domain.model.*
import lat.palm.hifzmate.domain.repository.*
import java.time.ZoneId

class CalculatePlanUseCase(
    private val quranReader: QuranReader,
    private val settingsRepository: UserSettingsRepository,
    private val slotBuilder: SlotBuilder,
    private val clock: Clock,
    private val getMasteredIds:
    suspend (Long, Int, Int) -> Set<Int>,
    private val durationRange: IntRange? = null,
    private val methodResolver: (String) -> MethodParams? = {
            key -> PrayerMethods.KEMENAG.takeIf {
        it.key == key
    }
    }
) {

    suspend operator fun invoke(
        request: GoalPlanRequest
    ): GoalPlanResult {

        // 1. Validasi tenggat (tenggat hari ini diperbolehkan)
        if (request.deadlineDate.isBefore(request.startDate)) {
            return GoalPlanResult.Rejected(
                CreateGoalError.INVALID_DEADLINE
            )
        }

        // 2. Validasi kapasitas
        if (
            request.capacityPerSession != null &&
            (!request.capacityPerSession.isFinite() ||
                        request.capacityPerSession <= 0.0)
        ) {
            return GoalPlanResult.InvalidCapacity
        }

        // 3. Ambil pengaturan pengguna
        val settings = settingsRepository.get()

        // Lokasi dan metode salat hanya wajib bila ada jadwal berbasis waktu salat.
        val needsLocation = TargetSchedules.needsLocation(
            request.schedules ?: defaultSchedules()
        )

        val location = settings.location

        if (needsLocation && location == null) {
            return GoalPlanResult.Rejected(
                CreateGoalError.LOCATION_REQUIRED
            )
        }

        val method: MethodParams? = if (needsLocation) {
            methodResolver(
                settings.prayerMethodKey
            ) ?: return GoalPlanResult.UnsupportedPrayerMethod(
                settings.prayerMethodKey
            )
        } else {
            null
        }

        val zone = location?.zoneId ?: ZoneId.systemDefault()

        // 4. Validasi rentang ayat
        val range = request.range as? RangeResult.Valid
            ?: return GoalPlanResult.Rejected(
                CreateGoalError.INVALID_RANGE
            )

        if (range.startId > range.endId) {
            return GoalPlanResult.Rejected(
                CreateGoalError.INVALID_RANGE
            )
        }

        if (
            !quranReader.ayahExists(range.startId) ||
            !quranReader.ayahExists(range.endId)
        ) {
            return GoalPlanResult.Rejected(
                CreateGoalError.AYAH_NOT_FOUND
            )
        }

        // 5. Ambil ayat dari database Quran
        val ayahs = quranReader.getAyahsInRange(
            range.startId,
            range.endId
        ).sortedBy { it.id }

        val expectedCount =
            range.endId.toLong() - range.startId + 1

        if (
            ayahs.size.toLong() != expectedCount ||
            ayahs.withIndex().any { (index, ayah) ->
                ayah.id.toLong() !=
                        range.startId.toLong() + index
            }
        ) {
            return GoalPlanResult.Rejected(
                CreateGoalError.AYAH_NOT_FOUND
            )
        }

        // 6. Keluarkan ayat yang sudah MASTERED
        val masteredIds = getMasteredIds(
            request.userId,
            range.startId,
            range.endId
        )

        val skippedIds = ayahs
            .filter { it.id in masteredIds }
            .map { it.id }

        val remaining = ayahs
            .filter { it.id !in masteredIds }
            .map { it.toVerse() }

        if (remaining.isEmpty()) {
            return GoalPlanResult.Rejected(
                code = CreateGoalError.NOTHING_TO_MEMORIZE,
                skippedAyahIds = skippedIds
            )
        }

        // 7. Siapkan jadwal pratinjau
        val schedules = (
                request.schedules ?: defaultSchedules()
                ).filter {
                it.deletedAt == null
            }.mapIndexed { index, schedule ->

                schedule.copy(
                    id = -(index + 1).toLong(),
                    goalId = 0L
                )
            }

        // 8. Validasi seluruh jadwal
        for ((index, schedule) in schedules.withIndex()) {

            when (
                val validation = ScheduleValidator.validate(
                    candidate = schedule,
                    existingSchedules = schedules.take(index),
                    durationRange = durationRange
                )
            ) {

                is Outcome.Failure -> {
                    return GoalPlanResult.ScheduleRejected(
                        validation.code
                    )
                }

                Outcome.Success -> Unit
            }
        }

        val activeScheduleCount = schedules.count {
            it.isEnabled
        }

        // 9. Tentukan waktu acuan
        val now = clock.now()

        val t = referenceTime(
            now,
            request.startDate,
            zone
        )

        val firstDate = maxOf(
            request.startDate,
            t.atZone(zone).toLocalDate()
        )

        // 10. Bangun slot sesi
        val slots = slotBuilder.build(
            schedules = schedules,
            existing = emptyMap(),
            startDate = firstDate,
            deadline = request.deadlineDate,
            location = location,
            method = method,
            zone = zone
        )

        // 11. Hitung rencana hafalan
        val pageWordTotals = quranReader.getPageWordTotals(
            ayahs.map { it.page }.toSet()
        )

        val plan = planSessions(
            remaining = remaining,
            slots = slots,
            activeScheduleCount = activeScheduleCount,
            t = t,
            capacity = request.capacityPerSession,
            pageWordTotals = pageWordTotals
        )

        // 12. Kembalikan hasil
        return when (plan) {

            Plan.Completed -> {
                GoalPlanResult.Rejected(
                    CreateGoalError.NOTHING_TO_MEMORIZE,
                    skippedIds
                )
            }

            Plan.NoActiveSchedule -> {
                GoalPlanResult.Rejected(
                    CreateGoalError.NO_ACTIVE_SCHEDULE
                )
            }

            Plan.NoTimeLeft -> {
                GoalPlanResult.Rejected(
                    CreateGoalError.NO_TIME_LEFT
                )
            }

            is Plan.Scheduled -> {
                GoalPlanResult.Ready(
                    range = range,
                    ayahs = ayahs,
                    remaining = remaining,
                    skippedAyahIds = skippedIds,
                    schedules = schedules,
                    availableSlotCount =
                        availableSlots(slots, t).size,
                    plan = plan,
                    calculatedAt = now
                )
            }
        }
    }

    private fun defaultSchedules(): List<ReminderSchedule> {

        val subuh = ReminderSchedule(
            id = 0L,
            goalId = 0L,
            label = "Subuh",
            kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR,
            offsetMinutes = 0,
            timeOfDayMinutes = null,
            endRule = EndRule.UNTIL_DHUHR,
            endMinutes = null,
            isEnabled = true,
            source = ScheduleSource.DEFAULT,
            deletedAt = null
        )

        val isya = subuh.copy(
            label = "Isya",
            prayerKey = PrayerKey.ISHA,
            endRule = EndRule.END_OF_DAY
        )

        return listOf(subuh, isya)
    }
}