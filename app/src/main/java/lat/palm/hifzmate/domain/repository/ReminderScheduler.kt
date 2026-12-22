package lat.palm.hifzmate.domain.repository

interface ReminderScheduler {

    suspend fun reschedule(goalId: Long)

    suspend fun cancelForSession(sessionId: Long)

    suspend fun rescheduleAll()
}