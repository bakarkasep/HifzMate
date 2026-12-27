package lat.palm.hifzmate.data.repository

import lat.palm.hifzmate.data.entity.QuranAyahEntity
import lat.palm.hifzmate.domain.model.QuranAyah
import lat.palm.hifzmate.domain.repository.QuranReader

class QuranReaderImpl(
    private val quranRepository: QuranRepository
) : QuranReader {

    override suspend fun getAyahById(id: Int): QuranAyah? {
        return quranRepository.getAyahById(id)?.toDomain()
    }

    override suspend fun getAyahsInRange(
        startId: Int,
        endId: Int
    ): List<QuranAyah> {
        return quranRepository
            .getAyahsInRange(startId, endId)
            .map { it.toDomain() }
    }

    override suspend fun findAyahId(
        surahId: Int,
        ayahNumber: Int
    ): Int? {
        return quranRepository
            .getAyah(surahId, ayahNumber)
            ?.id
    }

    override suspend fun getSurahAyahCount(
        surahId: Int
    ): Int? {
        return quranRepository
            .getSurahById(surahId)
            ?.ayah_count
    }

    override suspend fun getFirstAyahIdOfJuz(juz: Int): Int? {
        return quranRepository.getFirstAyahIdOfJuz(juz)
    }

    override suspend fun getLastAyahIdOfJuz(juz: Int): Int? {
        return quranRepository.getLastAyahIdOfJuz(juz)
    }

    override suspend fun getFirstAyahIdFromPage(page: Int): Int? {
        return quranRepository.getFirstAyahIdFromPage(page)
    }

    override suspend fun getLastAyahIdUpToPage(page: Int): Int? {
        return quranRepository.getLastAyahIdUpToPage(page)
    }

    override suspend fun ayahExists(id: Int): Boolean {
        return quranRepository.getAyahById(id) != null
    }

    override suspend fun getPageWordTotals(
        pages: Collection<Int>
    ): Map<Int, Int> {
        return quranRepository.getPageWordTotals(pages)
    }

    private fun QuranAyahEntity.toDomain(): QuranAyah {
        return QuranAyah(
            id = id,
            surahId = surah_id,
            ayahNumber = ayah_number,
            textUthmani = text_uthmani,
            wordCount = word_count,
            juz = juz,
            page = page
        )
    }
}
