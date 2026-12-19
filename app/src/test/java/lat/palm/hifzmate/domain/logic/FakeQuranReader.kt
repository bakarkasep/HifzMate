package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.QuranAyah
import lat.palm.hifzmate.domain.repository.QuranReader

class FakeQuranReader : QuranReader {

    private val ayahs = listOf(
        QuranAyah(1, 1, 1, "", 4, 1, 1),
        QuranAyah(2, 1, 2, "", 4, 1, 1),
        QuranAyah(3, 1, 3, "", 2, 1, 1),
        QuranAyah(4, 1, 4, "", 3, 1, 1),
        QuranAyah(5, 1, 5, "", 4, 1, 1),
        QuranAyah(6, 1, 6, "", 3, 1, 1),
        QuranAyah(7, 1, 7, "", 9, 1, 1),
        QuranAyah(8, 2, 1, "", 1, 1, 2),
        QuranAyah(9, 2, 2, "", 5, 1, 2),
        QuranAyah(10, 2, 3, "", 8, 1, 2)
    )

    override suspend fun getAyahById(
        id: Int
    ): QuranAyah? {

        return ayahs.find { it.id == id }
    }

    override suspend fun getAyahsInRange(
        startId: Int,
        endId: Int
    ): List<QuranAyah> {

        return ayahs.filter {
            it.id in startId..endId
        }
    }

    override suspend fun findAyahId(
        surahId: Int,
        ayahNumber: Int
    ): Int? {

        return ayahs.find {
            it.surahId == surahId &&
                    it.ayahNumber == ayahNumber
        }?.id
    }

    override suspend fun getSurahAyahCount(
        surahId: Int
    ): Int? {

        return ayahs.count {
            it.surahId == surahId
        }.takeIf { it > 0 }
    }

    override suspend fun getFirstAyahIdOfJuz(
        juz: Int
    ): Int? {

        return ayahs
            .filter { it.juz == juz }
            .minOfOrNull { it.id }
    }

    override suspend fun getLastAyahIdOfJuz(
        juz: Int
    ): Int? {

        return ayahs
            .filter { it.juz == juz }
            .maxOfOrNull { it.id }
    }

    override suspend fun getFirstAyahIdFromPage(
        page: Int
    ): Int? {

        return ayahs
            .filter { it.page >= page }
            .minOfOrNull { it.id }
    }

    override suspend fun getLastAyahIdUpToPage(
        page: Int
    ): Int? {

        return ayahs
            .filter { it.page <= page }
            .maxOfOrNull { it.id }
    }

    override suspend fun ayahExists(
        id: Int
    ): Boolean {

        return ayahs.any { it.id == id }
    }
}