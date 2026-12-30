package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.EndRule
import lat.palm.hifzmate.domain.model.PrayerKey
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.ScheduleKind
import lat.palm.hifzmate.domain.model.ScheduleSource
import java.util.Locale

/**
 * Pembuat jadwal awal untuk form Target baru. Hasilnya dikirim lewat
 * `GoalPlanRequest.schedules` (id dan goalId diisi saat disimpan).
 */
object TargetSchedules {

    /** Jendela Maghrib: mulai tepat waktu Maghrib, selama 90 menit. */
    const val MAGHRIB_WINDOW_MINUTES = 90

    /** Jendela jam bebas: satu durasi tetap untuk semua jam. */
    const val FREE_HOUR_WINDOW_MINUTES = 60

    fun subuh(): ReminderSchedule = base(
        label = "Subuh",
        kind = ScheduleKind.PRAYER_BASED,
        prayerKey = PrayerKey.FAJR,
        timeOfDayMinutes = null,
        endRule = EndRule.UNTIL_DHUHR,
        endMinutes = null
    )

    fun maghrib(): ReminderSchedule = base(
        label = "Maghrib",
        kind = ScheduleKind.PRAYER_BASED,
        prayerKey = PrayerKey.MAGHRIB,
        timeOfDayMinutes = null,
        endRule = EndRule.FIXED_MINUTES,
        endMinutes = MAGHRIB_WINDOW_MINUTES
    )

    /** Jendela Dzuhur, Ashar, dan Isya: mulai tepat waktu salat, selama 90 menit. */
    const val PRAYER_WINDOW_MINUTES = 90

    fun dzuhur(): ReminderSchedule = fixedPrayer("Dzuhur", PrayerKey.DHUHR)

    fun ashar(): ReminderSchedule = fixedPrayer("Ashar", PrayerKey.ASR)

    fun isya(): ReminderSchedule = fixedPrayer("Isya", PrayerKey.ISHA)

    /** Jadwal untuk satu waktu salat; urutan tampil mengikuti urutan hari. */
    fun forPrayer(key: PrayerKey): ReminderSchedule = when (key) {
        PrayerKey.FAJR -> subuh()
        PrayerKey.DHUHR -> dzuhur()
        PrayerKey.ASR -> ashar()
        PrayerKey.MAGHRIB -> maghrib()
        PrayerKey.ISHA -> isya()
    }

    /** Urutan waktu salat dalam sehari. */
    val PRAYER_ORDER: List<PrayerKey> = listOf(
        PrayerKey.FAJR, PrayerKey.DHUHR, PrayerKey.ASR, PrayerKey.MAGHRIB, PrayerKey.ISHA
    )

    private fun fixedPrayer(label: String, key: PrayerKey): ReminderSchedule = base(
        label = label,
        kind = ScheduleKind.PRAYER_BASED,
        prayerKey = key,
        timeOfDayMinutes = null,
        endRule = EndRule.FIXED_MINUTES,
        endMinutes = PRAYER_WINDOW_MINUTES
    )

    /** Jam bebas setiap hari pada [minutesOfDay] (0..1439); tidak butuh lokasi. */
    fun freeHour(minutesOfDay: Int): ReminderSchedule = base(
        label = String.format(
            Locale.ROOT, "Jam %02d:%02d", minutesOfDay / 60, minutesOfDay % 60
        ),
        kind = ScheduleKind.CUSTOM_TIME,
        prayerKey = null,
        timeOfDayMinutes = minutesOfDay,
        endRule = EndRule.FIXED_MINUTES,
        endMinutes = FREE_HOUR_WINDOW_MINUTES
    )

    /** True bila ada jadwal aktif yang butuh lokasi (berbasis waktu salat). */
    fun needsLocation(schedules: List<ReminderSchedule>): Boolean =
        schedules.any {
            it.isEnabled &&
                    it.deletedAt == null &&
                    it.kind == ScheduleKind.PRAYER_BASED
        }

    private fun base(
        label: String,
        kind: ScheduleKind,
        prayerKey: PrayerKey?,
        timeOfDayMinutes: Int?,
        endRule: EndRule,
        endMinutes: Int?
    ) = ReminderSchedule(
        id = 0L,
        goalId = 0L,
        label = label,
        kind = kind,
        prayerKey = prayerKey,
        offsetMinutes = 0,
        timeOfDayMinutes = timeOfDayMinutes,
        endRule = endRule,
        endMinutes = endMinutes,
        isEnabled = true,
        source = ScheduleSource.USER,
        deletedAt = null
    )
}
