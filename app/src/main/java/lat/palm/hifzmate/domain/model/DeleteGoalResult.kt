package lat.palm.hifzmate.domain.model

sealed interface DeleteGoalResult {

    data class Deleted(
        val goalId: Long,
        val reminderSchedulingFailed: Boolean = false
    ) : DeleteGoalResult

    object GoalNotFound : DeleteGoalResult

    object GoalNotActive : DeleteGoalResult
}
