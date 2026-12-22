package lat.palm.hifzmate.domain.model

enum class DashboardScheduleStatus {
    NORMAL,
    NO_ACTIVE_SCHEDULE,
    NO_TIME_LEFT,
    PLAN_NOT_READY,
    GOAL_COMPLETION_PENDING,
    LOCATION_REQUIRED,
    UNSUPPORTED_PRAYER_METHOD
}

data class DashboardReminderPermissions(
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val batteryOptimizationIgnored: Boolean
)

sealed interface DashboardState {

    data class NoActiveGoal(
        val locationRequired: Boolean
    ) : DashboardState

    data class DataError(
        val goalId: Long,
        val code: CreateGoalError
    ) : DashboardState

    data class Ready(
        val goal: MemorizationGoal,
        val totalAyah: Int,
        val masteredAyahCount: Int,
        val nextSession: MemorizationSession?,
        val nextSessionRanges: List<SurahAyahRange>,
        val activeScheduleCount: Int,
        val availableSlotCount: Int,
        val scheduleStatus: DashboardScheduleStatus,
        val warnings: List<PlanWarning>,
        val permissions: DashboardReminderPermissions
    ) : DashboardState {

        val remainingAyahCount: Int
            get() = totalAyah - masteredAyahCount

        val progressPercent: Double
            get() = if (totalAyah > 0) {

                masteredAyahCount * 100.0 / totalAyah

            } else {
                0.0
            }

        val nextSessionAyahCount: Int
            get() = nextSessionRanges.sumOf {
                it.ayahCount
            }

        val showNotificationWarning: Boolean
            get() = !permissions.notificationsGranted

        val showExactAlarmWarning: Boolean
            get() = !permissions.exactAlarmGranted

        val showNoActiveScheduleWarning: Boolean
            get() = scheduleStatus ==
                    DashboardScheduleStatus.NO_ACTIVE_SCHEDULE

        val showNoTimeLeftWarning: Boolean
            get() = scheduleStatus ==
                    DashboardScheduleStatus.NO_TIME_LEFT
    }
}