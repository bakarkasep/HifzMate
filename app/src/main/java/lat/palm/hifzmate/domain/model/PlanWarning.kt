package lat.palm.hifzmate.domain.model

data class PlanWarning(
    val type: PlanWarningType,
    val ayahIds: List<Int> = emptyList(),
    val observedWeight: Int? = null,
    val capacity: Int? = null
)