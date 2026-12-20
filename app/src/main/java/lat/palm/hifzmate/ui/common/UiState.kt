package lat.palm.hifzmate.ui

sealed class UiState<out T> {
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

data class DashboardUiModel(
    val targetTitle: String = "Juz 30 (Surah 78–114)",
    val progressText: String = "14 dari 56 ayat dikuasai • Sisa 42 ayat",
    val progressPercent: Int = 25,
    val streakDays: Int = 5,
    val showRealismWarning: Boolean = true,
    val realismWarning: String = "Beban 2 sesi/hari cukup padat. Anda tetap bisa melanjutkan atau menambah tenggat.",
    val todayRange: String = "Surah 93 (Ad-Duha), ayat 2 sampai 6",
    val todaySlot: String = "Slot Subuh • Batas 06:00"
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