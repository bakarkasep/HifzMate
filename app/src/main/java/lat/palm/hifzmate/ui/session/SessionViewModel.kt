package lat.palm.hifzmate.ui.session

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.logic.SessionRangeFormatter
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.QuranReader
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.ui.common.ArabicText
import lat.palm.hifzmate.ui.common.UiState

data class SessionUiModel(
    val sessionId: Long,
    val scheduleLabel: String,
    val ranges: List<SurahAyahRange>,
    val deadlineText: String,
    val quranText: String
)

class SessionViewModel(
    private val sessionRepository: SessionRepository,
    private val quranReader: QuranReader,
    private val sessionRangeFormatter: SessionRangeFormatter,
    private val clock: Clock
) : ViewModel() {

    private val _sessionState = MutableLiveData<UiState<SessionUiModel?>>()
    val sessionState: LiveData<UiState<SessionUiModel?>> = _sessionState

    fun loadSession(sessionId: Long = -1L) {
        _sessionState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val now = clock.now()
                val session = if (sessionId != -1L) {
                    sessionRepository.getById(sessionId)
                } else {
                    sessionRepository.getNextSessions(now, limit = 1).firstOrNull()
                }

                if (session == null) {
                    _sessionState.postValue(UiState.Success(null))
                    return@launch
                }

                val ranges = sessionRangeFormatter.toRanges(session.startAyahId, session.endAyahId)
                val ayahs = quranReader.getAyahsInRange(session.startAyahId, session.endAyahId)
                val textArabic = ArabicText.format(ayahs)

                _sessionState.postValue(
                    UiState.Success(
                        SessionUiModel(
                            sessionId = session.id,
                            scheduleLabel = session.scheduleLabel,
                            ranges = ranges,
                            deadlineText = session.sessionDate.toString(),
                            quranText = textArabic
                        )
                    )
                )
            } catch (e: Exception) {
                _sessionState.postValue(UiState.Error(e.message ?: "Gagal memuat data sesi"))
            }
        }
    }
}
