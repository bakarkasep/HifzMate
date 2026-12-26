package lat.palm.hifzmate.ui.history

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.logic.SessionRangeFormatter
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ProgressRepository
import lat.palm.hifzmate.ui.common.HistoryReportItem
import lat.palm.hifzmate.ui.common.UiState
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class HistoryViewModel(
    private val goalRepository: GoalRepository,
    private val progressRepository: ProgressRepository,
    @Suppress("unused") private val sessionRangeFormatter: SessionRangeFormatter
) : ViewModel() {

    private val _historyState = MutableLiveData<UiState<List<HistoryReportItem>>>()
    val historyState: LiveData<UiState<List<HistoryReportItem>>> = _historyState

    private val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm")
        .withZone(ZoneId.systemDefault())

    init {
        loadHistory()
    }

    fun loadHistory() {
        _historyState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val goal = goalRepository.getActive()
                if (goal == null) {
                    _historyState.postValue(UiState.Success(emptyList()))
                    return@launch
                }
                val events = progressRepository.getByGoal(goal.id)
                val items = events.map { ev ->
                    val statusLabel = when (ev.type) {
                        ProgressEventType.GOAL_COMPLETED -> "SELESAI"
                        ProgressEventType.SESSION_MISSED -> "TERLEWAT"
                        ProgressEventType.GOAL_CREATED -> "TARGET BARU"
                        ProgressEventType.GOAL_CHANGED -> "UBAH TARGET"
                        ProgressEventType.PLAN_RECALCULATED -> "HITUNG ULANG"
                        ProgressEventType.SESSION_REPORTED -> "LAPORAN"
                        ProgressEventType.REPORT_CORRECTED -> "KOREKSI LAPORAN"
                    }
                    val detail = ev.note ?: "${ev.memorizedTotal} ayat dikuasai • Sisa ${ev.remainingAyah} ayat"
                    HistoryReportItem(
                        id = ev.id,
                        rangeText = goal.title,
                        slotDate = dateFormatter.format(ev.eventAt),
                        statusLabel = statusLabel,
                        detailNote = detail,
                        sessionId = ev.sessionId,
                        canCorrect = ev.sessionId != null && (
                            ev.type == ProgressEventType.SESSION_REPORTED ||
                                ev.type == ProgressEventType.REPORT_CORRECTED
                            )
                    )
                }
                _historyState.postValue(UiState.Success(items))
            } catch (e: Exception) {
                _historyState.postValue(UiState.Error(e.message ?: "Gagal memuat riwayat"))
            }
        }
    }
}
