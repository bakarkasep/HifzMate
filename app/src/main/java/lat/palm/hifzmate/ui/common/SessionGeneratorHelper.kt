package lat.palm.hifzmate.ui.common

import lat.palm.hifzmate.AppContainer
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.ProgressEvent
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.SessionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object SessionGeneratorHelper {

    suspend fun regenerateSessions(
        container: AppContainer,
        goal: MemorizationGoal,
        schedules: List<ReminderSchedule>,
        eventType: ProgressEventType,
        note: String
    ): Int {
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val enabled = schedules.filter { it.isEnabled && it.deletedAt == null }
        val ayahs = container.quranRepository.getAyahsInRange(goal.startAyahId, goal.endAyahId)

        container.sessionRepository.supersedeFuture(goal.id, now)

        if (enabled.isEmpty() || ayahs.isEmpty()) {
            container.progressRepository.append(
                ProgressEvent(
                    goalId = goal.id,
                    type = eventType,
                    eventAt = now,
                    memorizedTotal = 0,
                    remainingAyah = ayahs.size,
                    remainingSessions = 0,
                    idealWeight = 0.0,
                    calcVersion = goal.calcVersion,
                    note = note
                )
            )
            return 0
        }

        val capacity = (goal.capacityPerSession ?: 15.0).coerceAtLeast(1.0)

        // Bagi ayat menjadi potongan sesi tanpa memotong ayat
        val chunks = mutableListOf<List<lat.palm.hifzmate.data.entity.QuranAyahEntity>>()
        var current = mutableListOf<lat.palm.hifzmate.data.entity.QuranAyahEntity>()
        var currentWeight = 0.0
        for (ayah in ayahs) {
            val w = ayah.word_count.coerceAtLeast(1).toDouble()
            if (current.isNotEmpty() && currentWeight + w > capacity) {
                chunks.add(current)
                current = mutableListOf()
                currentWeight = 0.0
            }
            current.add(ayah)
            currentWeight += w
        }
        if (current.isNotEmpty()) {
            chunks.add(current)
        }

        val sessions = chunks.mapIndexed { idx, chunk ->
            val dayOffset = idx / enabled.size
            val slot = enabled[idx % enabled.size]
            val date = today.plusDays(dayOffset.toLong())
            val minuteOfDay = (slot.timeOfDayMinutes ?: defaultMinuteForLabel(slot.label)).coerceIn(0, 1439)
            val scheduledAt = date.atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
                .atZone(zone)
                .toInstant()
            val windowEndAt = scheduledAt.plusSeconds(2 * 3600)

            MemorizationSession(
                id = 0,
                goalId = goal.id,
                sessionDate = date,
                scheduleId = slot.id,
                scheduleLabel = slot.label,
                startAyahId = chunk.first().id,
                endAyahId = chunk.last().id,
                plannedAyahCount = chunk.size,
                plannedWeight = chunk.sumOf { it.word_count.coerceAtLeast(1) }.toDouble(),
                scheduledAt = scheduledAt,
                windowEndAt = windowEndAt,
                status = SessionStatus.SCHEDULED,
                calcVersion = goal.calcVersion,
                createdAt = now,
                updatedAt = now
            )
        }

        container.sessionRepository.insertAll(sessions)

        val avgWeight = if (sessions.isNotEmpty()) {
            goal.totalWeight / sessions.size
        } else {
            0.0
        }

        container.progressRepository.append(
            ProgressEvent(
                goalId = goal.id,
                type = eventType,
                eventAt = now,
                memorizedTotal = 0,
                remainingAyah = ayahs.size,
                remainingSessions = sessions.size,
                idealWeight = avgWeight,
                calcVersion = goal.calcVersion,
                note = note
            )
        )

        return sessions.size
    }

    private fun defaultMinuteForLabel(label: String): Int {
        val lower = label.lowercase()
        return when {
            lower.contains("subuh") || lower.contains("fajr") -> 4 * 60 + 35
            lower.contains("dzuhur") || lower.contains("dhuhr") -> 11 * 60 + 55
            lower.contains("ashar") || lower.contains("asr") -> 15 * 60 + 15
            lower.contains("maghrib") -> 17 * 60 + 55
            lower.contains("isya") || lower.contains("isha") -> 19 * 60 + 5
            else -> 20 * 60 + 30
        }
    }
}
