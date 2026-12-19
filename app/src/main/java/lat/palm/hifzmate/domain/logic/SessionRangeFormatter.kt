package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.QuranReader

class SessionRangeFormatter(
    private val quran: QuranReader
) {

    suspend fun toRanges(
        startAyahId: Int,
        endAyahId: Int
    ): List<SurahAyahRange> {

        require(startAyahId <= endAyahId) {
            "ID ayat awal tidak boleh melebihi ID ayat akhir"
        }

        val start = quran.getAyahById(startAyahId)
            ?: error("Ayat $startAyahId tidak ada")

        val end = quran.getAyahById(endAyahId)
            ?: error("Ayat $endAyahId tidak ada")

        if (start.surahId == end.surahId) {

            return listOf(
                SurahAyahRange(
                    surahId = start.surahId,
                    firstAyah = start.ayahNumber,
                    lastAyah = end.ayahNumber
                )
            )
        }

        val result = ArrayList<SurahAyahRange>()

        result += SurahAyahRange(
            surahId = start.surahId,
            firstAyah = start.ayahNumber,
            lastAyah = getSurahCount(start.surahId)
        )

        for (surahId in (start.surahId + 1) until end.surahId) {

            result += SurahAyahRange(
                surahId = surahId,
                firstAyah = 1,
                lastAyah = getSurahCount(surahId)
            )
        }

        result += SurahAyahRange(
            surahId = end.surahId,
            firstAyah = 1,
            lastAyah = end.ayahNumber
        )

        return result
    }

    private suspend fun getSurahCount(
        surahId: Int
    ): Int {

        return quran.getSurahAyahCount(surahId)
            ?: error("Jumlah ayat surah $surahId tidak ditemukan")
    }
}