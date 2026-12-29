package lat.palm.hifzmate.ui.stats

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.DashboardState
import lat.palm.hifzmate.domain.model.ProgressEvent
import lat.palm.hifzmate.domain.model.ProgressEventType
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.ProgressRepository
import lat.palm.hifzmate.domain.repository.RevisionRepository
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.ui.common.UiState

/** Rincian satu target di layar Statistik. */
data class GoalStatRow(
    val title: String,
    val masteredAyahCount: Int,
    val totalAyahCount: Int,
    val progressPercent: Int
)

data class StatsUiModel(
    val hasGoal: Boolean,
    val masteredAyahCount: Int,
    val remainingAyahCount: Int,
    val overdue: Int,
    val today: Int,
    val upcoming: Int,
    val done: Int,
    /** Hari berturut-turut (sampai hari ini atau kemarin) dengan ayat baru dikuasai. */
    val streakDays: Int = 0,
    val bestStreakDays: Int = 0,
    /** Persen sesi selesai dalam 30 hari terakhir; null bila belum ada sesi yang dilaporkan/terlewat. */
    val completionPercent: Int? = null,
    /** Ayat baru dikuasai per hari, Senin sampai Minggu pekan ini (7 nilai). */
    val weekAyah: List<Int> = List(7) { 0 },
    val todayIndexInWeek: Int = 0,
    val goals: List<GoalStatRow> = emptyList()
)

class StatsViewModel(
    private val getDashboardStateUseCase: GetDashboardStateUseCase,
    private val revisionRepository: RevisionRepository,
    private val clock: Clock,
    private val currentUserId: suspend () -> Long,
    private val progressRepository: ProgressRepository? = null
) : ViewModel() {

    private val _state = MutableLiveData<UiState<StatsUiModel>>()
    val state: LiveData<UiState<StatsUiModel>> = _state

    fun load() {
        _state.value = UiState.Loading
        viewModelScope.launch {
            try {
                val ready = getDashboardStateUseCase.forAllActive()
                    .filterIsInstance<DashboardState.Ready>()
                val userId = currentUserId()
                val zone = ZoneId.systemDefault()
                val today = clock.now().atZone(zone).toLocalDate()
                val pending = revisionRepository.getPending(userId)

                // Pelengkap: kegagalan membaca riwayat tidak boleh menggagalkan seluruh layar.
                val events: List<ProgressEvent> = runCatching {
                    ready.flatMap { progressRepository?.getByGoal(it.goal.id).orEmpty() }
                }.getOrDefault(emptyList())

                val ayahPerDay = HashMap<LocalDate, Int>()
                for (e in events) {
                    if (e.type == ProgressEventType.SESSION_REPORTED || e.type == ProgressEventType.REPORT_CORRECTED) {
                        val d = e.eventAt.atZone(zone).toLocalDate()
                        ayahPerDay[d] = (ayahPerDay[d] ?: 0) + e.newAyahDelta
                    }
                }
                val activeDays = ayahPerDay.filterValues { it > 0 }.keys

                var streak = 0
                var cursor = if (today in activeDays) today else today.minusDays(1)
                while (cursor in activeDays) {
                    streak++
                    cursor = cursor.minusDays(1)
                }
                var best = 0
                var run = 0
                var prev: LocalDate? = null
                for (d in activeDays.sorted()) {
                    run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
                    if (run > best) best = run
                    prev = d
                }

                val since = today.minusDays(29)
                var completed = 0
                var notCompleted = 0
                for (e in events) {
                    val d = e.eventAt.atZone(zone).toLocalDate()
                    if (d.isBefore(since) || d.isAfter(today)) continue
                    when (e.type) {
                        ProgressEventType.SESSION_REPORTED ->
                            if (e.newStatus == "COMPLETED") completed++ else notCompleted++
                        ProgressEventType.SESSION_MISSED -> notCompleted++
                        else -> Unit
                    }
                }
                val total = completed + notCompleted
                val completion = if (total == 0) null else completed * 100 / total

                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val week = List(7) { i -> (ayahPerDay[monday.plusDays(i.toLong())] ?: 0).coerceAtLeast(0) }

                _state.postValue(
                    UiState.Success(
                        StatsUiModel(
                            hasGoal = ready.isNotEmpty(),
                            masteredAyahCount = ready.sumOf { it.masteredAyahCount },
                            remainingAyahCount = ready.sumOf { it.remainingAyahCount },
                            overdue = pending.count { it.scheduledDate.isBefore(today) },
                            today = pending.count { it.scheduledDate == today },
                            upcoming = pending.count { it.scheduledDate.isAfter(today) },
                            done = revisionRepository.getDone(userId, Int.MAX_VALUE).size,
                            streakDays = streak,
                            bestStreakDays = best,
                            completionPercent = completion,
                            weekAyah = week,
                            todayIndexInWeek = today.dayOfWeek.value - 1,
                            goals = ready.map {
                                GoalStatRow(
                                    title = it.goal.title,
                                    masteredAyahCount = it.masteredAyahCount,
                                    totalAyahCount = it.totalAyah,
                                    progressPercent = it.progressPercent.toInt()
                                )
                            }
                        )
                    )
                )
            } catch (e: Exception) {
                _state.postValue(UiState.Error(e.message ?: "Gagal memuat statistik"))
            }
        }
    }
}
