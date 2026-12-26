package lat.palm.hifzmate.ui.stats

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.ZoneId
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.DashboardState
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.RevisionRepository
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.ui.common.UiState

data class StatsUiModel(
    val hasGoal: Boolean,
    val masteredAyahCount: Int,
    val remainingAyahCount: Int,
    val overdue: Int,
    val today: Int,
    val upcoming: Int,
    val done: Int
)

class StatsViewModel(
    private val getDashboardStateUseCase: GetDashboardStateUseCase,
    private val revisionRepository: RevisionRepository,
    private val clock: Clock,
    private val currentUserId: suspend () -> Long
) : ViewModel() {

    private val _state = MutableLiveData<UiState<StatsUiModel>>()
    val state: LiveData<UiState<StatsUiModel>> = _state

    fun load() {
        _state.value = UiState.Loading
        viewModelScope.launch {
            try {
                val ready = getDashboardStateUseCase() as? DashboardState.Ready
                val userId = currentUserId()
                val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
                val pending = revisionRepository.getPending(userId)
                _state.postValue(
                    UiState.Success(
                        StatsUiModel(
                            hasGoal = ready != null,
                            masteredAyahCount = ready?.masteredAyahCount ?: 0,
                            remainingAyahCount = ready?.remainingAyahCount ?: 0,
                            overdue = pending.count { it.scheduledDate.isBefore(today) },
                            today = pending.count { it.scheduledDate == today },
                            upcoming = pending.count { it.scheduledDate.isAfter(today) },
                            done = revisionRepository.getDone(userId, Int.MAX_VALUE).size
                        )
                    )
                )
            } catch (e: Exception) {
                _state.postValue(UiState.Error(e.message ?: "Gagal memuat statistik"))
            }
        }
    }
}
