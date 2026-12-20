package lat.palm.hifzmate.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import lat.palm.hifzmate.ui.DashboardUiModel
import lat.palm.hifzmate.ui.UiState

class DashboardViewModel : ViewModel() {
    private val _uiState = MutableLiveData<UiState<DashboardUiModel>>()
    val uiState: LiveData<UiState<DashboardUiModel>> = _uiState

    init {
        _uiState.value = UiState.Success(DashboardUiModel())
    }
}