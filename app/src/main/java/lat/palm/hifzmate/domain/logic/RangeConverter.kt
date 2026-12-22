package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.RangeResult
import lat.palm.hifzmate.domain.repository.QuranReader

class RangeConverter(
    private val quranReader: QuranReader
) {

    // Konversi berdasarkan juz
    suspend fun fromJuz(
        startJuz: Int,
        endJuz: Int
    ): RangeResult {

        if (
            startJuz !in 1..30 ||
            endJuz !in 1..30 ||
            startJuz > endJuz
        ) {
            return RangeResult.Invalid(
                "Rentang juz tidak valid"
            )
        }

        val startId = quranReader
            .getFirstAyahIdOfJuz(startJuz)

        val endId = quranReader
            .getLastAyahIdOfJuz(endJuz)

        return validateRange(startId, endId)
    }

    // Konversi berdasarkan halaman
    suspend fun fromPage(
        startPage: Int,
        endPage: Int
    ): RangeResult {

        if (
            startPage !in 1..604 ||
            endPage !in 1..604 ||
            startPage > endPage
        ) {
            return RangeResult.Invalid(
                "Rentang halaman tidak valid"
            )
        }

        val startId = quranReader
            .getFirstAyahIdFromPage(startPage)

        val endId = quranReader
            .getLastAyahIdUpToPage(endPage)

        return validateRange(startId, endId)
    }

    // Konversi berdasarkan surah dan ayat
    suspend fun fromAyah(
        startSurahId: Int,
        startAyahNumber: Int,
        endSurahId: Int,
        endAyahNumber: Int
    ): RangeResult {

        if (
            startSurahId !in 1..114 ||
            endSurahId !in 1..114 ||
            startAyahNumber < 1 ||
            endAyahNumber < 1
        ) {
            return RangeResult.Invalid(
                "Surah atau nomor ayat tidak valid"
            )
        }

        val startId = quranReader.findAyahId(
            startSurahId,
            startAyahNumber
        )

        val endId = quranReader.findAyahId(
            endSurahId,
            endAyahNumber
        )

        return validateRange(startId, endId)
    }

    // Validasi hasil konversi
    private fun validateRange(
        startId: Int?,
        endId: Int?
    ): RangeResult {

        if (startId == null || endId == null) {

            return RangeResult.Invalid(
                "Ayat tidak ditemukan"
            )
        }

        if (startId > endId) {

            return RangeResult.Invalid(
                "Ayat awal melebihi ayat akhir"
            )
        }

        return RangeResult.Valid(
            startId = startId,
            endId = endId
        )
    }
}