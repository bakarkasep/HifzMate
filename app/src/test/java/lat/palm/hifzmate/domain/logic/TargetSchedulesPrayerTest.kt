package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.EndRule
import lat.palm.hifzmate.domain.model.PrayerKey
import lat.palm.hifzmate.domain.model.ScheduleKind
import org.junit.Assert.assertEquals
import org.junit.Test

class TargetSchedulesPrayerTest {
    @Test
    fun setiapWaktuSalatPunyaJadwalDenganKunciYangSama() {
        for (key in PrayerKey.values()) {
            val s = TargetSchedules.forPrayer(key)
            assertEquals(ScheduleKind.PRAYER_BASED, s.kind)
            assertEquals(key, s.prayerKey)
        }
    }

    @Test
    fun urutanHariLengkapLimaWaktu() {
        assertEquals(
            listOf(PrayerKey.FAJR, PrayerKey.DHUHR, PrayerKey.ASR, PrayerKey.MAGHRIB, PrayerKey.ISHA),
            TargetSchedules.PRAYER_ORDER
        )
    }

    @Test
    fun dzuhurAsharIsyaMemakaiJendela90Menit() {
        for (s in listOf(TargetSchedules.dzuhur(), TargetSchedules.ashar(), TargetSchedules.isya())) {
            assertEquals(EndRule.FIXED_MINUTES, s.endRule)
            assertEquals(TargetSchedules.PRAYER_WINDOW_MINUTES, s.endMinutes)
        }
    }

    @Test
    fun subuhTetapSampaiDzuhur() {
        assertEquals(EndRule.UNTIL_DHUHR, TargetSchedules.subuh().endRule)
    }
}
