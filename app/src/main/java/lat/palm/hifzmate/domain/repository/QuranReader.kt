package lat.palm.hifzmate.domain.repository

import lat.palm.hifzmate.domain.model.QuranAyah

interface QuranReader {

    suspend fun getAyahById(id: Int): QuranAyah?

    suspend fun getAyahsInRange(
        startId: Int,
        endId: Int
    ): List<QuranAyah>

    suspend fun findAyahId(
        surahId: Int,
        ayahNumber: Int
    ): Int?

    suspend fun getSurahAyahCount(surahId: Int): Int?

    suspend fun getFirstAyahIdOfJuz(juz: Int): Int?

    suspend fun getLastAyahIdOfJuz(juz: Int): Int?

    suspend fun getFirstAyahIdFromPage(page: Int): Int?

    suspend fun getLastAyahIdUpToPage(page: Int): Int?

    suspend fun ayahExists(id: Int): Boolean

    /**
     * Total kata tiap halaman Mushaf (halaman utuh, bukan hanya rentang target).
     * Dipakai untuk memperkirakan beban sesi dalam halaman. Implementasi bawaan
     * mengembalikan peta kosong (perencana lalu memakai total dari rentang saja).
     */
    suspend fun getPageWordTotals(
        pages: Collection<Int>
    ): Map<Int, Int> = emptyMap()
}