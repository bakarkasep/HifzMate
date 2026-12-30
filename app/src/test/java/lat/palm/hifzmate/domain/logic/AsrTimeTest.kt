package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.PrayerCorrections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/**
 * Uji kewajaran Ashar (Syafi'i). Belum dibandingkan dengan tabel Ashar terbitan resmi;
 * hanya memeriksa urutan dan rentang jam yang masuk akal.
 */
class AsrTimeTest {
    private val calculator = AstronomicalPrayerTimeCalculator()
    private val zone = ZoneId.of("Asia/Jakarta")
    private val bandung = GeoLocation(-6.9175, 107.6191, zone, "Bandung")

    @Test
    fun asharAdaDanBerurutanAntaraDzuhurDanMaghrib() {
        val t = calculator.calculate(LocalDate.of(2024, 4, 10), bandung, PrayerMethods.KEMENAG)
        val asr = t.asr
        assertNotNull(asr)
        val gapDhuhr = Duration.between(t.dhuhr, asr).toMinutes()
        val gapMaghrib = Duration.between(asr, t.maghrib).toMinutes()
        assertTrue("Dzuhur ke Ashar $gapDhuhr menit", gapDhuhr in 150..220)
        assertTrue("Ashar ke Maghrib $gapMaghrib menit", gapMaghrib in 145..190)
    }

    @Test
    fun koreksiAsharMenggeserWaktuSesuaiMenit() {
        val base = calculator.calculate(LocalDate.of(2024, 4, 10), bandung, PrayerMethods.KEMENAG)
        val shifted = calculator.calculate(
            LocalDate.of(2024, 4, 10), bandung,
            PrayerCorrections(asr = 3).applyTo(PrayerMethods.KEMENAG)
        )
        assertEquals(3, Duration.between(base.asr, shifted.asr).toMinutes())
    }
}
