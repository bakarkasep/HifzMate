package lat.palm.hifzmate.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.DashboardScheduleStatus
import lat.palm.hifzmate.domain.model.DashboardState
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.PlanWarning
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.ui.common.UiState

/** Satu kartu target di Beranda / daftar Target. */
data class GoalCardUi(
    val goalId: Long,
    val title: String,
    val deadlineText: String,
    val masteredAyahCount: Int,
    val totalAyahCount: Int,
    val remainingAyahCount: Int,
    val progressPercent: Int,
    val nextSessionId: Long?,
    val nextSessionRanges: List<SurahAyahRange>,
    val nextSessionAyahCount: Int,
    val nextSessionSlotLabel: String?,
    val showNoActiveScheduleWarning: Boolean,
    val showNoTimeLeftWarning: Boolean,
    val warnings: List<PlanWarning>
)

/** Seluruh isi Beranda: kartu per target aktif + peringatan yang berlaku untuk semuanya. */
data class DashboardScreenUi(
    val cards: List<GoalCardUi> = emptyList(),
    val isDataError: Boolean = false,
    val locationRequired: Boolean = false,
    val showNotificationWarning: Boolean = false,
    val showExactAlarmWarning: Boolean = false,
    val showBatteryWarning: Boolean = false,
    /** Nama panggilan untuk sapaan; null bila belum diisi. */
    val displayName: String? = null,
    /** Jumlah murajaah PENDING yang jatuh tempo hari ini atau lebih lama. */
    val dueRevisionCount: Int = 0,
    /** Target aktif yang datanya gagal dimuat; ditawarkan untuk dihapus agar tidak tertinggal. */
    val errorGoalIds: List<Long> = emptyList()
)

class DashboardViewModel(
    private val getDashboardStateUseCase: GetDashboardStateUseCase,
    private val userSettingsRepository: UserSettingsRepository,
    private val loadDisplayName: suspend () -> String? = { null },
    private val countDueRevisions: suspend () -> Int = { 0 },
    private val deleteGoal: suspend (Long) -> Unit = { }
) : ViewModel() {

    private val _uiState = MutableLiveData<UiState<DashboardScreenUi>>()
    val uiState: LiveData<UiState<DashboardScreenUi>> = _uiState

    private val _currentLocation = MutableLiveData<GeoLocation?>()
    val currentLocation: LiveData<GeoLocation?> = _currentLocation

    init {
        loadDashboardState()
    }

    fun loadDashboardState() {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val settings = userSettingsRepository.get()
                _currentLocation.postValue(settings.location)
                val states = getDashboardStateUseCase.forAllActive()
                // Pelengkap tampilan: kegagalan membaca nama/murajaah tidak boleh menggagalkan Beranda.
                val name = runCatching { loadDisplayName() }.getOrNull()?.trim()?.ifBlank { null }
                val due = runCatching { countDueRevisions() }.getOrDefault(0)
                _uiState.postValue(
                    UiState.Success(map(states).copy(displayName = name, dueRevisionCount = due))
                )
            } catch (e: Exception) {
                _uiState.postValue(UiState.Error(e.message ?: "Gagal memuat Beranda"))
            }
        }
    }

    /** Mengarsipkan target yang datanya error (sama seperti hapus target biasa), lalu memuat ulang. */
    fun deleteBrokenGoals(ids: List<Long>) {
        viewModelScope.launch {
            ids.forEach { id -> runCatching { deleteGoal(id) } }
            loadDashboardState()
        }
    }

    fun saveLocation(location: GeoLocation) {
        viewModelScope.launch {
            userSettingsRepository.saveLocation(location)
            _currentLocation.postValue(location)
            loadDashboardState()
        }
    }

    private fun map(states: List<DashboardState>): DashboardScreenUi {
        val ready = states.filterIsInstance<DashboardState.Ready>()
        val cards = ready.map { r ->
            GoalCardUi(
                goalId = r.goal.id,
                title = r.goal.title,
                deadlineText = r.goal.deadlineDate.toString(),
                masteredAyahCount = r.masteredAyahCount,
                totalAyahCount = r.totalAyah,
                remainingAyahCount = r.remainingAyahCount,
                progressPercent = r.progressPercent.toInt(),
                nextSessionId = r.nextSession?.id,
                nextSessionRanges = r.nextSessionRanges,
                nextSessionAyahCount = r.nextSessionAyahCount,
                nextSessionSlotLabel = r.nextSession?.scheduleLabel,
                showNoActiveScheduleWarning = r.showNoActiveScheduleWarning,
                showNoTimeLeftWarning = r.showNoTimeLeftWarning,
                warnings = r.warnings
            )
        }
        return DashboardScreenUi(
            cards = cards,
            isDataError = states.any { it is DashboardState.DataError },
            errorGoalIds = states.filterIsInstance<DashboardState.DataError>().map { it.goalId },
            locationRequired = states.any {
                (it is DashboardState.NoActiveGoal && it.locationRequired) ||
                    (it is DashboardState.Ready &&
                        it.scheduleStatus == DashboardScheduleStatus.LOCATION_REQUIRED)
            },
            showNotificationWarning = ready.any { it.showNotificationWarning },
            showExactAlarmWarning = ready.any { it.showExactAlarmWarning },
            showBatteryWarning = ready.any { !it.permissions.batteryOptimizationIgnored }
        )
    }
}
