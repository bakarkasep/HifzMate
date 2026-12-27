package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.PrayerCorrections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Membandingkan hitungan aplikasi dengan jadwal yang dipublikasikan:
 *  - Kemenag (Bimas Islam) Kota Bandung, April 2024.
 *  - Lembaga Falakiyah PBNU (NU Online) Jakarta dan Bandung, 22 September 2021.
 * Nilai tabel dibulatkan ke menit, jadi toleransi sengaja 2 menit.
 */
class PrayerTimeAccuracyTest {

    private val calculator = AstronomicalPrayerTimeCalculator()
    private val zone = ZoneId.of("Asia/Jakarta")

    private val bandung = GeoLocation(-6.9175, 107.6191, zone, "Bandung")
    private val jakarta = GeoLocation(-6.2088, 106.8456, zone, "Jakarta")

    private fun minutes(i: Instant): Double {
        val t = i.atZone(zone)
        return t.hour * 60 + t.minute + t.second / 60.0
    }

    private fun hm(s: String): Int {
        val (h, m) = s.split(":")
        return h.toInt() * 60 + m.toInt()
    }

    // tanggal, subuh, dzuhur, maghrib, isya (Kemenag Bandung, April 2024)
    private val kemenagBandung = listOf(
        listOf("2024-04-01", "04:37", "11:57", "18:02", "19:06"),
        listOf("2024-04-10", "04:36", "11:54", "17:57", "19:02"),
        listOf("2024-04-20", "04:35", "11:52", "17:53", "18:59"),
        listOf("2024-04-30", "04:34", "11:50", "17:50", "18:57")
    )

    @Test
    fun fajrAndIshaMatchKemenagBandungWithinTwoMinutes() {
        for (row in kemenagBandung) {
            val t = calculator.calculate(LocalDate.parse(row[0]), bandung, PrayerMethods.KEMENAG)
            assertEquals("subuh ${row[0]}", hm(row[1]).toDouble(), minutes(t.fajr), 2.0)
            assertEquals("isya ${row[0]}", hm(row[4]).toDouble(), minutes(t.isha), 2.0)
        }
    }

    @Test
    fun dhuhrMatchesKemenagBandungWithinTwoMinutes() {
        for (row in kemenagBandung) {
            val t = calculator.calculate(LocalDate.parse(row[0]), bandung, PrayerMethods.KEMENAG)
            assertEquals("dzuhur ${row[0]}", hm(row[2]).toDouble(), minutes(t.dhuhr), 2.0)
        }
    }

    /** Tanpa koreksi, Maghrib Bandung lebih awal sekitar 5 menit dari tabel Kemenag (dataran tinggi). */
    @Test
    fun maghribBandungIsEarlyWithoutCorrectionAndCloseWithPlusFour() {
        val corrected = PrayerCorrections(maghrib = 4).applyTo(PrayerMethods.KEMENAG)
        for (row in kemenagBandung) {
            val date = LocalDate.parse(row[0])
            val raw = calculator.calculate(date, bandung, PrayerMethods.KEMENAG).maghrib!!
            val fixed = calculator.calculate(date, bandung, corrected).maghrib!!
            val ref = hm(row[3]).toDouble()
            assertTrue("mentah lebih awal >3 menit ${row[0]}", ref - minutes(raw) > 3.0)
            assertEquals("maghrib +4 ${row[0]}", ref, minutes(fixed), 2.0)
        }
    }

    @Test
    fun pbnuJakartaAndBandung2021MatchWithinTwoMinutes() {
        val date = LocalDate.of(2021, 9, 22)
        val j = calculator.calculate(date, jakarta, PrayerMethods.KEMENAG)
        assertEquals(hm("04:27").toDouble(), minutes(j.fajr), 2.0)
        assertEquals(hm("11:47").toDouble(), minutes(j.dhuhr), 2.0)
        assertEquals(hm("17:51").toDouble(), minutes(j.maghrib!!), 2.0)
        assertEquals(hm("18:59").toDouble(), minutes(j.isha), 2.0)
        val b = calculator.calculate(date, bandung, PrayerMethods.KEMENAG)
        assertEquals(hm("04:24").toDouble(), minutes(b.fajr), 2.0)
        assertEquals(hm("11:44").toDouble(), minutes(b.dhuhr), 2.0)
        assertEquals(hm("17:47").toDouble(), minutes(b.maghrib!!), 2.0)
        assertEquals(hm("18:56").toDouble(), minutes(b.isha), 2.0)
    }

    @Test
    fun correctionShiftsOnlyThatPrayerByExactMinutes() {
        val date = LocalDate.of(2026, 12, 15)
        val base = calculator.calculate(date, bandung, PrayerMethods.KEMENAG)
        val shifted = calculator.calculate(
            date, bandung,
            PrayerCorrections(fajr = -3, maghrib = 5).applyTo(PrayerMethods.KEMENAG)
        )
        assertEquals(-180.0, (shifted.fajr.epochSecond - base.fajr.epochSecond).toDouble(), 1.0)
        assertEquals(300.0, (shifted.maghrib!!.epochSecond - base.maghrib!!.epochSecond).toDouble(), 1.0)
        assertEquals(base.dhuhr, shifted.dhuhr)
        assertEquals(base.isha, shifted.isha)
    }

    @Test
    fun correctionsAreClampedToThirtyMinutes() {
        val c = PrayerCorrections(fajr = 99, maghrib = -99).clamped()
        assertEquals(30, c.fajr)
        assertEquals(-30, c.maghrib)
    }
}
