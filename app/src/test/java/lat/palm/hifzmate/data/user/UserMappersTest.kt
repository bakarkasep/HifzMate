package lat.palm.hifzmate.data.user

import java.time.Instant
import java.time.LocalDate
import lat.palm.hifzmate.data.user.entity.MemorizationGoalEntity
import lat.palm.hifzmate.data.user.entity.MemorizationRecordEntity
import lat.palm.hifzmate.data.user.entity.ReminderScheduleEntity
import lat.palm.hifzmate.data.user.entity.UserProfileEntity
import lat.palm.hifzmate.data.user.mapper.toDomain
import lat.palm.hifzmate.data.user.mapper.toEntity
import lat.palm.hifzmate.data.user.mapper.toSettings
import lat.palm.hifzmate.domain.model.EndRule
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.MemorizationGoal
import lat.palm.hifzmate.domain.model.MemorizationRecord
import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.PrayerKey
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.ScheduleKind
import lat.palm.hifzmate.domain.model.ScheduleSource
import lat.palm.hifzmate.domain.model.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class UserMappersTest {

    private val t0 = Instant.ofEpochMilli(1_700_000_000_000L)

    private fun goal() = MemorizationGoal(
        id = 7, userId = 1, previousGoalId = null, title = "Juz 30",
        startJuz = 30, endJuz = 30, startAyahId = 5673, endAyahId = 6236,
        startDate = LocalDate.parse("2026-12-22"), deadlineDate = LocalDate.parse("2027-03-01"),
        totalAyah = 564, totalWeight = 3456.0, capacityPerSession = 12.5,
        status = GoalStatus.ACTIVE, calcVersion = 3, isUnrealistic = true,
        reminderConfigured = false, createdAt = t0, updatedAt = t0.plusSeconds(5),
        completedAt = null
    )

    @Test
    fun goal_roundTrip_keepsFractionalWeight() {
        val g = goal()
        val e = g.toEntity()
        assertEquals(12.5, e.capacityPerSession!!, 0.0)
        assertEquals("ACTIVE", e.status)
        assertEquals("2026-12-22", e.startDate)
        assertEquals(1, e.isUnrealistic)
        assertEquals(0, e.reminderConfigured)
        assertEquals(g, e.toDomain())
    }

    @Test
    fun session_roundTrip() {
        val s = MemorizationSession(
            id = 3, goalId = 7, sessionDate = LocalDate.parse("2026-12-23"), scheduleId = 2,
            scheduleLabel = "Subuh", startAyahId = 10, endAyahId = 20, plannedAyahCount = 11,
            plannedWeight = 98.5, scheduledAt = t0, windowEndAt = t0.plusSeconds(3600),
            status = SessionStatus.NOTIFIED, calcVersion = 1, createdAt = t0, updatedAt = t0
        )
        assertEquals(s, s.toEntity().toDomain())
    }

    @Test
    fun schedule_roundTrip_andNullableFields() {
        val r = ReminderSchedule(
            id = 1, goalId = 7, label = "Subuh", kind = ScheduleKind.PRAYER_BASED,
            prayerKey = PrayerKey.FAJR, offsetMinutes = 0, timeOfDayMinutes = null,
            endRule = EndRule.UNTIL_DHUHR, endMinutes = null, isEnabled = true,
            source = ScheduleSource.DEFAULT, deletedAt = null
        )
        assertEquals(r, r.toEntity(t0).toDomain())
        val deleted = r.copy(deletedAt = t0, isEnabled = false)
        assertEquals(deleted, deleted.toEntity(t0).toDomain())
    }

    @Test
    fun unknownEnumValue_throwsClearError_notSilentDefault() {
        val bad = goal().toEntity().copy(status = "PENDING")
        try {
            bad.toDomain()
            fail("harus melempar")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("PENDING"))
            assertTrue(e.message!!.contains("memorization_goal.status"))
        }
    }

    @Test
    fun settings_locationNullUnlessAllThreeFieldsPresent() {
        val base = UserProfileEntity(createdAt = 1, updatedAt = 1)
        assertNull(base.toSettings().location)
        assertEquals("KEMENAG", base.toSettings().prayerMethodKey)

        val partial = base.copy(latitude = -6.9, longitude = 107.6)
        assertNull(partial.toSettings().location)

        val full = partial.copy(timezoneId = "Asia/Jakarta", cityName = "Bandung")
        val loc = full.toSettings().location
        assertNotNull(loc)
        assertEquals("Asia/Jakarta", loc!!.zoneId.id)
        assertEquals("Bandung", loc.cityName)
        assertFalse(loc.latitude == 0.0)
    }

    @Test
    fun record_roundTrip_partialAndFailed() {
        val partial = MemorizationRecord(
            id = 4, sessionId = 9, reportStatus = SessionStatus.PARTIAL,
            masteredStartAyahId = 10, masteredEndAyahId = 12, newAyahCount = 3,
            note = "lancar sampai ayat 12", correctionCount = 1,
            reportedAt = t0, updatedAt = t0.plusSeconds(60)
        )
        assertEquals(partial, partial.toEntity().toDomain())
        assertEquals("PARTIAL", partial.toEntity().reportStatus)

        val failed = partial.copy(
            reportStatus = SessionStatus.FAILED, masteredStartAyahId = null,
            masteredEndAyahId = null, newAyahCount = 0, note = null
        )
        assertEquals(failed, failed.toEntity().toDomain())
    }

    @Test
    fun record_unknownReportStatus_throwsClearError() {
        val bad = MemorizationRecordEntity(
            sessionId = 1, reportStatus = "SUCCESS", newAyahCount = 0, correctionCount = 0,
            reportedAt = 0L, updatedAt = 0L
        )
        try {
            bad.toDomain()
            fail("harus melempar")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("SUCCESS"))
            assertTrue(e.message!!.contains("memorization_record.report_status"))
        }
    }
}
