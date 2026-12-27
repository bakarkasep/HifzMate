package lat.palm.hifzmate.domain.model

/**
 * Satu ayat sebagai bahan perencanaan.
 *
 * [page] adalah nomor halaman Mushaf. Nilai 0 berarti halaman tidak diketahui;
 * pemecah sesi lalu tidak menyesuaikan batas sesi dengan halaman.
 */
data class Verse(
    val id: Int,
    val weight: Double,
    val page: Int = 0
) {
    init {
        require(weight.isFinite() && weight > 0.0) {
            "Bobot ayat harus positif. ID ayat: $id"
        }
        require(page >= 0) {
            "Nomor halaman tidak boleh negatif. ID ayat: $id"
        }
    }
}
