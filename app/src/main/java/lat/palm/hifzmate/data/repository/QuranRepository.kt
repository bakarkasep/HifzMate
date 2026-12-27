
package lat.palm.hifzmate.data.repository

import lat.palm.hifzmate.data.dao.QuranDao
import lat.palm.hifzmate.data.entity.QuranAyahEntity
import lat.palm.hifzmate.data.entity.QuranSurahEntity

class QuranRepository(
    private val quranDao: QuranDao
) {

    suspend fun getAllSurahs(): List<QuranSurahEntity> {
        return quranDao.getAllSurahs()
    }

    suspend fun getSurahById(surahId: Int): QuranSurahEntity? {
        return quranDao.getSurahById(surahId)
    }

    suspend fun getAyahsBySurah(
        surahId: Int
    ): List<QuranAyahEntity> {
        return quranDao.getAyahsBySurah(surahId)
    }

    suspend fun getAyah(
        surahId: Int,
        ayahNumber: Int
    ): QuranAyahEntity? {
        return quranDao.getAyah(surahId, ayahNumber)
    }

    suspend fun getAyahById(id: Int): QuranAyahEntity? {
        return quranDao.getAyahById(id)
    }

    suspend fun getAyahsInRange(
        startId: Int,
        endId: Int
    ): List<QuranAyahEntity> {
        if (startId > endId) return emptyList()
        return quranDao.getAyahsInRange(startId, endId)
    }

    suspend fun getAyahsByJuz(
        juz: Int
    ): List<QuranAyahEntity> {
        return quranDao.getAyahsByJuz(juz)
    }

    suspend fun getAyahsByPage(
        page: Int
    ): List<QuranAyahEntity> {
        return quranDao.getAyahsByPage(page)
    }

    suspend fun getFirstAyahIdOfJuz(juz: Int): Int? {
        return quranDao.getFirstAyahIdOfJuz(juz)
    }

    suspend fun getLastAyahIdOfJuz(juz: Int): Int? {
        return quranDao.getLastAyahIdOfJuz(juz)
    }

    suspend fun getFirstAyahIdFromPage(page: Int): Int? {
        return quranDao.getFirstAyahIdFromPage(page)
    }

    suspend fun getLastAyahIdUpToPage(page: Int): Int? {
        return quranDao.getLastAyahIdUpToPage(page)
    }

    suspend fun getPageWordTotals(
        pages: Collection<Int>
    ): Map<Int, Int> {
        if (pages.isEmpty()) return emptyMap()
        return pages.distinct().chunked(500).flatMap {
            quranDao.getPageWordTotals(it)
        }.associate { it.page to it.total }
    }
}
