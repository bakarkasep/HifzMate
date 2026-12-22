package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class WeightContractTest {

    @Test
    fun rawWordCountRemainsAnIntegerAndMapsToDouble() {
        val ayah = QuranAyah(289, 2, 282, "", 128, 3, 48)
        val wordCount: Int = ayah.wordCount
        val weight: Double = ayah.toVerse().weight
        assertEquals(128, wordCount)
        assertEquals(128.0, weight, 1e-9)
    }

    @Test
    fun fractionalWeightsArePreservedWithoutSplittingAyahs() {
        val verses = listOf(Verse(1, 1.25), Verse(2, 2.5), Verse(3, 0.75))
        val segments = splitVerses(verses, 2)
        assertEquals(listOf(Segment(1, 1, 1.25), Segment(2, 3, 3.25)), segments)
        assertEquals(4.5, segments.sumOf { it.weight }, 1e-9)
    }

    @Test
    fun fractionalCapacityUsesExactThresholdBeforeDisplayRounding() {
        val verses = listOf(Verse(1, 2.0), Verse(2, 3.0))
        val segments = splitVerses(verses, 2)

        val warnings = RealismChecker.check(verses, 2, segments, 2.49)
        val average = warnings.single { it.type == PlanWarningType.AVERAGE_OVER_CAPACITY }
        assertEquals(2.49, requireNotNull(average.capacity), 1e-9)
        // Panduan 5.6 membulatkan observedWeight rata-rata untuk tampilan.
        assertEquals(3.0, requireNotNull(average.observedWeight), 1e-9)
        val boundary = RealismChecker.check(verses, 2, segments, 2.5)
        assertFalse(boundary.any { it.type == PlanWarningType.AVERAGE_OVER_CAPACITY })
        assertTrue(boundary.any { it.type == PlanWarningType.SINGLE_AYAH_OVER_CAPACITY })
    }

    @Test
    fun invalidWeightsAreRejected() {
        for (weight in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            try {
                Verse(1, weight)
                fail("Bobot tidak valid diterima: $weight")
            } catch (_: IllegalArgumentException) {
                // Sesuai kontrak: bobot harus positif dan berhingga.
            }
        }
    }
}
