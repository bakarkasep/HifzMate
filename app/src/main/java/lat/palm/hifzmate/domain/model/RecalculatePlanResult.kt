package lat.palm.hifzmate.domain.model

sealed interface RecalculatePlanResult {

    data class Success(
        val goalId: Long,
        val plan: Plan,
        val calcVersion: Int,
        val changed: Boolean,
        val reminderSchedulingFailed: Boolean = false
    ) : RecalculatePlanResult

    object GoalNotFound : RecalculatePlanResult

    object GoalNotActive : RecalculatePlanResult

    object LocationRequired : RecalculatePlanResult

    object InvalidAyahRange : RecalculatePlanResult

    data class UnsupportedPrayerMethod(
        val key: String
    ) : RecalculatePlanResult
}