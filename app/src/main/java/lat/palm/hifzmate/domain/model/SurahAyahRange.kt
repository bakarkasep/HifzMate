package lat.palm.hifzmate.domain.model

data class SurahAyahRange(
    val surahId: Int,
    val firstAyah: Int,
    val lastAyah: Int
) {
    val ayahCount: Int
        get() = lastAyah - firstAyah + 1
}