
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
}
