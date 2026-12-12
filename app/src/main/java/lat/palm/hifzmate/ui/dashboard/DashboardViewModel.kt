package lat.palm.hifzmate.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import lat.palm.hifzmate.ui.common.UiState

class DashboardViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<UiState<String>>(UiState.Loading)
    val uiState: StateFlow<UiState<String>> = _uiState

    fun loadDashboardData() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            delay(1000)
            try {
                _uiState.value = UiState.Success("Progres Hafalan: 0% (Data Dummy)")
            } catch (e: Exception) {
                _uiState.value = UiState.Error(e.message ?: "Gagal memuat data")
            }
        }
    }
}