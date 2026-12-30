package lat.palm.hifzmate.domain.model

import java.time.Instant

data class PrayerTimes(
    val fajr: Instant,
    val dhuhr: Instant,
    val isha: Instant,
    // Null hanya untuk perhitung lama/uji yang belum mengisi Maghrib.
    val maghrib: Instant? = null,
    // Ashar (Syafi'i, bayangan 1x). Null untuk perhitung lama atau lintang ekstrem.
    val asr: Instant? = null
)