package lat.palm.hifzmate.domain.logic

import kotlinx.coroutines.runBlocking
import lat.palm.hifzmate.domain.model.RangeResult

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeConverterTest {

    private val converter = RangeConverter(
        FakeQuranReader()
    )

    @Test
    fun convertValidJuz() {
        runBlocking {

            val result = converter.fromJuz(1, 1)

            assertEquals(
                RangeResult.Valid(1, 10),
                result
            )
        }
    }

    @Test
    fun rejectInvalidJuz() {
        runBlocking {

            val result = converter.fromJuz(0, 31)

            assertTrue(
                result is RangeResult.Invalid
            )
        }
    }

    @Test
    fun rejectReversedJuz() {
        runBlocking {

            val result = converter.fromJuz(5, 1)

            assertTrue(
                result is RangeResult.Invalid
            )
        }
    }

    @Test
    fun convertValidPage() {
        runBlocking {

            val result = converter.fromPage(1, 1)

            assertEquals(
                RangeResult.Valid(1, 7),
                result
            )
        }
    }

    @Test
    fun convertMultiplePages() {
        runBlocking {

            val result = converter.fromPage(1, 2)

            assertEquals(
                RangeResult.Valid(1, 10),
                result
            )
        }
    }

    @Test
    fun rejectInvalidPage() {
        runBlocking {

            val result = converter.fromPage(1, 605)

            assertTrue(
                result is RangeResult.Invalid
            )
        }
    }

    @Test
    fun convertValidAyahRange() {
        runBlocking {

            val result = converter.fromAyah(
                1, 1,
                1, 7
            )

            assertEquals(
                RangeResult.Valid(1, 7),
                result
            )
        }
    }

    @Test
    fun convertAcrossSurahs() {
        runBlocking {

            val result = converter.fromAyah(
                1, 5,
                2, 3
            )

            assertEquals(
                RangeResult.Valid(5, 10),
                result
            )
        }
    }

    @Test
    fun rejectNonexistentAyah() {
        runBlocking {

            val result = converter.fromAyah(
                1, 1,
                1, 99
            )

            assertTrue(
                result is RangeResult.Invalid
            )
        }
    }

    @Test
    fun rejectReversedAyahRange() {
        runBlocking {

            val result = converter.fromAyah(
                2, 3,
                1, 1
            )

            assertTrue(
                result is RangeResult.Invalid
            )
        }
    }
}