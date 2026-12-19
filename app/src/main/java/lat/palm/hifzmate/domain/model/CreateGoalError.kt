package lat.palm.hifzmate.domain.model

enum class CreateGoalError {
    LOCATION_REQUIRED,
    NO_ACTIVE_SCHEDULE,
    NO_TIME_LEFT,
    NOTHING_TO_MEMORIZE,
    INVALID_RANGE,
    INVALID_DEADLINE,
    AYAH_NOT_FOUND
}