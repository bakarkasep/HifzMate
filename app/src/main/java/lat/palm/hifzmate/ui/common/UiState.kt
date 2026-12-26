package lat.palm.hifzmate.ui.common

import lat.palm.hifzmate.domain.model.PlanWarning
import lat.palm.hifzmate.domain.model.SurahAyahRange

sealed class UiState<out T> {
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

data class DashboardUiModel(
    val hasActiveGoal: Boolean = false,
    val isDataError: Boolean = false,
    val targetTitle: String = "",
    val masteredAyahCount: Int = 0,
    val totalAyahCount: Int = 0,
    val remainingAyahCount: Int = 0,
    val progressPercent: Int = 0,
    val streakDays: Int = 0,
    val nextSessionRanges: List<SurahAyahRange> = emptyList(),
    val nextSessionAyahCount: Int = 0,
    val nextSessionSlotLabel: String? = null,
    val showNoActiveScheduleWarning: Boolean = false,
    val showNoTimeLeftWarning: Boolean = false,
    val warnings: List<PlanWarning> = emptyList(),
    val showNotificationWarning: Boolean = false,
    val showExactAlarmWarning: Boolean = false,
    val showBatteryWarning: Boolean = false,
    val locationRequired: Boolean = false
)

data class PlanSessionItem(
    val id: Long,
    val slotName: String,
    val dateLabel: String,
    val surahRange: String,
    val wordWeight: Double,
    val status: String // "SELESAI", "HARI_INI", "MENDATANG", "TERLEWAT"
)

data class HistoryReportItem(
    val id: Long,
    val rangeText: String,
    val slotDate: String,
    val statusLabel: String,
    val detailNote: String,
    /** Sesi asal laporan; null untuk event non-laporan. */
    val sessionId: Long? = null,
    /** True bila event ini laporan sesi yang bisa dikoreksi lewat layar Lapor. */
    val canCorrect: Boolean = false
)

data class MurajaahItem(
    val id: Long,
    val rangeText: String,
    val dateLabel: String
)
