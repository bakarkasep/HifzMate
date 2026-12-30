package lat.palm.hifzmate.ui.revision

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.logic.SessionRangeFormatter
import lat.palm.hifzmate.domain.model.CompleteRevisionResult
import lat.palm.hifzmate.domain.model.CreateRevisionResult
import lat.palm.hifzmate.domain.model.RevisionError
import lat.palm.hifzmate.domain.model.RevisionInterval
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.QuranReader
import lat.palm.hifzmate.domain.repository.RevisionRepository
import lat.palm.hifzmate.domain.usecase.CompleteRevisionUseCase
import lat.palm.hifzmate.domain.usecase.CreateRevisionPlanUseCase
import lat.palm.hifzmate.ui.common.ArabicText

enum class RevisionRowKind { OVERDUE, TODAY, UPCOMING, DONE }

data class RevisionRowUi(
    val id: Long,
    val startAyahId: Int,
    val endAyahId: Int,
    val ranges: List<SurahAyahRange>,
    val scheduledDate: LocalDate,
    val stage: Int,
    val kind: RevisionRowKind
)

data class RevisionListUi(
    val pending: List<RevisionRowUi>,
    val done: List<RevisionRowUi>
)

sealed class RevisionEvent {
    data class Created(val count: Int) : RevisionEvent()
    object Completed : RevisionEvent()
    data class Rejected(val error: RevisionError) : RevisionEvent()
    /** Surah/ayat yang diketik tidak ada. */
    data class AyahMissing(val surahId: Int, val ayahNumber: Int) : RevisionEvent()
    data class Failed(val message: String) : RevisionEvent()
}

class RevisionViewModel(
    private val createRevisionPlanUseCase: CreateRevisionPlanUseCase,
    private val completeRevisionUseCase: CompleteRevisionUseCase,
    private val revisionRepository: RevisionRepository,
    private val quranReader: QuranReader,
    private val sessionRangeFormatter: SessionRangeFormatter,
    private val clock: Clock,
    private val currentUserId: suspend () -> Long
) : ViewModel() {

    private val _list = MutableLiveData<RevisionListUi>()
    val list: LiveData<RevisionListUi> = _list

    private val _event = MutableLiveData<RevisionEvent?>()
    val event: LiveData<RevisionEvent?> = _event

    init {
        refresh()
    }

    fun clearEvent() {
        _event.value = null
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                val userId = currentUserId()
                val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
                val pending = revisionRepository.getPending(userId).map {
                    val kind = when {
                        it.scheduledDate.isBefore(today) -> RevisionRowKind.OVERDUE
                        it.scheduledDate == today -> RevisionRowKind.TODAY
                        else -> RevisionRowKind.UPCOMING
                    }
                    RevisionRowUi(it.id, it.startAyahId, it.endAyahId, ranges(it.startAyahId, it.endAyahId), it.scheduledDate, it.stage, kind)
                }
                val done = revisionRepository.getDone(userId, DONE_LIMIT).map {
                    RevisionRowUi(
                        it.id, it.startAyahId, it.endAyahId, ranges(it.startAyahId, it.endAyahId),
                        it.scheduledDate, it.stage, RevisionRowKind.DONE
                    )
                }
                _list.postValue(RevisionListUi(pending, done))
            } catch (e: Exception) {
                _event.postValue(RevisionEvent.Failed(e.message ?: "Gagal memuat murajaah"))
            }
        }
    }

    fun create(
        startSurah: Int,
        startAyah: Int,
        endSurah: Int,
        endAyah: Int,
        intervals: Set<RevisionInterval>
    ) {
        viewModelScope.launch {
            try {
                val startId = quranReader.findAyahId(startSurah, startAyah)
                    ?: return@launch _event.postValue(RevisionEvent.AyahMissing(startSurah, startAyah))
                val endId = quranReader.findAyahId(endSurah, endAyah)
                    ?: return@launch _event.postValue(RevisionEvent.AyahMissing(endSurah, endAyah))
                when (val r = createRevisionPlanUseCase(startId, endId, intervals)) {
                    is CreateRevisionResult.Created -> {
                        _event.postValue(RevisionEvent.Created(r.items.size))
                        refresh()
                    }
                    is CreateRevisionResult.Rejected -> _event.postValue(RevisionEvent.Rejected(r.error))
                }
            } catch (e: Exception) {
                _event.postValue(RevisionEvent.Failed(e.message ?: "Gagal membuat murajaah"))
            }
        }
    }

    fun complete(revisionId: Long) {
        viewModelScope.launch {
            try {
                when (val r = completeRevisionUseCase(revisionId)) {
                    is CompleteRevisionResult.Completed -> {
                        _event.postValue(RevisionEvent.Completed)
                        refresh()
                    }
                    is CompleteRevisionResult.Rejected -> {
                        _event.postValue(RevisionEvent.Rejected(r.error))
                        refresh()
                    }
                }
            } catch (e: Exception) {
                _event.postValue(RevisionEvent.Failed(e.message ?: "Gagal menyimpan"))
            }
        }
    }

    /** Teks Arab rentang ayat (dengan nomor ayat) untuk dibaca saat murajaah; kosong bila gagal. */
    suspend fun textFor(startAyahId: Int, endAyahId: Int): String =
        try {
            ArabicText.format(quranReader.getAyahsInRange(startAyahId, endAyahId))
        } catch (e: Exception) {
            ""
        }

    private suspend fun ranges(startId: Int, endId: Int): List<SurahAyahRange> =
        try {
            sessionRangeFormatter.toRanges(startId, endId)
        } catch (e: Exception) {
            emptyList()
        }

    private companion object {
        const val DONE_LIMIT = 30
    }
}
