
package lat.palm.hifzmate.data.dao

import androidx.room.Dao
import androidx.room.Query
import lat.palm.hifzmate.data.entity.QuranAyahEntity
import lat.palm.hifzmate.data.entity.QuranSurahEntity

@Dao
interface QuranDao {

    @Query("SELECT * FROM quran_surah ORDER BY id ASC")
    suspend fun getAllSurahs(): List<QuranSurahEntity>

    @Query("SELECT * FROM quran_surah WHERE id = :surahId")
    suspend fun getSurahById(surahId: Int): QuranSurahEntity?

    @Query("""
        SELECT * FROM quran_ayah
        WHERE surah_id = :surahId
        ORDER BY ayah_number ASC
    """)
    suspend fun getAyahsBySurah(surahId: Int): List<QuranAyahEntity>

    @Query("""
        SELECT * FROM quran_ayah
        WHERE surah_id = :surahId
        AND ayah_number = :ayahNumber
    """)
    suspend fun getAyah(
        surahId: Int,
        ayahNumber: Int
    ): QuranAyahEntity?

    @Query("""
        SELECT * FROM quran_ayah
        WHERE id = :id
        LIMIT 1
    """)
    suspend fun getAyahById(id: Int): QuranAyahEntity?

    @Query("""
        SELECT * FROM quran_ayah
        WHERE id BETWEEN :startId AND :endId
        ORDER BY id ASC
    """)
    suspend fun getAyahsInRange(
        startId: Int,
        endId: Int
    ): List<QuranAyahEntity>

    @Query("""
        SELECT * FROM quran_ayah
        WHERE juz = :juz
        ORDER BY id ASC
    """)
    suspend fun getAyahsByJuz(juz: Int): List<QuranAyahEntity>

    @Query("""
        SELECT * FROM quran_ayah
        WHERE page = :page
        ORDER BY id ASC
    """)
    suspend fun getAyahsByPage(page: Int): List<QuranAyahEntity>

    @Query("""
        SELECT id FROM quran_ayah
        WHERE juz = :juz
        ORDER BY id ASC
        LIMIT 1
    """)
    suspend fun getFirstAyahIdOfJuz(juz: Int): Int?

    @Query("""
        SELECT id FROM quran_ayah
        WHERE juz = :juz
        ORDER BY id DESC
        LIMIT 1
    """)
    suspend fun getLastAyahIdOfJuz(juz: Int): Int?

    @Query("""
        SELECT id FROM quran_ayah
        WHERE page = :page
        ORDER BY id ASC
        LIMIT 1
    """)
    suspend fun getFirstAyahIdFromPage(page: Int): Int?

    @Query("""
        SELECT page AS page,
               SUM(word_count)
                 - 4 * SUM(CASE WHEN ayah_number = 1 AND surah_id NOT IN (1, 9) THEN 1 ELSE 0 END) AS total
        FROM quran_ayah
        WHERE page IN (:pages)
        GROUP BY page
    """)
    suspend fun getPageWordTotals(pages: List<Int>): List<PageWordTotal>

    @Query("""
        SELECT id FROM quran_ayah
        WHERE page <= :page
        ORDER BY id DESC
        LIMIT 1
    """)
    suspend fun getLastAyahIdUpToPage(page: Int): Int?
}


/** Hasil agregasi total kata per halaman. */
data class PageWordTotal(
    val page: Int,
    val total: Int
)
