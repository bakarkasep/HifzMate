package lat.palm.hifzmate.domain.model

data class MarkMissedResult(
    val sessionIds: List<Long>,
    val affectedGoalIds: Set<Long>
) {

    val missedCount: Int
        get() = sessionIds.size
}