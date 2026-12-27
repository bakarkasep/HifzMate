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

    /** Rentang ayat bertumpang tindih dengan target aktif lain. */
    data class RangeOverlaps(
        val goalId: Long,
        val goalTitle: String
    ) : CreateGoalResult

    /** Jumlah target aktif sudah mencapai batas. */
    data class TooManyActiveGoals(
        val max: Int
    ) : CreateGoalResult

    object EmptyTitle : CreateGoalResult
}