package lat.palm.hifzmate.domain.model

sealed interface CreateGoalResult {

    data class Created(
        val goalId: Long,
        val warnings: List<PlanWarning>,
        val skippedAyahIds: List<Int>,
        val reminderSchedulingFailed: Boolean = false
    ) : CreateGoalResult

    data class PreviewRejected(
        val result: GoalPlanResult
    ) : CreateGoalResult

    data class RequiresConfirmation(
        val preview: GoalPlanResult.Ready
    ) : CreateGoalResult

    data class ActiveGoalExists(
        val goalId: Long
    ) : CreateGoalResult

    object EmptyTitle : CreateGoalResult
}