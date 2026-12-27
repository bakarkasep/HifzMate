package lat.palm.hifzmate.ui.common

import android.content.Context
import java.util.Locale
import lat.palm.hifzmate.R
import lat.palm.hifzmate.domain.model.CreateGoalError
import lat.palm.hifzmate.domain.model.GoalPlanResult
import lat.palm.hifzmate.domain.model.PlanWarning
import lat.palm.hifzmate.domain.model.PlanWarningType
import lat.palm.hifzmate.domain.model.ReportError
import lat.palm.hifzmate.domain.model.RevisionError
import lat.palm.hifzmate.domain.model.ScheduleError
import lat.palm.hifzmate.domain.model.SurahAyahRange

object ErrorStringMapper {

    fun getCreateGoalErrorMessage(error: CreateGoalError): Int {
        return when (error) {
            CreateGoalError.LOCATION_REQUIRED -> R.string.error_location_required
            CreateGoalError.NO_ACTIVE_SCHEDULE -> R.string.error_no_active_schedule
            CreateGoalError.NO_TIME_LEFT -> R.string.error_no_time_left
            CreateGoalError.NOTHING_TO_MEMORIZE -> R.string.error_nothing_to_memorize
            CreateGoalError.INVALID_RANGE -> R.string.error_invalid_range
            CreateGoalError.INVALID_DEADLINE -> R.string.error_invalid_deadline
            CreateGoalError.AYAH_NOT_FOUND -> R.string.error_ayah_not_found
        }
    }

    fun getReportErrorMessage(error: ReportError): Int {
        return when (error) {
            ReportError.GOAL_COMPLETED -> R.string.error_report_goal_completed
            ReportError.INVALID_PARTIAL_RANGE -> R.string.error_report_invalid_partial
            ReportError.SESSION_NOT_FOUND -> R.string.error_report_session_not_found
            ReportError.SESSION_NOT_REPORTABLE -> R.string.error_report_not_reportable
        }
    }

    fun getRevisionErrorMessage(error: RevisionError): Int {
        return when (error) {
            RevisionError.NO_ACTIVE_GOAL -> R.string.error_revision_no_goal
            RevisionError.INVALID_RANGE -> R.string.error_revision_invalid_range
            RevisionError.AYAH_NOT_FOUND -> R.string.error_revision_ayah_not_found
            RevisionError.NO_INTERVAL_SELECTED -> R.string.error_revision_no_interval
            RevisionError.ITEM_NOT_FOUND -> R.string.error_revision_not_found
            RevisionError.ALREADY_DONE -> R.string.error_revision_already_done
        }
    }

    fun getScheduleErrorMessage(error: ScheduleError): Int {
        return when (error) {
            ScheduleError.MAX_ACTIVE_REACHED -> R.string.error_max_active_reached
            ScheduleError.DUPLICATE_SCHEDULE -> R.string.error_duplicate_schedule
            ScheduleError.INVALID_DURATION -> R.string.error_invalid_duration
            ScheduleError.EMPTY_LABEL -> R.string.error_empty_label
            ScheduleError.INVALID_TIME -> R.string.error_invalid_time
        }
    }

    fun formatGoalPlanError(context: Context, result: GoalPlanResult): String {
        return when (result) {
            is GoalPlanResult.Rejected -> context.getString(getCreateGoalErrorMessage(result.code))
            is GoalPlanResult.ScheduleRejected -> context.getString(getScheduleErrorMessage(result.code))
            is GoalPlanResult.UnsupportedPrayerMethod ->
                context.getString(R.string.target_err_unsupported_method, result.key)
            is GoalPlanResult.InvalidCapacity ->
                context.getString(R.string.target_err_invalid_capacity)
            is GoalPlanResult.Ready -> ""
        }
    }

    fun formatWarnings(context: Context, warnings: List<PlanWarning>): String {
        if (warnings.isEmpty()) return ""
        return warnings.joinToString("; ") { warning ->
            when (warning.type) {
                PlanWarningType.TOO_MANY_SLOTS ->
                    context.getString(R.string.dashboard_warning_realism)
                PlanWarningType.AVERAGE_OVER_CAPACITY,
                PlanWarningType.SINGLE_AYAH_OVER_CAPACITY,
                PlanWarningType.SEGMENT_OVER_CAPACITY ->
                    context.getString(R.string.dashboard_warning_realism)
                PlanWarningType.HEAVY_SESSION ->
                    context.getString(
                        R.string.warning_heavy_session,
                        formatPages(warning.maxPages)
                    )
                PlanWarningType.VERY_HEAVY_SESSION ->
                    context.getString(
                        R.string.warning_very_heavy_session,
                        formatPages(warning.maxPages)
                    )
            }
        }
    }

    private fun formatPages(pages: Double?): String =
        String.format(Locale.forLanguageTag("id-ID"), "%.1f", pages ?: 0.0)

    fun formatRange(context: Context, ranges: List<SurahAyahRange>): String {
        if (ranges.isEmpty()) return context.getString(R.string.dashboard_no_session_range)
        return ranges.joinToString(" • ") { range ->
            if (range.firstAyah == range.lastAyah) {
                context.getString(R.string.range_format_single, SurahNames.get(range.surahId), range.firstAyah)
            } else {
                context.getString(
                    R.string.range_format_multi,
                    SurahNames.get(range.surahId),
                    range.firstAyah,
                    range.lastAyah
                )
            }
        }
    }
}
