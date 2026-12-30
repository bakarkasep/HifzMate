package lat.palm.hifzmate.domain.model

/**
 * Berkas Tanzil menaruh basmalah (4 kata) di awal teks ayat 1 pada semua surah kecuali
 * Al-Fatihah (1) dan At-Taubah (9). Basmalah itu bukan bagian ayat 1 surah tersebut, jadi
 * dipotong saat dibaca. Teks di database TIDAK diubah (ketentuan Tanzil: teks tidak boleh diubah).
 */
object Basmalah {
    const val WORD_COUNT = 4

    /** True bila teks ayat ini di database diawali basmalah tambahan. */
    fun isPrefixed(surahId: Int, ayahNumber: Int): Boolean =
        ayahNumber == 1 && surahId != 1 && surahId != 9

    /**
     * Membuang 4 kata pertama bila kata pertamanya "بسم" (tanpa harakat). Ejaan Tanzil berbeda
     * di beberapa surah (mis. At-Tin dan Al-Qadr memakai syiddah), jadi dicocokkan per kata,
     * bukan per string utuh. Teks yang tidak cocok dikembalikan apa adanya.
     */
    fun strip(text: String): String {
        val tokens = text.trim().split(' ').filter { it.isNotEmpty() }
        if (tokens.size <= WORD_COUNT) return text
        val first = tokens[0].filter { it.code !in 0x064B..0x065F && it.code != 0x0670 }
        if (first != "\u0628\u0633\u0645") return text
        return tokens.drop(WORD_COUNT).joinToString(" ")
    }
}
