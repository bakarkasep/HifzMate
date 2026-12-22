package lat.palm.hifzmate.domain.model

sealed interface RangeResult {

    data class Valid(
        val startId: Int,
        val endId: Int
    ) : RangeResult

    data class Invalid(
        val reason: String
    ) : RangeResult
}