package lat.palm.hifzmate.domain.model

/**
 * Satu potongan materi untuk satu sesi.
 *
 * [estimatedPages] adalah perkiraan beban dalam halaman Mushaf (mis. 0,8 atau 1,3),
 * dihitung dari porsi kata sesi pada tiap halaman. Bernilai 0,0 bila halaman
 * ayat tidak diketahui.
 */
data class Segment(
    val firstId: Int,
    val lastId: Int,
    val weight: Double,
    val estimatedPages: Double = 0.0
)
