package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.*

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

import org.junit.Assert.*
import org.junit.Test

class SessionPlannerTest {

    private val date =
        LocalDate.of(2026, 12, 14)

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

    private fun verses(
        count: Int,
        weight: Double = 10.0
    ): List<Verse> {

        return (1..count).map {

            Verse(
                id = it,
                weight = weight
            )
        }
    }

    private fun slot(
        id: Long,
        hour: Int
    ): SessionSlot {

        return SessionSlot(
            date = date,
            scheduleId = id,
            scheduleLabel = "Sesi $id",
            scheduledAt = at(hour),
            windowEndAt = at(hour + 1),
            existing = null
        )
    }

    private val slots = listOf(
        slot(1L, 4),
        slot(2L, 14),
        slot(3L, 19)
    )

    @Test
    fun emptyMaterialReturnsCompleted() {

        val result = planSessions(
            remaining = emptyList(),
            slots = emptyList(),
            activeScheduleCount = 0,
            t = at(3),
            capacity = null
        )

        assertEquals(
            Plan.Completed,
            result
        )
    }

    @Test
    fun noActiveScheduleReturnsCorrectPlan() {

        val result = planSessions(
            remaining = verses(10),
            slots = emptyList(),
            activeScheduleCount = 0,
            t = at(3),
            capacity = null
        )

        assertEquals(
            Plan.NoActiveSchedule,
            result
        )
    }

    @Test
    fun noAvailableSlotReturnsNoTimeLeft() {

        val result = planSessions(
            remaining = verses(10),
            slots = slots,
            activeScheduleCount = 3,
            t = at(22),
            capacity = null
        )

        assertEquals(
            Plan.NoTimeLeft,
            result
        )
    }

    @Test
    fun createsPlanForAvailableSlots() {

        val result = planSessions(
            remaining = verses(12),
            slots = slots,
            activeScheduleCount = 3,
            t = at(3),
            capacity = null
        )

        assertTrue(result is Plan.Scheduled)

        val plan = result as Plan.Scheduled

        assertEquals(
            3,
            plan.assignments.size
        )
    }

    @Test
    fun pastSlotsAreExcluded() {

        val result = planSessions(
            remaining = verses(12),
            slots = slots,
            activeScheduleCount = 3,
            t = at(10),
            capacity = null
        ) as Plan.Scheduled

        assertEquals(
            2,
            result.assignments.size
        )

        assertEquals(
            2L,
            result.assignments.first().first.scheduleId
        )
    }

    @Test
    fun doesNotCreateEmptySessions() {

        val result = planSessions(
            remaining = verses(2),
            slots = slots,
            activeScheduleCount = 3,
            t = at(3),
            capacity = null
        ) as Plan.Scheduled

        assertEquals(
            2,
            result.assignments.size
        )

        assertTrue(
            result.warnings.any {
                it.type == PlanWarningType.TOO_MANY_SLOTS
            }
        )
    }

    @Test
    fun totalWeightIsPreserved() {

        val material = verses(12)

        val result = planSessions(
            remaining = material,
            slots = slots,
            activeScheduleCount = 3,
            t = at(3),
            capacity = null
        ) as Plan.Scheduled

        assertEquals(
            material.sumOf { it.weight },
            result.assignments.sumOf {
                it.second.weight
            },
            1e-9
        )
    }

    @Test
    fun capacityWarningDoesNotRejectPlan() {

        val result = planSessions(
            remaining = verses(12, 20.0),
            slots = slots,
            activeScheduleCount = 3,
            t = at(3),
            capacity = 10.0
        )

        assertTrue(result is Plan.Scheduled)

        val plan = result as Plan.Scheduled

        assertTrue(plan.hasWarning)

        assertTrue(
            plan.warnings.any {
                it.type ==
                        PlanWarningType.AVERAGE_OVER_CAPACITY
            }
        )
    }

    @Test
    fun realisticPlanHasNoWarning() {

        val result = planSessions(
            remaining = verses(12),
            slots = slots,
            activeScheduleCount = 3,
            t = at(3),
            capacity = 100.0
        ) as Plan.Scheduled

        assertFalse(result.hasWarning)
    }

    @Test
    fun mondayToFridayProducesNineAvailableSlots() {

        val allSlots = (0L..4L).flatMap { offset ->

            val day = date.plusDays(offset)

            listOf(
                SessionSlot(
                    date = day,
                    scheduleId = 1L,
                    scheduleLabel = "Subuh",
                    scheduledAt = day
                        .atTime(4, 30)
                        .atZone(zone)
                        .toInstant(),
                    windowEndAt = day
                        .atTime(12, 0)
                        .atZone(zone)
                        .toInstant(),
                    existing = null
                ),

                SessionSlot(
                    date = day,
                    scheduleId = 2L,
                    scheduleLabel = "Isya",
                    scheduledAt = day
                        .atTime(19, 30)
                        .atZone(zone)
                        .toInstant(),
                    windowEndAt = day
                        .atTime(23, 59)
                        .atZone(zone)
                        .toInstant(),
                    existing = null
                )
            )
        }

        val result = planSessions(
            remaining = verses(90),
            slots = allSlots,
            activeScheduleCount = 2,
            t = at(10),
            capacity = null
        ) as Plan.Scheduled

        assertEquals(
            9,
            result.assignments.size
        )

        assertEquals(
            900.0,
            result.assignments.sumOf {
                it.second.weight
            },
            1e-9
        )
    }
}