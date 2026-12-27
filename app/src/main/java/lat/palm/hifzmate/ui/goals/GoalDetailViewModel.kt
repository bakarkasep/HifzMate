package lat.palm.hifzmate.ui.goals

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.logic.TargetSchedules
import lat.palm.hifzmate.domain.logic.SessionRangeFormatter
import lat.palm.hifzmate.domain.model.DashboardState
import lat.palm.hifzmate.domain.model.DeleteGoalResult
import lat.palm.hifzmate.domain.model.GoalStatus
import lat.palm.hifzmate.domain.model.Outcome
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.ScheduleError
import lat.palm.hifzmate.domain.model.SurahAyahRange
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduleRepository
import lat.palm.hifzmate.domain.repository.SessionRepository
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.domain.usecase.DeleteGoalUseCase
import lat.palm.hifzmate.domain.usecase.GetDashboardStateUseCase
import lat.palm.hifzmate.domain.usecase.ManageReminderScheduleUseCase
import lat.palm.hifzmate.domain.usecase.RecalculatePlanUseCase

data class ScheduleRowUi(val id: Long, val label: String, val enabled: Boolean)

data class SessionRowUi(
    val id: Long,
    val dateText: String,
    val slotLabel: String,
    val ranges: List<SurahAyahRange>
)

data class GoalDetailUi(
    val goalId: Long,
    val title: String,
    val deadlineText: String,
    val progressPercent: Int,
    val masteredAyahCount: Int,
    val totalAyahCount: Int,
    val remainingAyahCount: Int,
    val schedules: List<ScheduleRowUi>,
    val sessions: List<SessionRowUi>,
    val needsLocation: Boolean
)

sealed interface GoalDetailEvent {
    object Deleted : GoalDetailEvent
    object Gone : GoalDetailEvent
    object Recalculated : GoalDetailEvent
    object Failed : GoalDetailEvent
    data class ScheduleRejected(val code: ScheduleError) : GoalDetailEvent
}

/** Detail satu target: ringkasan, jadwal pengingat milik target ini, sesi berikutnya, hapus. */
class GoalDetailViewModel(
    private val goalRepository: GoalRepository,
    private val sessionRepository: SessionRepository,
    private val reminderScheduleRepository: ReminderScheduleRepository,
    private val userSettingsRepository: UserSettingsRepository,
    private val getDashboardStateUseCase: GetDashboardStateUseCase,
    private val manageReminderScheduleUseCase: ManageReminderScheduleUseCase,
    private val recalculatePlanUseCase: RecalculatePlanUseCase,
    private val deleteGoalUseCase: DeleteGoalUseCase,
    private val sessionRangeFormatter: SessionRangeFormatter,
    private val clock: Clock
) : ViewModel() {

    private val _state = MutableLiveData<GoalDetailUi?>()
    val state: LiveData<GoalDetailUi?> = _state

    private val _event = MutableLiveData<GoalDetailEvent?>()
    val event: LiveData<GoalDetailEvent?> = _event

    private var goalId: Long = -1L

    fun load(id: Long) {
        goalId = id
        reload()
    }

    fun clearEvent() {
        _event.value = null
    }

    private fun reload() {
        val id = goalId
        viewModelScope.launch {
            try {
                val goal = goalRepository.getById(id)
                if (goal == null || goal.status != GoalStatus.ACTIVE) {
                    _event.postValue(GoalDetailEvent.Gone)
                    return@launch
                }

                val ready = getDashboardStateUseCase.forAllActive()
                    .filterIsInstance<DashboardState.Ready>()
                    .firstOrNull { it.goal.id == id }

                val schedules = reminderScheduleRepository.getAll(id)
                    .filter { it.deletedAt == null }
                val location = userSettingsRepository.get().location

                val now = clock.now()
                val sessions = sessionRepository.getNextSessions(now, limit = 300)
                    .filter { it.goalId == id }
                    .take(7)
                    .map { s ->
                        SessionRowUi(
                            id = s.id,
                            dateText = s.sessionDate.toString(),
                            slotLabel = s.scheduleLabel,
                            ranges = sessionRangeFormatter.toRanges(s.startAyahId, s.endAyahId)
                        )
                    }

                _state.postValue(
                    GoalDetailUi(
                        goalId = id,
                        title = goal.title,
                        deadlineText = goal.deadlineDate.toString(),
                        progressPercent = ready?.progressPercent?.toInt() ?: 0,
                        masteredAyahCount = ready?.masteredAyahCount ?: 0,
                        totalAyahCount = ready?.totalAyah ?: goal.totalAyah,
                        remainingAyahCount = ready?.remainingAyahCount ?: goal.totalAyah,
                        schedules = schedules.map { ScheduleRowUi(it.id, it.label, it.isEnabled) },
                        sessions = sessions,
                        needsLocation = location == null && TargetSchedules.needsLocation(schedules)
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Gagal memuat detail target $id", e)
                _event.postValue(GoalDetailEvent.Failed)
            }
        }
    }

    fun setScheduleEnabled(scheduleId: Long, enabled: Boolean) = scheduleAction {
        manageReminderScheduleUseCase.setEnabled(goalId, scheduleId, enabled)
    }

    fun addSchedule(draft: ReminderSchedule) = scheduleAction {
        manageReminderScheduleUseCase.add(goalId, draft)
    }

    fun removeSchedule(scheduleId: Long) = scheduleAction {
        manageReminderScheduleUseCase.delete(goalId, scheduleId)
    }

    private fun scheduleAction(block: suspend () -> Outcome<ScheduleError>) {
        viewModelScope.launch {
            try {
                when (val res = block()) {
                    is Outcome.Success -> Unit
                    is Outcome.Failure -> _event.postValue(GoalDetailEvent.ScheduleRejected(res.code))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Gagal mengubah jadwal target $goalId", e)
                _event.postValue(GoalDetailEvent.Failed)
            }
            reload()
        }
    }

    fun recalculate() {
        viewModelScope.launch {
            try {
                recalculatePlanUseCase(goalId)
                _event.postValue(GoalDetailEvent.Recalculated)
            } catch (e: Exception) {
                Log.e(TAG, "Gagal menghitung ulang target $goalId", e)
                _event.postValue(GoalDetailEvent.Failed)
            }
            reload()
        }
    }

    fun deleteGoal() {
        viewModelScope.launch {
            try {
                when (deleteGoalUseCase(goalId)) {
                    is DeleteGoalResult.Deleted -> _event.postValue(GoalDetailEvent.Deleted)
                    else -> _event.postValue(GoalDetailEvent.Gone)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Gagal menghapus target $goalId", e)
                _event.postValue(GoalDetailEvent.Failed)
            }
        }
    }

    private companion object {
        const val TAG = "HifzMateGoal"
    }
}
