
package lat.palm.hifzmate.domain.model

data class Verse(
    val id: Int,
    val weight: Double
) {
    init {
        require(weight.isFinite() && weight > 0.0) {
            "Bobot ayat harus positif. ID ayat: $id"
        }
    }
}
