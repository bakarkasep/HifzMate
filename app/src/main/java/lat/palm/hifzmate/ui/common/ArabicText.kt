package lat.palm.hifzmate.ui.common

import lat.palm.hifzmate.domain.model.QuranAyah

/** Format tampilan teks Al-Qur'an. Teks di database tidak diubah; hanya tampilan. */
object ArabicText {

    /** 12 -> "١٢" (angka Arab-Indic). */
    fun arabicIndic(number: Int): String =
        number.toString().map { ('\u0660' + (it - '0')) }.joinToString("")

    /** Tanda akhir ayat U+06DD diikuti nomor tanpa spasi, sehingga font menggambar nomor di dalam lingkaran. */
    fun endOfAyah(number: Int): String = "\u06DD" + arabicIndic(number)

    /** Gabungan ayat: "teks ۝١ teks ۝٢ ...". */
    fun format(ayahs: List<QuranAyah>): String =
        ayahs.joinToString(" ") { it.textUthmani + " " + endOfAyah(it.ayahNumber) }
}
