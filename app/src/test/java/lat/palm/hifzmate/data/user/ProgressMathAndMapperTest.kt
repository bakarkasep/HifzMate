package lat.palm.hifzmate.data.user

import java.time.Instant
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.data.user.progress.ProgressMath
import lat.palm.hifzmate.domain.model.ProgressEvent
import lat.palm.hifzmate.domain.model.ProgressEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProgressMathAndMapperTest {

    @Test
    fun remainingAyah_neverNegative() {
        assertEquals(40, ProgressMath.remainingAyah(totalAyah = 100, memorized = 60))
        assertEquals(0, ProgressMath.remainingAyah(totalAyah = 100, memorized = 100))
        assertEquals(0, ProgressMath.remainingAyah(totalAyah = 100, memorized = 130))
    }

    @Test
    fun idealWeight_isAveragePerRemainingSession() {
        assertEquals(25.0, ProgressMath.idealWeight(100.0, 4), 0.0)
        assertEquals(12.5, ProgressMath.idealWeight(25.0, 2), 0.0)
    }

    @Test
    fun idealWeight_zeroWhenNoSessionsOrNoWeight() {
        assertEquals(0.0, ProgressMath.idealWeight(100.0, 0), 0.0)
        assertEquals(0.0, ProgressMath.idealWeight(100.0, -1), 0.0)
        assertEquals(0.0, ProgressMath.idealWeight(0.0, 5), 0.0)
        assertEquals(0.0, ProgressMath.idealWeight(Double.NaN, 5), 0.0)
        assertEquals(0.0, ProgressMath.idealWeight(Double.POSITIVE_INFINITY, 5), 0.0)
    }

    @Test
    fun event_roundTrip_keepsEveryField() {
        val e = ProgressEvent(
            id = 9, goalId = 3, sessionId = 4, type = ProgressEventType.SESSION_MISSED,
            eventAt = Instant.ofEpochMilli(1_700_000_000_000L), memorizedTotal = 14,
            remainingAyah = 42, remainingSessions = 30, newAyahDelta = 0, idealWeight = 12.75,
            calcVersion = 2, note = "2 ayat dilewati", recordId = 5, prevStatus = "A", newStatus = "B"
        )
        assertEquals(e, e.toEntity().toDomain())
        assertEquals("SESSION_MISSED", e.toEntity().eventType)
    }

    @Test
    fun unknownEventType_throwsClearError() {
        val bad = ProgressEvent(
            goalId = 1, type = ProgressEventType.GOAL_CREATED, eventAt = Instant.EPOCH,
            memorizedTotal = 0, remainingAyah = 0, remainingSessions = 0, idealWeight = 0.0,
            calcVersion = 1
        ).toEntity().copy(eventType = "REPORTED")
        try {
            bad.toDomain()
            fail("harus melempar")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("REPORTED"))
            assertTrue(e.message!!.contains("progress_history.event_type"))
        }
    }
}
