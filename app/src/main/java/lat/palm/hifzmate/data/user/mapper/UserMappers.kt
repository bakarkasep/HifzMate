package lat.palm.hifzmate.data.user.mapper

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import lat.palm.hifzmate.data.user.entity.MemorizationGoalEntity
import lat.palm.hifzmate.data.user.entity.MemorizationRecordEntity
import lat.palm.hifzmate.data.user.entity.MemorizationSessionEntity
import lat.palm.hifzmate.data.user.entity.ProgressHistoryEntity
import lat.palm.hifzmate.data.user.entity.ReminderScheduleEntity
import lat.palm.hifzmate.data.user.entity.RevisionScheduleEntity
import lat.palm.hifzmate.data.user.entity.UserProfileEntity
import lat.palm.hifzmate.domain.model.EndRule
import lat.palm.hifzmate.domain.model.ExistingSession
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationRecord
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.PrayerKey
import lat.palm.hifzmate.domain.model.ProgressEvent
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.RevisionItem
import lat.palm.hifzmate.domain.model.RevisionStatus
import lat.palm.hifzmate.domain.model.ScheduleKind
import lat.palm.hifzmate.domain.model.ScheduleSource
import lat.palm.hifzmate.domain.model.SessionStatus
import lat.palm.hifzmate.domain.model.UserSettings

/**
 * Pemetaan entity (Room) <-> model domain.
 *
 * Aturan:
 *  - Tanggal disimpan sebagai teks ISO-8601 (LocalDate.toString / parse).
 *  - Waktu disimpan sebagai epoch millisecond (Long).
 *  - Boolean disimpan sebagai Int 0 atau 1.
 *  - Enum disimpan sebagai name. Nilai yang tidak dikenal DILEMPAR sebagai
 *    [IllegalStateException] dengan pesan jelas, tidak diganti nilai bawaan secara diam-diam.
 */

internal fun Int.toBool(): Boolean = this != 0

internal fun Boolean.toInt(): Int = if (this) 1 else 0

internal fun Long.toInstant(): Instant = Instant.ofEpochMilli(this)

internal fun Instant.toMillis(): Long = toEpochMilli()

private inline fun <reified E : Enum<E>> parseEnum(column: String, raw: String): E =
    enumValues<E>().firstOrNull { it.name == raw }
        ?: error("Nilai '$raw' pada kolom $column bukan ${E::class.simpleName} yang dikenal")

// ---------------- Goal

fun MemorizationGoalEntity.toDomain(): MemorizationGoal = MemorizationGoal(
    id = id,
    userId = userId,
    previousGoalId = previousGoalId,
    title = title,
    startJuz = startJuz,
    endJuz = endJuz,
    startAyahId = startAyahId,
    endAyahId = endAyahId,
    startDate = LocalDate.parse(startDate),
    deadlineDate = LocalDate.parse(deadlineDate),
    totalAyah = totalAyah,
    totalWeight = totalWeight,
    capacityPerSession = capacityPerSession,
    status = parseEnum<GoalStatus>("memorization_goal.status", status),
    calcVersion = calcVersion,
    isUnrealistic = isUnrealistic.toBool(),
    reminderConfigured = reminderConfigured.toBool(),
    createdAt = createdAt.toInstant(),
    updatedAt = updatedAt.toInstant(),
    completedAt = completedAt?.toInstant()
)

fun MemorizationGoal.toEntity(): MemorizationGoalEntity = MemorizationGoalEntity(
    id = id,
    userId = userId,
    previousGoalId = previousGoalId,
    title = title,
    startJuz = startJuz,
    endJuz = endJuz,
    startAyahId = startAyahId,
    endAyahId = endAyahId,
    startDate = startDate.toString(),
    deadlineDate = deadlineDate.toString(),
    totalAyah = totalAyah,
    totalWeight = totalWeight,
    capacityPerSession = capacityPerSession,
    status = status.name,
    calcVersion = calcVersion,
    isUnrealistic = isUnrealistic.toInt(),
    reminderConfigured = reminderConfigured.toInt(),
    createdAt = createdAt.toMillis(),
    updatedAt = updatedAt.toMillis(),
    completedAt = completedAt?.toMillis()
)

// ---------------- Session

fun MemorizationSessionEntity.toDomain(): MemorizationSession = MemorizationSession(
    id = id,
    goalId = goalId,
    sessionDate = LocalDate.parse(sessionDate),
    scheduleId = scheduleId,
    scheduleLabel = scheduleLabel,
    startAyahId = startAyahId,
    endAyahId = endAyahId,
    plannedAyahCount = plannedAyahCount,
    plannedWeight = plannedWeight,
    scheduledAt = scheduledAt.toInstant(),
    windowEndAt = windowEndAt.toInstant(),
    status = parseEnum<SessionStatus>("memorization_session.status", status),
    calcVersion = calcVersion,
    createdAt = createdAt.toInstant(),
    updatedAt = updatedAt.toInstant()
)

fun MemorizationSession.toEntity(): MemorizationSessionEntity = MemorizationSessionEntity(
    id = id,
    goalId = goalId,
    sessionDate = sessionDate.toString(),
    scheduleId = scheduleId,
    scheduleLabel = scheduleLabel,
    startAyahId = startAyahId,
    endAyahId = endAyahId,
    plannedAyahCount = plannedAyahCount,
    plannedWeight = plannedWeight,
    scheduledAt = scheduledAt.toMillis(),
    windowEndAt = windowEndAt.toMillis(),
    status = status.name,
    calcVersion = calcVersion,
    createdAt = createdAt.toMillis(),
    updatedAt = updatedAt.toMillis()
)

fun MemorizationSessionEntity.toExisting(): ExistingSession = ExistingSession(
    id = id,
    status = parseEnum<SessionStatus>("memorization_session.status", status),
    createdAt = createdAt.toInstant(),
    scheduledAt = scheduledAt.toInstant(),
    windowEndAt = windowEndAt.toInstant()
)

// ---------------- Reminder schedule

fun ReminderScheduleEntity.toDomain(): ReminderSchedule = ReminderSchedule(
    id = id,
    goalId = goalId,
    label = label,
    kind = parseEnum<ScheduleKind>("reminder_schedule.kind", kind),
    prayerKey = prayerKey?.let { parseEnum<PrayerKey>("reminder_schedule.prayer_key", it) },
    offsetMinutes = offsetMinutes,
    timeOfDayMinutes = timeOfDayMinutes,
    endRule = parseEnum<EndRule>("reminder_schedule.end_rule", endRule),
    endMinutes = endMinutes,
    isEnabled = isEnabled.toBool(),
    source = parseEnum<ScheduleSource>("reminder_schedule.source", source),
    deletedAt = deletedAt?.toInstant()
)

/** [now] dipakai untuk created_at dan updated_at baris baru. */
fun ReminderSchedule.toEntity(now: Instant): ReminderScheduleEntity = ReminderScheduleEntity(
    id = id,
    goalId = goalId,
    label = label,
    kind = kind.name,
    prayerKey = prayerKey?.name,
    offsetMinutes = offsetMinutes,
    timeOfDayMinutes = timeOfDayMinutes,
    endRule = endRule.name,
    endMinutes = endMinutes,
    isEnabled = isEnabled.toInt(),
    source = source.name,
    deletedAt = deletedAt?.toMillis(),
    createdAt = now.toMillis(),
    updatedAt = now.toMillis()
)

// ---------------- User settings

fun UserProfileEntity.toSettings(): UserSettings {
    val lat = latitude
    val lon = longitude
    val zone = timezoneId
    val location = if (lat != null && lon != null && zone != null) {
        GeoLocation(
            latitude = lat,
            longitude = lon,
            zoneId = ZoneId.of(zone),
            cityName = cityName
        )
    } else {
        null
    }
    return UserSettings(location = location, prayerMethodKey = prayerMethod)
}

// ---------------- Progress history

fun ProgressHistoryEntity.toDomain(): ProgressEvent = ProgressEvent(
    id = id,
    goalId = goalId,
    sessionId = sessionId,
    type = parseEnum<ProgressEventType>("progress_history.event_type", eventType),
    eventAt = eventAt.toInstant(),
    memorizedTotal = memorizedTotal,
    remainingAyah = remainingAyah,
    remainingSessions = remainingSessions,
    newAyahDelta = newAyahDelta,
    idealWeight = idealWeight,
    calcVersion = calcVersion,
    note = note,
    recordId = recordId,
    prevStatus = prevStatus,
    newStatus = newStatus
)

fun ProgressEvent.toEntity(): ProgressHistoryEntity = ProgressHistoryEntity(
    id = id,
    goalId = goalId,
    sessionId = sessionId,
    eventType = type.name,
    eventAt = eventAt.toMillis(),
    memorizedTotal = memorizedTotal,
    remainingAyah = remainingAyah,
    remainingSessions = remainingSessions,
    newAyahDelta = newAyahDelta,
    idealWeight = idealWeight,
    calcVersion = calcVersion,
    note = note,
    recordId = recordId,
    prevStatus = prevStatus,
    newStatus = newStatus
)

// ---------------- Memorization record (laporan hasil sesi)

fun MemorizationRecordEntity.toDomain(): MemorizationRecord = MemorizationRecord(
    id = id,
    sessionId = sessionId,
    reportStatus = parseEnum<SessionStatus>("memorization_record.report_status", reportStatus),
    masteredStartAyahId = masteredStartAyahId,
    masteredEndAyahId = masteredEndAyahId,
    newAyahCount = newAyahCount,
    note = note,
    correctionCount = correctionCount,
    reportedAt = reportedAt.toInstant(),
    updatedAt = updatedAt.toInstant()
)

fun MemorizationRecord.toEntity(): MemorizationRecordEntity = MemorizationRecordEntity(
    id = id,
    sessionId = sessionId,
    reportStatus = reportStatus.name,
    masteredStartAyahId = masteredStartAyahId,
    masteredEndAyahId = masteredEndAyahId,
    newAyahCount = newAyahCount,
    note = note,
    correctionCount = correctionCount,
    reportedAt = reportedAt.toMillis(),
    updatedAt = updatedAt.toMillis()
)

// ---------------- Revision (murajaah)

fun RevisionScheduleEntity.toDomain(): RevisionItem = RevisionItem(
    id = id,
    userId = userId,
    goalId = goalId,
    sourceSessionId = sourceSessionId,
    startAyahId = startAyahId,
    endAyahId = endAyahId,
    scheduledDate = LocalDate.parse(scheduledDate),
    stage = stage,
    status = parseEnum<RevisionStatus>("revision_schedule.status", status),
    completedAt = completedAt?.toInstant(),
    createdAt = createdAt.toInstant()
)

fun RevisionItem.toEntity(): RevisionScheduleEntity = RevisionScheduleEntity(
    id = id,
    userId = userId,
    goalId = goalId,
    sourceSessionId = sourceSessionId,
    startAyahId = startAyahId,
    endAyahId = endAyahId,
    scheduledDate = scheduledDate.toString(),
    stage = stage,
    status = status.name,
    completedAt = completedAt?.toMillis(),
    createdAt = createdAt.toMillis()
)
