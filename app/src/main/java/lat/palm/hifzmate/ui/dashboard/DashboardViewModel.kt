package lat.palm.hifzmate.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.DashboardState
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.ui.common.DashboardUiModel
import lat.palm.hifzmate.ui.common.UiState

class DashboardViewModel(
    private val getDashboardStateUseCase: GetDashboardStateUseCase,
    private val userSettingsRepository: UserSettingsRepository
) : ViewModel() {

    private val _uiState = MutableLiveData<UiState<DashboardUiModel>>()
    val uiState: LiveData<UiState<DashboardUiModel>> = _uiState

    private val _currentLocation = MutableLiveData<GeoLocation?>()
    val currentLocation: LiveData<GeoLocation?> = _currentLocation

    init {
        loadDashboardState()
    }

    fun loadDashboardState() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            runCatching {
                _currentLocation.value = userSettingsRepository.get().location
                getDashboardStateUseCase()
            }.onSuccess { state ->
                val model = when (state) {
                    is DashboardState.NoActiveGoal -> DashboardUiModel(
                        hasActiveGoal = false,
                        locationRequired = state.locationRequired
                    )
                    is DashboardState.DataError -> DashboardUiModel(
                        hasActiveGoal = false,
                        isDataError = true
                    )
                    is DashboardState.Ready -> DashboardUiModel(
                        hasActiveGoal = true,
                        targetTitle = state.goal.title,
                        masteredAyahCount = state.masteredAyahCount,
                        totalAyahCount = state.totalAyah,
                        remainingAyahCount = state.remainingAyahCount,
                        progressPercent = state.progressPercent.toInt(),
                        showNoActiveScheduleWarning = state.showNoActiveScheduleWarning,
                        showNoTimeLeftWarning = state.showNoTimeLeftWarning,
                        warnings = state.warnings,
                        showNotificationWarning = state.showNotificationWarning,
                        showExactAlarmWarning = state.showExactAlarmWarning,
                        showBatteryWarning = !state.permissions.batteryOptimizationIgnored,
                        nextSessionRanges = state.nextSessionRanges,
                        nextSessionSlotLabel = state.nextSession?.scheduleLabel,
                        nextSessionAyahCount = state.nextSessionAyahCount
                    )
                }
                _uiState.value = UiState.Success(model)
            }.onFailure { error ->
                _uiState.value = UiState.Error(error.message ?: "Gagal memuat dashboard")
            }
        }
    }

    fun saveLocation(location: GeoLocation) {
        viewModelScope.launch {
            userSettingsRepository.saveLocation(location)
            _currentLocation.value = location
            loadDashboardState()
        }
    }
}
