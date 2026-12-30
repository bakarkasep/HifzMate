package lat.palm.hifzmate.domain.model

/**
 * Koreksi menit pilihan pengguna per salat, untuk menyamakan hitungan aplikasi dengan jadwal
 * setempat (mis. Maghrib +4 di dataran tinggi). Nol berarti memakai hitungan murni.
 */
data class PrayerCorrections(
    val fajr: Int = 0,
    val dhuhr: Int = 0,
    val maghrib: Int = 0,
    val isha: Int = 0,
    val asr: Int = 0
) {

    fun applyTo(method: MethodParams): MethodParams = method.copy(
        fajrCorrectionMinutes = fajr,
        dhuhrCorrectionMinutes = dhuhr,
        maghribCorrectionMinutes = maghrib,
        ishaCorrectionMinutes = isha,
        asrCorrectionMinutes = asr
    )

    /** Membatasi tiap nilai ke rentang [-MAX_MINUTES, MAX_MINUTES]. */
    fun clamped(): PrayerCorrections = PrayerCorrections(
        fajr = fajr.coerceIn(-MAX_MINUTES, MAX_MINUTES),
        dhuhr = dhuhr.coerceIn(-MAX_MINUTES, MAX_MINUTES),
        maghrib = maghrib.coerceIn(-MAX_MINUTES, MAX_MINUTES),
        isha = isha.coerceIn(-MAX_MINUTES, MAX_MINUTES),
        asr = asr.coerceIn(-MAX_MINUTES, MAX_MINUTES)
    )

    companion object {
        const val MAX_MINUTES = 30
    }
}
