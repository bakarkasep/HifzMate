package lat.palm.hifzmate.ui.common

import android.content.Context
import lat.palm.hifzmate.R
import lat.palm.hifzmate.domain.model.PlanWarning
import lat.palm.hifzmate.domain.model.SurahAyahRange

object ErrorStringMapper {
    fun formatWarnings(context: Context, warnings: List<PlanWarning>): String {
        if (warnings.isEmpty()) return ""
        return warnings.joinToString("\n") { warning ->
            warning.type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
        }
    }

    fun formatRange(context: Context, ranges: List<SurahAyahRange>): String {
        if (ranges.isEmpty()) return context.getString(R.string.dashboard_no_session_range)
        return ranges.joinToString(", ") { range ->
            if (range.firstAyah == range.lastAyah) {
                "Surah ${range.surahId}:${range.firstAyah}"
            } else {
                "Surah ${range.surahId}:${range.firstAyah}–${range.lastAyah}"
            }
        }
    }
}
