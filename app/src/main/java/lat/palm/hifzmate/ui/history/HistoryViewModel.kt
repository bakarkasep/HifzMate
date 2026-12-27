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
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.ui.common.SurahNames
import lat.palm.hifzmate.ui.common.HistoryReportItem
import lat.palm.hifzmate.ui.common.UiState
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class HistoryViewModel(
    private val goalRepository: GoalRepository,
    private val progressRepository: ProgressRepository,
    private val sessionRangeFormatter: SessionRangeFormatter,
    private val sessionRepository: SessionRepository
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
                val goals = goalRepository.getAllActive()
                if (goals.isEmpty()) {
                    _historyState.postValue(UiState.Success(emptyList()))
                    return@launch
                }
                val titles = goals.associate { it.id to it.title }
                val events = goals
                    .flatMap { progressRepository.getByGoal(it.id) }
                    .sortedByDescending { it.eventAt }
                val items = events.map { ev ->
                    val statusLabel = when (ev.type) {
                        ProgressEventType.GOAL_COMPLETED -> "SELESAI"
                        ProgressEventType.SESSION_MISSED -> "TERLEWAT"
                        ProgressEventType.GOAL_CREATED -> "TARGET BARU"
                        ProgressEventType.GOAL_CHANGED -> "TARGET DIUBAH"
                        ProgressEventType.PLAN_RECALCULATED -> "RENCANA DISESUAIKAN"
                        ProgressEventType.SESSION_REPORTED -> "LAPORAN"
                        ProgressEventType.REPORT_CORRECTED -> "KOREKSI LAPORAN"
                    }
                    val baseDetail = ev.note ?: "${ev.memorizedTotal} ayat dikuasai • Sisa ${ev.remainingAyah} ayat"
                    val sessionRange = ev.sessionId?.let { sessionRangeText(it) }
                    val detail = if (sessionRange != null) "$sessionRange • $baseDetail" else baseDetail
                    HistoryReportItem(
                        id = ev.id,
                        rangeText = titles[ev.goalId] ?: "",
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

    /** Rentang ayat sebuah sesi, mis. "Ad-Duha, ayat 1 sampai 4"; null bila sesi tidak ditemukan. */
    private suspend fun sessionRangeText(sessionId: Long): String? {
        val session = runCatching { sessionRepository.getById(sessionId) }.getOrNull() ?: return null
        val ranges = runCatching {
            sessionRangeFormatter.toRanges(session.startAyahId, session.endAyahId)
        }.getOrNull() ?: return null
        if (ranges.isEmpty()) return null
        return ranges.joinToString(" • ") { r ->
            if (r.firstAyah == r.lastAyah) {
                "${SurahNames.get(r.surahId)}, ayat ${r.firstAyah}"
            } else {
                "${SurahNames.get(r.surahId)}, ayat ${r.firstAyah} sampai ${r.lastAyah}"
            }
        }
    }
}
