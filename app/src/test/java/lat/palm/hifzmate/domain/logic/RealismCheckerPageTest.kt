package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.PlanWarningType
import lat.palm.hifzmate.domain.model.Segment
import lat.palm.hifzmate.domain.model.Verse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealismCheckerPageTest {

    private val remaining = listOf(Verse(1, 1.0), Verse(2, 1.0))

    private fun check(vararg pages: Double) = RealismChecker.check(
        remaining,
        pages.size,
        pages.mapIndexed { i, p -> Segment(i + 1, i + 1, 1.0, p) },
        capacity = null
    )

    @Test
    fun noWarningUpToOnePage() {
        assertTrue(check(0.8, 1.0).isEmpty())
    }

    @Test
    fun heavySessionAboveOnePage() {
        val w = check(0.8, 1.3).single()

        assertEquals(PlanWarningType.HEAVY_SESSION, w.type)
        assertEquals(1, w.heavySessionCount)
        assertEquals(1.3, w.maxPages!!, 1e-9)
    }

    @Test
    fun veryHeavySessionAboveTwoPages() {
        val w = check(1.5, 2.5).single()

        assertEquals(PlanWarningType.VERY_HEAVY_SESSION, w.type)
        assertEquals(1, w.heavySessionCount)
        assertEquals(2.5, w.maxPages!!, 1e-9)
    }

    @Test
    fun unknownPagesGiveNoPageWarning() {
        assertTrue(check(0.0, 0.0).isEmpty())
    }
}
