package lat.palm.hifzmate.data.user.repository

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import lat.palm.hifzmate.data.user.dao.GoalDao
import lat.palm.hifzmate.data.user.dao.ReminderScheduleDao
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.data.user.mapper.toMillis
import lat.palm.hifzmate.domain.model.EndRule
import lat.palm.hifzmate.domain.model.PrayerKey
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.ScheduleKind
import lat.palm.hifzmate.domain.model.ScheduleSource
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.ReminderScheduleRepository

class RoomReminderScheduleRepository(
    private val scheduleDao: ReminderScheduleDao,
    private val goalDao: GoalDao,
    private val clock: Clock
) : ReminderScheduleRepository {

    override fun observeByGoal(goalId: Long): Flow<List<ReminderSchedule>> =
        scheduleDao.observeByGoal(goalId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAll(goalId: Long): List<ReminderSchedule> =
        scheduleDao.getAllByGoal(goalId).map { it.toDomain() }

    override suspend fun getEnabled(goalId: Long): List<ReminderSchedule> =
        scheduleDao.getEnabledByGoal(goalId).map { it.toDomain() }

    override suspend fun countEnabled(goalId: Long): Int =
        scheduleDao.countEnabled(goalId)

    override suspend fun insert(schedule: ReminderSchedule): Long =
        scheduleDao.insert(schedule.toEntity(clock.now()))

    /** created_at baris lama dipertahankan; hanya updated_at yang diperbarui. */
    override suspend fun update(schedule: ReminderSchedule) {
        val now = clock.now()
        val old = scheduleDao.getAllByGoal(schedule.goalId).firstOrNull { it.id == schedule.id }
        val row = schedule.toEntity(now)
        scheduleDao.update(if (old != null) row.copy(createdAt = old.createdAt) else row)
    }

    override suspend fun softDelete(scheduleId: Long, now: Instant) =
        scheduleDao.softDelete(scheduleId, now.toMillis())

    /**
     * Menambah jadwal bawaan (Subuh dan Isya) hanya bila target belum punya baris jadwal sama
     * sekali, termasuk yang sudah di-soft-delete. Jadi jadwal yang sengaja dihapus pengguna
     * tidak hidup kembali.
     */
    override suspend fun ensureDefaults(goalId: Long) {
        if (scheduleDao.countAllIncludingDeleted(goalId) == 0) {
            insertDefaults(goalId)
        }
    }

    /**
     * Mengembalikan jadwal bawaan yang pernah dihapus (aktif kembali). Jadwal berasal USER tidak
     * disentuh. Bila target tidak punya baris bawaan sama sekali, bawaan dibuat baru.
     */
    override suspend fun restoreDefaults(goalId: Long) {
        val defaults = scheduleDao.getDefaultsIncludingDeleted(goalId)
        if (defaults.isEmpty()) {
            insertDefaults(goalId)
            return
        }
        val now = clock.now().toMillis()
        for (row in defaults) {
            if (row.deletedAt != null) {
                scheduleDao.update(
                    row.copy(deletedAt = null, isEnabled = 1, updatedAt = now)
                )
            }
        }
    }

    override suspend fun markConfigured(goalId: Long) =
        goalDao.markReminderConfigured(goalId, clock.now().toMillis())

    /** Menyalin jadwal aktif (belum dihapus) beserta statusnya aktif/nonaktif ke target baru. */
    override suspend fun copyActiveSchedules(fromGoalId: Long, toGoalId: Long) {
        val now = clock.now()
        for (row in scheduleDao.getAllByGoal(fromGoalId)) {
            scheduleDao.insert(
                row.toDomain().copy(id = 0L, goalId = toGoalId, deletedAt = null).toEntity(now)
            )
        }
    }

    private suspend fun insertDefaults(goalId: Long) {
        val now = clock.now()
        val subuh = ReminderSchedule(
            id = 0L,
            goalId = goalId,
            label = "Subuh",
            kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR,
            offsetMinutes = 0,
            timeOfDayMinutes = null,
            endRule = EndRule.UNTIL_DHUHR,
            endMinutes = null,
            isEnabled = true,
            source = ScheduleSource.DEFAULT,
            deletedAt = null
        )
        val isya = subuh.copy(
            label = "Isya",
            prayerKey = PrayerKey.ISHA,
            endRule = EndRule.END_OF_DAY
        )
        scheduleDao.insert(subuh.toEntity(now))
        scheduleDao.insert(isya.toEntity(now))
    }
}
