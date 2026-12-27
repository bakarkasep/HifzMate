package lat.palm.hifzmate.ui.common

sealed class UiState<out T> {
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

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
