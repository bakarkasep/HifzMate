package lat.palm.hifzmate.domain.model

sealed interface Plan {

    object Completed : Plan

    object NoActiveSchedule : Plan

    object NoTimeLeft : Plan

    data class Scheduled(
        val assignments: List<Pair<SessionSlot, Segment>>,
        val warnings: List<PlanWarning>
    ) : Plan {

        val hasWarning: Boolean
            get() = warnings.isNotEmpty()
    }
}