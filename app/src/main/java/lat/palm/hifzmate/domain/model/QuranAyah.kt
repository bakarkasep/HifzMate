package lat.palm.hifzmate.domain.model

data class QuranAyah(
    val id: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val textUthmani: String,
    val wordCount: Int,
    val juz: Int,
    val page: Int
)

fun QuranAyah.toVerse(): Verse {
    return Verse(
        id = id,
        weight = wordCount.toDouble(),
        page = page
    )
}