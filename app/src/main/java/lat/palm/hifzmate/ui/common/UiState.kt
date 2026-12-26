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
    val locationRequired: Boolean = false,
    val targetTitle: String = "",
    val masteredAyahCount: Int = 0,
    val totalAyahCount: Int = 0,
    val remainingAyahCount: Int = 0,
    val progressPercent: Int = 0,
    val streakDays: Int = 0,
    val showNoActiveScheduleWarning: Boolean = false,
    val showNoTimeLeftWarning: Boolean = false,
    val warnings: List<PlanWarning> = emptyList(),
    val showNotificationWarning: Boolean = false,
    val showExactAlarmWarning: Boolean = false,
    val showBatteryWarning: Boolean = false,
    val nextSessionRanges: List<SurahAyahRange> = emptyList(),
    val nextSessionSlotLabel: String? = null,
    val nextSessionAyahCount: Int = 0
)

data class PlanSessionItem(
    val id: Int,
    val slotName: String,
    val dateLabel: String,
    val surahRange: String,
    val wordWeight: Int,
    val status: String // "SELESAI", "HARI_INI", "MENDATANG", "TERLEWAT"
)

data class HistoryReportItem(
    val id: Int,
    val rangeText: String,
    val slotDate: String,
    val statusLabel: String, // "BERHASIL", "SEBAGIAN", "BELUM", "REVOKED"
    val detailNote: String
)

data class MurajaahItem(
    val id: Int,
    val rangeText: String,
    val dateLabel: String
)
