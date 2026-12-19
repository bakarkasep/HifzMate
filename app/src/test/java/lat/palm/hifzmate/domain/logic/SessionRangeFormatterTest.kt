package lat.palm.hifzmate.domain.logic

import kotlinx.coroutines.runBlocking

import lat.palm.hifzmate.domain.model.QuranAyah
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.QuranReader

import org.junit.Assert.*
import org.junit.Test

class SessionRangeFormatterTest {

    private val ayahs = listOf(
        QuranAyah(1, 1, 1, "", 5, 1, 1),
        QuranAyah(2, 1, 2, "", 5, 1, 1),
        QuranAyah(3, 1, 3, "", 5, 1, 1),
        QuranAyah(4, 2, 1, "", 5, 1, 2),
        QuranAyah(5, 2, 2, "", 5, 1, 2),
        QuranAyah(6, 2, 3, "", 5, 1, 2),
        QuranAyah(7, 2, 4, "", 5, 1, 2),
        QuranAyah(8, 3, 1, "", 5, 1, 3),
        QuranAyah(9, 3, 2, "", 5, 1, 3)
    )

    private val reader = object : QuranReader {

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

            return ayahs
                .filter { it.surahId == surahId }
                .takeIf { it.isNotEmpty() }
                ?.size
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

    private val formatter =
        SessionRangeFormatter(reader)

    @Test
    fun singleAyahProducesOneRange() {

        runBlocking {

            val result = formatter.toRanges(2, 2)

            assertEquals(
                listOf(SurahAyahRange(1, 2, 2)),
                result
            )

            assertEquals(1, result.first().ayahCount)
        }
    }

    @Test
    fun sameSurahProducesOneRange() {

        runBlocking {

            val result = formatter.toRanges(1, 3)

            assertEquals(
                listOf(SurahAyahRange(1, 1, 3)),
                result
            )
        }
    }

    @Test
    fun twoSurahsProduceTwoRanges() {

        runBlocking {

            val result = formatter.toRanges(2, 5)

            assertEquals(
                listOf(
                    SurahAyahRange(1, 2, 3),
                    SurahAyahRange(2, 1, 2)
                ),
                result
            )
        }
    }

    @Test
    fun threeSurahsIncludeCompleteMiddleSurah() {

        runBlocking {

            val result = formatter.toRanges(2, 9)

            assertEquals(
                listOf(
                    SurahAyahRange(1, 2, 3),
                    SurahAyahRange(2, 1, 4),
                    SurahAyahRange(3, 1, 2)
                ),
                result
            )
        }
    }

    @Test
    fun totalAyahCountIsPreserved() {

        runBlocking {

            val result = formatter.toRanges(2, 9)

            assertEquals(
                8,
                result.sumOf { it.ayahCount }
            )
        }
    }

    @Test
    fun completeDatasetProducesAllRanges() {

        runBlocking {

            val result = formatter.toRanges(1, 9)

            assertEquals(
                listOf(
                    SurahAyahRange(1, 1, 3),
                    SurahAyahRange(2, 1, 4),
                    SurahAyahRange(3, 1, 2)
                ),
                result
            )
        }
    }

    @Test
    fun rangesAreOrderedBySurah() {

        runBlocking {

            val result = formatter.toRanges(1, 9)

            assertEquals(
                listOf(1, 2, 3),
                result.map { it.surahId }
            )
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectReversedRange() {

        runBlocking {

            formatter.toRanges(9, 1)

            Unit
        }
    }

    @Test(expected = IllegalStateException::class)
    fun rejectNonexistentStartAyah() {

        runBlocking {

            formatter.toRanges(0, 3)

            Unit
        }
    }

    @Test(expected = IllegalStateException::class)
    fun rejectNonexistentEndAyah() {

        runBlocking {

            formatter.toRanges(1, 99)

            Unit
        }
    }
}