package lat.palm.hifzmate.domain.model

data class PlanWarning(
    val type: PlanWarningType,
    val ayahIds: List<Int> = emptyList(),
    val observedWeight: Double? = null,
    val capacity: Double? = null
)