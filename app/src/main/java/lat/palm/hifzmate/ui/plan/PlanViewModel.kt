package lat.palm.hifzmate.ui.plan

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.logic.SessionRangeFormatter
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.domain.usecase.RecalculatePlanUseCase
import lat.palm.hifzmate.ui.common.PlanSessionItem
import lat.palm.hifzmate.ui.common.UiState

class PlanViewModel(
    private val sessionRepository: SessionRepository,
    private val goalRepository: GoalRepository,
    private val recalculatePlanUseCase: RecalculatePlanUseCase,
    private val sessionRangeFormatter: SessionRangeFormatter,
    private val clock: Clock
) : ViewModel() {

    private val _sessionsState = MutableLiveData<UiState<List<PlanSessionItem>>>()
    val sessionsState: LiveData<UiState<List<PlanSessionItem>>> = _sessionsState

    private val _recalculateDone = MutableLiveData<Boolean?>()
    val recalculateDone: LiveData<Boolean?> = _recalculateDone

    init {
        loadPlan()
    }

    fun loadPlan() {
        _sessionsState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val now = clock.now()
                val rawSessions = sessionRepository.getNextSessions(now, limit = 50)
                val items = rawSessions.map { s ->
                    val ranges = sessionRangeFormatter.toRanges(s.startAyahId, s.endAyahId)
                    val rangeStr = if (ranges.isNotEmpty()) {
                        ranges.joinToString(" • ") { r ->
                            if (r.firstAyah == r.lastAyah) {
                                "Surah ${r.surahId}, ayat ${r.firstAyah}"
                            } else {
                                "Surah ${r.surahId}, ayat ${r.firstAyah} sampai ${r.lastAyah}"
                            }
                        }
                    } else {
                        "Ayat ${s.startAyahId} - ${s.endAyahId}"
                    }
                    PlanSessionItem(
                        id = s.id,
                        slotName = "Slot ${s.scheduleLabel}",
                        dateLabel = s.sessionDate.toString(),
                        surahRange = rangeStr,
                        wordWeight = s.plannedWeight,
                        status = s.status.name
                    )
                }
                _sessionsState.postValue(UiState.Success(items))
            } catch (e: Exception) {
                _sessionsState.postValue(UiState.Error(e.message ?: "Gagal memuat rencana"))
            }
        }
    }

    fun recalculatePlan() {
        viewModelScope.launch {
            try {
                val goal = goalRepository.getActive()
                if (goal != null) {
                    recalculatePlanUseCase(goal.id)
                    _recalculateDone.postValue(true)
                    loadPlan()
                } else {
                    _recalculateDone.postValue(false)
                }
            } catch (_: Exception) {
                _recalculateDone.postValue(false)
            }
        }
    }

    fun clearRecalculateEvent() {
        _recalculateDone.value = null
    }
}
