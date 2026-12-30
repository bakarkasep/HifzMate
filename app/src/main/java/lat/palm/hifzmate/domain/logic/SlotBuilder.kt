package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.*

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SlotBuilder(
    private val prayer: PrayerTimeCalculator
) {

    fun build(
        schedules: List<ReminderSchedule>,
        existing: Map<Pair<LocalDate, Long>, ExistingSession>,
        startDate: LocalDate,
        deadline: LocalDate,
        location: GeoLocation?,
        method: MethodParams?,
        zone: ZoneId? = null
    ): List<SessionSlot> {

        // Tanpa lokasi (hanya jadwal jam bebas) zona waktu perangkat dipakai.
        val zone = zone ?: location?.zoneId ?: ZoneId.systemDefault()

        val slots = ArrayList<SessionSlot>()

        // Hanya menggunakan jadwal aktif
        val activeSchedules = schedules.filter {
            it.isEnabled && it.deletedAt == null
        }

        var d = startDate

        while (!d.isAfter(deadline)) {

            // Hitung waktu salat jika diperlukan
            val times = if (
                activeSchedules.any {
                    it.kind == ScheduleKind.PRAYER_BASED
                }
            ) {
                prayer.calculate(
                    d,
                    requireNotNull(location) {
                        "Lokasi wajib untuk jadwal berbasis waktu salat"
                    },
                    requireNotNull(method) {
                        "Metode waktu salat wajib untuk jadwal berbasis waktu salat"
                    }
                )
            } else {
                null
            }

            for (s in activeSchedules) {

                val ex = existing[d to s.id]

                val (start, end) = when (s.kind) {

                    ScheduleKind.PRAYER_BASED ->
                        prayerWindow(s, d, times!!, zone)

                    ScheduleKind.CUSTOM_TIME ->
                        customWindow(s, d, zone)
                }

                slots += SessionSlot(
                    date = d,
                    scheduleId = s.id,
                    scheduleLabel = s.label,
                    scheduledAt = ex?.scheduledAt ?: start,
                    windowEndAt = ex?.windowEndAt ?: end,
                    existing = ex
                )
            }

            d = d.plusDays(1)
        }

        return slots
    }

    private fun prayerWindow(
        s: ReminderSchedule,
        d: LocalDate,
        t: PrayerTimes,
        zone: ZoneId
    ): Pair<Instant, Instant> {

        val base = when (s.prayerKey) {

            PrayerKey.FAJR -> t.fajr

            PrayerKey.ISHA -> t.isha

            PrayerKey.MAGHRIB -> t.maghrib
                ?: error("Waktu Maghrib belum dihitung")

            PrayerKey.DHUHR -> t.dhuhr

            PrayerKey.ASR -> t.asr
                ?: error("Waktu Ashar belum dihitung")

            else -> error(
                "prayerKey wajib untuk PRAYER_BASED"
            )
        }

        val start = base.plusSeconds(
            s.offsetMinutes * 60L
        )

        val end = when (s.endRule) {

            EndRule.UNTIL_DHUHR ->
                t.dhuhr

            EndRule.END_OF_DAY ->
                endOfDay(d, zone)

            EndRule.FIXED_MINUTES ->
                start.plusSeconds(
                    (s.endMinutes
                        ?: error("endMinutes wajib")) * 60L
                )
        }

        return start to end
    }

    private fun customWindow(
        s: ReminderSchedule,
        d: LocalDate,
        zone: ZoneId
    ): Pair<Instant, Instant> {

        val minutes = s.timeOfDayMinutes
            ?: error("timeOfDayMinutes wajib")

        val duration = s.endMinutes
            ?: error("endMinutes wajib")

        require(minutes in 0..1439)
        require(duration > 0)

        val start = d
            .atTime(minutes / 60, minutes % 60)
            .atZone(zone)
            .toInstant()

        val raw = start.plusSeconds(
            duration * 60L
        )

        val end = minOf(
            raw,
            endOfDay(d, zone)
        )

        return start to end
    }

    private fun endOfDay(
        d: LocalDate,
        zone: ZoneId
    ): Instant {

        return d
            .atTime(23, 59)
            .atZone(zone)
            .toInstant()
    }
}