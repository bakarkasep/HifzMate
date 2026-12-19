package lat.palm.hifzmate.domain.model

sealed interface ChangeGoalResult {

    data class Preview(
        val oldGoal: MemorizationGoal,
        val newTitle: String,
        val request: GoalPlanRequest,
        val calculation: GoalPlanResult.Ready,
        val previousOpenSessionCount: Int
    ) : ChangeGoalResult

    data class Changed(
        val previousGoalId: Long,
        val newGoalId: Long,
        val warnings: List<PlanWarning>,
        val skippedAyahIds: List<Int>,
        val reminderSchedulingFailed: Boolean = false
    ) : ChangeGoalResult

    data class PreviewRejected(
        val result: GoalPlanResult
    ) : ChangeGoalResult

    data class PreviewChanged(
        val updatedPreview: Preview
    ) : ChangeGoalResult

    object GoalNotFound : ChangeGoalResult

    object GoalNotActive : ChangeGoalResult

    object ConfirmationRequired : ChangeGoalResult

    object EmptyTitle : ChangeGoalResult
}