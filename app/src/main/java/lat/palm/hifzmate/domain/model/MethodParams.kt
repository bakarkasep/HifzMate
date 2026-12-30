package lat.palm.hifzmate.domain.model

data class MethodParams(
    val key: String,
    val fajrAngleDeg: Double,
    val ishaAngleDeg: Double,
    val ihtiyathMinutes: Int,
    /** Koreksi manual pengguna (menit, boleh negatif) per salat; 0 = tanpa koreksi. */
    val fajrCorrectionMinutes: Int = 0,
    val dhuhrCorrectionMinutes: Int = 0,
    val maghribCorrectionMinutes: Int = 0,
    val ishaCorrectionMinutes: Int = 0,
    val asrCorrectionMinutes: Int = 0
)