package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.Plan
import lat.palm.hifzmate.domain.model.SessionSlot
import lat.palm.hifzmate.domain.model.Verse

import java.time.Instant

fun planSessions(
    remaining: List<Verse>,
    slots: List<SessionSlot>,
    activeScheduleCount: Int,
    t: Instant,
    capacity: Double?,
    pageWordTotals: Map<Int, Int> = emptyMap()
): Plan {

    if (remaining.isEmpty()) {
        return Plan.Completed
    }

    if (activeScheduleCount == 0) {
        return Plan.NoActiveSchedule
    }

    val available = availableSlots(
        slots,
        t
    )

    if (available.isEmpty()) {
        return Plan.NoTimeLeft
    }

    val sp = minOf(
        available.size,
        remaining.size
    )

    val segments = splitVerses(
        remaining,
        sp,
        pageWordTotals
    )

    val warnings = RealismChecker.check(
        remaining,
        available.size,
        segments,
        capacity
    )

    return Plan.Scheduled(
        assignments = available
            .take(sp)
            .zip(segments),

        warnings = warnings
    )
}