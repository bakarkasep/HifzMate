package lat.palm.hifzmate.ui.report

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.logic.SessionRangeFormatter
import lat.palm.hifzmate.domain.model.ReportSessionResult
import lat.palm.hifzmate.domain.model.SessionReport
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.domain.usecase.ReportSessionResultUseCase

data class ReportSessionInfo(
    val sessionId: Long,
    val startAyahId: Int,
    val endAyahId: Int,
    val ranges: List<SurahAyahRange>
) {
    val ayahCount: Int get() = endAyahId - startAyahId + 1

    /** Sesi dalam satu surah: pengguna mengisi nomor ayat asli. Lintas surah: urutan ayat dalam sesi. */
    val usesRealAyahNumbers: Boolean get() = ranges.size == 1

    val firstLabel: Int get() = if (usesRealAyahNumbers) ranges[0].firstAyah else 1
    val lastLabel: Int get() = if (usesRealAyahNumbers) ranges[0].lastAyah else ayahCount

    /** Id ayat untuk nomor/urutan yang diisi pengguna; null bila di luar sesi. */
    fun ayahIdForLabel(label: Int): Int? =
        if (label in firstLabel..lastLabel) startAyahId + (label - firstLabel) else null
}

sealed class ReportSubmitState {
    object Idle : ReportSubmitState()
    object Saving : ReportSubmitState()
    data class Done(val result: ReportSessionResult.Reported) : ReportSubmitState()
    data class Rejected(val result: ReportSessionResult.Rejected) : ReportSubmitState()
    data class Failed(val message: String) : ReportSubmitState()
}

/** Pilihan pengguna di layar; dipetakan ke [SessionReport] oleh ViewModel. */
sealed class ReportChoice {
    object Completed : ReportChoice()
    /** Rentang ayat yang dikuasai (id ayat), boleh di tengah atau akhir sesi. */
    data class Partial(val startAyahId: Int, val endAyahId: Int) : ReportChoice()
    object Failed : ReportChoice()
}

class ReportViewModel(
    private val sessionRepository: SessionRepository,
    private val sessionRangeFormatter: SessionRangeFormatter,
    private val reportSessionResultUseCase: ReportSessionResultUseCase
) : ViewModel() {

    private val _session = MutableLiveData<ReportSessionInfo?>()
    val session: LiveData<ReportSessionInfo?> = _session

    private val _submitState = MutableLiveData<ReportSubmitState>(ReportSubmitState.Idle)
    val submitState: LiveData<ReportSubmitState> = _submitState

    fun load(sessionId: Long) {
        viewModelScope.launch {
            val info = try {
                sessionRepository.getById(sessionId)?.let { s ->
                    ReportSessionInfo(
                        sessionId = s.id,
                        startAyahId = s.startAyahId,
                        endAyahId = s.endAyahId,
                        ranges = sessionRangeFormatter.toRanges(s.startAyahId, s.endAyahId)
                    )
                }
            } catch (e: Exception) {
                null
            }
            _session.postValue(info)
        }
    }

    fun submit(choice: ReportChoice) {
        val info = _session.value ?: return
        if (_submitState.value is ReportSubmitState.Saving) return

        val report = when (choice) {
            ReportChoice.Completed -> SessionReport.Completed
            ReportChoice.Failed -> SessionReport.Failed
            is ReportChoice.Partial -> SessionReport.Partial(
                startAyahId = choice.startAyahId,
                endAyahId = choice.endAyahId
            )
        }

        _submitState.value = ReportSubmitState.Saving
        viewModelScope.launch {
            _submitState.postValue(
                try {
                    when (val r = reportSessionResultUseCase(info.sessionId, report)) {
                        is ReportSessionResult.Reported -> ReportSubmitState.Done(r)
                        is ReportSessionResult.Rejected -> ReportSubmitState.Rejected(r)
                    }
                } catch (e: Exception) {
                    ReportSubmitState.Failed(e.message ?: "Gagal menyimpan laporan")
                }
            )
        }
    }

    fun resetSubmitState() {
        _submitState.value = ReportSubmitState.Idle
    }
}
