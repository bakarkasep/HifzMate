
package lat.palm.hifzmate.domain.model

data class Verse(
    val id: Int,
    val weight: Int
) {
    init {
        require(weight > 0) {
            "Bobot ayat harus positif. ID ayat: $id"
        }
    }
}
