package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Verse
import lat.palm.hifzmate.domain.model.PlanWarningType

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealismCheckerTest {

    private val verses = listOf(
        Verse(1, 10.0),
        Verse(2, 20.0),
        Verse(3, 30.0)
    )

    @Test
    fun noWarningWhenCapacityIsSufficient() {

        val segments = splitVerses(verses, 3)

        val warnings = RealismChecker.check(
            remaining = verses,
            availableSlotCount = 3,
            segments = segments,
            capacity = 30.0
        )

        assertTrue(warnings.isEmpty())
    }

    @Test
    fun detectTooManySlots() {

        val segments = splitVerses(verses, 3)

        val warnings = RealismChecker.check(
            remaining = verses,
            availableSlotCount = 5,
            segments = segments,
            capacity = null
        )

        assertEquals(1, warnings.size)

        assertEquals(
            PlanWarningType.TOO_MANY_SLOTS,
            warnings.first().type
        )
    }

    @Test
    fun detectAverageOverCapacity() {

        val segments = splitVerses(verses, 2)

        val warnings = RealismChecker.check(
            remaining = verses,
            availableSlotCount = 2,
            segments = segments,
            capacity = 25.0
        )

        val warning = warnings.first {
            it.type == PlanWarningType.AVERAGE_OVER_CAPACITY
        }

        assertEquals(30.0, requireNotNull(warning.observedWeight), 1e-9)
        assertEquals(25.0, requireNotNull(warning.capacity), 1e-9)
    }

    @Test
    fun detectSingleAyahOverCapacity() {

        val segments = splitVerses(verses, 3)

        val warnings = RealismChecker.check(
            remaining = verses,
            availableSlotCount = 3,
            segments = segments,
            capacity = 25.0
        )

        assertEquals(1, warnings.size)

        val warning = warnings.first()

        assertEquals(
            PlanWarningType.SINGLE_AYAH_OVER_CAPACITY,
            warning.type
        )

        assertEquals(listOf(3), warning.ayahIds)
        assertEquals(30.0, requireNotNull(warning.observedWeight), 1e-9)
        assertEquals(25.0, requireNotNull(warning.capacity), 1e-9)
    }

    @Test
    fun skipCapacityCheckWhenNull() {

        val segments = splitVerses(verses, 1)

        val warnings = RealismChecker.check(
            remaining = verses,
            availableSlotCount = 1,
            segments = segments,
            capacity = null
        )

        assertTrue(warnings.isEmpty())
    }

    @Test
    fun sortHeavyAyahsByWeight() {

        val material = listOf(
            Verse(1, 40.0),
            Verse(2, 10.0),
            Verse(3, 60.0)
        )

        val segments = splitVerses(material, 3)

        val warnings = RealismChecker.check(
            remaining = material,
            availableSlotCount = 3,
            segments = segments,
            capacity = 30.0
        )

        val warning = warnings.first {
            it.type == PlanWarningType.SINGLE_AYAH_OVER_CAPACITY
        }

        assertEquals(listOf(3, 1), warning.ayahIds)
        assertEquals(60.0, requireNotNull(warning.observedWeight), 1e-9)
    }
}