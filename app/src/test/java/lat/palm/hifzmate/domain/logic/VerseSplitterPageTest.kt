package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Segment
import lat.palm.hifzmate.domain.model.Verse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerseSplitterPageTest {

    private fun verses(vararg pages: Int, weight: Double = 10.0) =
        pages.mapIndexed { i, page -> Verse(i + 1, weight, page) }

    @Test
    fun snapsToPageEndWithinTolerance() {
        // Ayat 1-4 di halaman 1, ayat 5-10 di halaman 2; target ideal di 50
        val result = splitVerses(
            verses(1, 1, 1, 1, 2, 2, 2, 2, 2, 2),
            2
        )

        assertEquals(1, result[0].firstId)
        assertEquals(4, result[0].lastId)
        assertEquals(5, result[1].firstId)
        assertEquals(10, result[1].lastId)
        assertEquals(1.0, result[0].estimatedPages, 1e-9)
        assertEquals(1.0, result[1].estimatedPages, 1e-9)
    }

    @Test
    fun keepsAyahBoundaryWhenPageEndIsTooFar() {
        // Satu-satunya akhir halaman ada di 20 (jarak 30 > toleransi 12,5)
        val result = splitVerses(
            verses(1, 1, 2, 2, 2, 2, 2, 2, 2, 2),
            2
        )

        assertEquals(5, result[0].lastId)
        assertEquals(6, result[1].firstId)
    }

    @Test
    fun unknownPagesBehaveLikeBefore() {
        val result = splitVerses(
            verses(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            2
        )

        assertEquals(
            listOf(Segment(1, 5, 50.0), Segment(6, 10, 50.0)),
            result
        )
    }

    @Test
    fun estimatedPagesUsesFullPageTotals() {
        val result = splitVerses(
            verses(10, 10, 10, 10, 10, 11, 11, 11, 11, 11),
            2,
            pageWordTotals = mapOf(10 to 50, 11 to 100)
        )

        assertEquals(5, result[0].lastId)
        assertEquals(1.0, result[0].estimatedPages, 1e-9)
        assertEquals(0.5, result[1].estimatedPages, 1e-9)
    }

    @Test
    fun estimatedPagesForPartialPage() {
        val result = splitVerses(
            verses(1, 1, 1, 1),
            1,
            pageWordTotals = mapOf(1 to 100)
        )

        assertEquals(0.4, result.single().estimatedPages, 1e-9)
    }

    @Test
    fun oneAyahPerSessionStillWorks() {
        val result = splitVerses(verses(1, 1, 2, 2), 4)

        assertEquals(
            listOf(1, 2, 3, 4),
            result.map { it.firstId }
        )
        assertTrue(result.all { it.firstId == it.lastId })
    }

    @Test
    fun segmentsAreContiguousAndComplete() {
        val list = (1..30).map {
            Verse(it, (it % 5 + 1).toDouble(), (it - 1) / 4 + 1)
        }

        val result = splitVerses(list, 7)

        assertEquals(7, result.size)
        assertEquals(1, result.first().firstId)
        assertEquals(30, result.last().lastId)

        for (i in 1 until result.size) {
            assertEquals(
                result[i - 1].lastId + 1,
                result[i].firstId
            )
        }
    }
}
