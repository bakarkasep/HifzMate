package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.*

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

import org.junit.Assert.*
import org.junit.Test

class SessionAvailabilityTest {

    private val date =
        LocalDate.of(2026, 12, 15)

    private val zone =
        ZoneId.of("Asia/Jakarta")

    private fun at(
        hour: Int,
        minute: Int = 0
    ): Instant {

        return date
            .atTime(hour, minute)
            .atZone(zone)
            .toInstant()
    }

    private fun slot(
        existing: ExistingSession? = null
    ): SessionSlot {

        return SessionSlot(
            date = date,
            scheduleId = 1L,
            scheduleLabel = "Subuh",
            scheduledAt = at(4, 30),
            windowEndAt = at(12),
            existing = existing
        )
    }

    private fun existing(
        status: SessionStatus = SessionStatus.SCHEDULED,
        createdAt: Instant = at(3)
    ): ExistingSession {

        return ExistingSession(
            id = 1L,
            status = status,
            createdAt = createdAt,
            scheduledAt = at(4, 30),
            windowEndAt = at(12)
        )
    }

    @Test
    fun futureSlotIsAvailable() {

        assertTrue(
            isAvailable(slot(), at(3))
        )
    }

    @Test
    fun exactStartTimeIsAvailable() {

        assertTrue(
            isAvailable(slot(), at(4, 30))
        )
    }

    @Test
    fun pastSlotWithoutSessionIsUnavailable() {

        assertFalse(
            isAvailable(slot(), at(10))
        )
    }

    @Test
    fun notifiedSessionInsideWindowIsAvailable() {

        val session = existing(
            status = SessionStatus.NOTIFIED
        )

        assertTrue(
            isAvailable(slot(session), at(10))
        )
    }

    @Test
    fun scheduledSessionInsideWindowIsAvailable() {

        assertTrue(
            isAvailable(
                slot(existing()),
                at(10)
            )
        )
    }

    @Test
    fun expiredSessionIsUnavailable() {

        assertFalse(
            isAvailable(
                slot(existing()),
                at(13)
            )
        )
    }

    @Test
    fun exactWindowEndIsUnavailable() {

        assertFalse(
            isAvailable(
                slot(existing()),
                at(12)
            )
        )
    }

    @Test
    fun closedStatusesAreUnavailable() {

        val statuses = listOf(
            SessionStatus.COMPLETED,
            SessionStatus.PARTIAL,
            SessionStatus.FAILED,
            SessionStatus.MISSED
        )

        for (status in statuses) {

            assertFalse(
                isAvailable(
                    slot(existing(status)),
                    at(10)
                )
            )
        }
    }

    @Test
    fun sessionCreatedAfterStartIsUnavailable() {

        val session = existing(
            createdAt = at(5)
        )

        assertFalse(
            isAvailable(
                slot(session),
                at(10)
            )
        )
    }

    @Test
    fun availableSlotsAreSorted() {

        val morning = slot()

        val evening = slot().copy(
            scheduleId = 2L,
            scheduledAt = at(19, 30),
            windowEndAt = at(23, 59)
        )

        val result = availableSlots(
            listOf(evening, morning),
            at(3)
        )

        assertEquals(
            listOf(morning, evening),
            result
        )
    }

    @Test
    fun futureStartDateBecomesReferenceTime() {

        val tomorrow = date.plusDays(1)

        val result = referenceTime(
            now = at(10),
            startDate = tomorrow,
            zone = zone
        )

        assertEquals(
            tomorrow
                .atStartOfDay(zone)
                .toInstant(),
            result
        )
    }

    @Test
    fun currentTimeBecomesReferenceTime() {

        assertEquals(
            at(10),
            referenceTime(
                now = at(10),
                startDate = date,
                zone = zone
            )
        )
    }
}