package lat.palm.hifzmate.domain.model

data class PlanWarning(
    val type: PlanWarningType,
    val ayahIds: List<Int> = emptyList(),
    val observedWeight: Double? = null,
    val capacity: Double? = null,
    // Dipakai HEAVY_SESSION / VERY_HEAVY_SESSION
    val heavySessionCount: Int = 0,
    val maxPages: Double? = null
)