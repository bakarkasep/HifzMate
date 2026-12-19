package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.SessionSlot
import lat.palm.hifzmate.domain.model.SessionStatus

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val CLOSED = setOf(
    SessionStatus.COMPLETED,
    SessionStatus.PARTIAL,
    SessionStatus.FAILED,
    SessionStatus.MISSED
)

fun referenceTime(
    now: Instant,
    startDate: LocalDate,
    zone: ZoneId
): Instant {

    return maxOf(
        now,
        startDate.atStartOfDay(zone).toInstant()
    )
}

fun isAvailable(
    slot: SessionSlot,
    t: Instant
): Boolean {
    if (!slot.windowEndAt.isAfter(slot.scheduledAt)) {
        return false
    }

    val ex = slot.existing

    if (ex != null && ex.status in CLOSED) {
        return false
    }

    if (!slot.scheduledAt.isBefore(t)) {
        return true
    }

    return ex != null &&
            ex.createdAt.isBefore(slot.scheduledAt) &&
            slot.windowEndAt.isAfter(t)
}

fun availableSlots(
    slots: List<SessionSlot>,
    t: Instant
): List<SessionSlot> {

    return slots
        .filter { isAvailable(it, t) }
        .sortedBy { it.scheduledAt }
}