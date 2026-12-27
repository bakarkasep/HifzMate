package lat.palm.hifzmate.ui.schedule

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.Outcome
import lat.palm.hifzmate.domain.model.PrayerKey
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.model.ScheduleError
import lat.palm.hifzmate.domain.model.ScheduleKind
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.ReminderScheduleRepository
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.domain.usecase.ManageReminderScheduleUseCase
import lat.palm.hifzmate.ui.common.UiState

data class ScheduleUiData(
    val hasActiveGoal: Boolean = false,
    val location: GeoLocation? = null,
    val subuh: ReminderSchedule? = null,
    val isya: ReminderSchedule? = null,
    val custom: ReminderSchedule? = null,
    val allDisabledWarning: Boolean = false
)

sealed interface ScheduleActionEvent {
    object Saved : ScheduleActionEvent
    object Restored : ScheduleActionEvent
    data class Error(val code: ScheduleError) : ScheduleActionEvent
    /** Kesalahan tak terduga; penyebab asli ada di logcat (tag HifzMateSchedule). */
    object Failed : ScheduleActionEvent
}

class ScheduleViewModel(
    private val manageReminderScheduleUseCase: ManageReminderScheduleUseCase,
    private val reminderScheduleRepository: ReminderScheduleRepository,
    private val userSettingsRepository: UserSettingsRepository,
    private val goalRepository: GoalRepository
) : ViewModel() {

    private val _uiState = MutableLiveData<UiState<ScheduleUiData>>(UiState.Loading)
    val uiState: LiveData<UiState<ScheduleUiData>> = _uiState

    private val errorHandler = CoroutineExceptionHandler { _, e ->
        Log.e("HifzMateSchedule", "Kesalahan tak terduga pada layar Jadwal", e)
        _actionEvent.postValue(ScheduleActionEvent.Failed)
    }

    private val _actionEvent = MutableLiveData<ScheduleActionEvent?>()
    val actionEvent: LiveData<ScheduleActionEvent?> = _actionEvent

    private var activeGoalId: Long? = null
    private var currentLocation: GeoLocation? = null

    init {
        loadSchedules()
    }

    fun loadSchedules() {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            try {
                currentLocation = userSettingsRepository.get().location
                val goal = goalRepository.getActive()
                activeGoalId = goal?.id
                if (goal == null) {
                    _uiState.postValue(
                        UiState.Success(
                            ScheduleUiData(
                                hasActiveGoal = false,
                                location = currentLocation
                            )
                        )
                    )
                    return@launch
                }

                reminderScheduleRepository.observeByGoal(goal.id)
                    .catch { e ->
                        _uiState.postValue(UiState.Error(e.message ?: "Gagal memuat jadwal"))
                    }
                    .collect { list ->
                        _uiState.postValue(UiState.Success(mapSchedulesToUi(list)))
                    }
            } catch (e: Exception) {
                _uiState.postValue(UiState.Error(e.message ?: "Gagal memuat jadwal"))
            }
        }
    }

    private fun mapSchedulesToUi(schedules: List<ReminderSchedule>): ScheduleUiData {
        val subuh = schedules.find {
            it.kind == ScheduleKind.PRAYER_BASED && it.prayerKey == PrayerKey.FAJR
        }
        val isya = schedules.find {
            it.kind == ScheduleKind.PRAYER_BASED && it.prayerKey == PrayerKey.ISHA
        }
        val custom = schedules.find {
            it.id != subuh?.id && it.id != isya?.id
        }
        val allOff = schedules.isNotEmpty() && schedules.none { it.isEnabled }
        return ScheduleUiData(
            hasActiveGoal = true,
            location = currentLocation,
            subuh = subuh,
            isya = isya,
            custom = custom,
            allDisabledWarning = allOff
        )
    }

    fun saveLocation(location: GeoLocation) {
        viewModelScope.launch(errorHandler) {
            userSettingsRepository.saveLocation(location)
            currentLocation = location
            val existing = (_uiState.value as? UiState.Success)?.data
            if (existing != null) {
                _uiState.postValue(UiState.Success(existing.copy(location = location)))
            }
        }
    }

    fun setScheduleEnabled(schedule: ReminderSchedule?, enabled: Boolean) {
        val goalId = activeGoalId ?: return
        val target = schedule ?: return
        viewModelScope.launch(errorHandler) {
            when (val res = manageReminderScheduleUseCase.setEnabled(goalId, target.id, enabled)) {
                is Outcome.Success -> _actionEvent.postValue(ScheduleActionEvent.Saved)
                is Outcome.Failure -> _actionEvent.postValue(ScheduleActionEvent.Error(res.code))
            }
        }
    }

    fun restoreDefaults() {
        val goalId = activeGoalId ?: return
        viewModelScope.launch(errorHandler) {
            when (val res = manageReminderScheduleUseCase.restoreDefaults(goalId)) {
                is Outcome.Success -> _actionEvent.postValue(ScheduleActionEvent.Restored)
                is Outcome.Failure -> _actionEvent.postValue(ScheduleActionEvent.Error(res.code))
            }
        }
    }

    fun clearEvent() {
        _actionEvent.value = null
    }
}
