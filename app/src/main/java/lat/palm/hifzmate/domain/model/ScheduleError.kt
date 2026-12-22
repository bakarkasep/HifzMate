package lat.palm.hifzmate.domain.model

enum class ScheduleError {
    MAX_ACTIVE_REACHED,
    DUPLICATE_SCHEDULE,
    INVALID_DURATION,
    EMPTY_LABEL,
    INVALID_TIME
}