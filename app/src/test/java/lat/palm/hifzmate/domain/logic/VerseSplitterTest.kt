package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.model.Segment
import org.junit.Assert.assertEquals
import org.junit.Test

class VerseSplitterTest {

    private val verses = listOf(
        Verse(1, 5),
        Verse(2, 3),
        Verse(3, 8),
        Verse(4, 2),
        Verse(5, 6),
        Verse(6, 4),
        Verse(7, 7),
        Verse(8, 5)
    )

    @Test
    fun splitIntoTwoSessions() {

        val result = splitVerses(verses, 2)

        val expected = listOf(
            Segment(1, 4, 18),
            Segment(5, 8, 22)
        )

        assertEquals(expected, result)
    }

    @Test
    fun splitIntoThreeSessions() {

        val result = splitVerses(verses, 3)

        val expected = listOf(
            Segment(1, 3, 16),
            Segment(4, 6, 12),
            Segment(7, 8, 12)
        )

        assertEquals(expected, result)
    }

    @Test
    fun splitIntoOneSession() {

        val result = splitVerses(verses, 1)

        assertEquals(
            listOf(Segment(1, 8, 40)),
            result
        )
    }

    @Test
    fun oneVersePerSession() {

        val result = splitVerses(verses, 8)

        val expected = verses.map {
            Segment(it.id, it.id, it.weight)
        }

        assertEquals(expected, result)
    }

    @Test
    fun totalWeightIsPreserved() {

        val result = splitVerses(verses, 3)

        assertEquals(
            verses.sumOf { it.weight },
            result.sumOf { it.weight }
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectEmptyVerses() {

        splitVerses(emptyList(), 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectTooManySessions() {

        splitVerses(verses, 9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectZeroSessions() {

        splitVerses(verses, 0)
    }
}