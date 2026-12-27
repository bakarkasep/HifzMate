package lat.palm.hifzmate.ui.target

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.ChangeGoalResult
import lat.palm.hifzmate.domain.model.CreateGoalResult
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.GoalPlanRequest
import lat.palm.hifzmate.domain.model.GoalPlanResult
import lat.palm.hifzmate.domain.model.RangeResult
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.QuranReader
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.domain.usecase.ChangeGoalUseCase
import lat.palm.hifzmate.domain.usecase.CreateGoalUseCase

sealed interface TargetResultState {
    object Idle : TargetResultState
    object Loading : TargetResultState
    data class Created(val goalId: Long) : TargetResultState
    data class Changed(val newGoalId: Long) : TargetResultState
    data class RequiresConfirmation(
        val title: String,
        val request: GoalPlanRequest,
        val preview: GoalPlanResult.Ready
    ) : TargetResultState
    data class RequiresChangeConfirmation(
        val preview: ChangeGoalResult.Preview
    ) : TargetResultState
    object LocationRequired : TargetResultState
    data class PlanRejected(val result: GoalPlanResult) : TargetResultState
    data class FieldError(val field: TargetField, val messageResOrText: TargetErrorMessage) : TargetResultState
    data class Error(val messageRes: TargetErrorMessage) : TargetResultState
}

enum class TargetField {
    TITLE, SURAH, AYAH_START, AYAH_END, START_UNIT, END_UNIT
}

sealed interface TargetErrorMessage {
    data class Res(val resId: Int) : TargetErrorMessage
    data class SurahMaxAyah(val surahNum: Int, val maxAyah: Int) : TargetErrorMessage
    data class Text(val value: String) : TargetErrorMessage
}

enum class TargetMode { JUZ, PAGE, SURAH }

class TargetViewModel(
    private val createGoalUseCase: CreateGoalUseCase,
    private val changeGoalUseCase: ChangeGoalUseCase,
    private val userSettingsRepository: UserSettingsRepository,
    private val quranReader: QuranReader,
    private val goalRepository: GoalRepository,
    private val clock: Clock,
    private val currentUserId: suspend () -> Long
) : ViewModel() {

    /**
     * Penjaga terakhir: exception tak terduga (database, alarm, dsb.) tidak boleh mematikan aplikasi.
     * Penyebab asli dicatat ke logcat dengan tag "HifzMateTarget".
     */
    private val errorHandler = CoroutineExceptionHandler { _, e ->
        Log.e("HifzMateTarget", "Kesalahan tak terduga pada layar Target", e)
        _targetState.postValue(
            TargetResultState.Error(
                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_unexpected)
            )
        )
    }

    private val _targetState = MutableLiveData<TargetResultState>(TargetResultState.Idle)
    val targetState: LiveData<TargetResultState> = _targetState

    private val _currentLocation = MutableLiveData<GeoLocation?>()
    val currentLocation: LiveData<GeoLocation?> = _currentLocation

    init {
        loadLocation()
    }

    fun loadLocation() {
        viewModelScope.launch(errorHandler) {
            _currentLocation.postValue(userSettingsRepository.get().location)
        }
    }

    fun saveLocation(location: GeoLocation) {
        viewModelScope.launch(errorHandler) {
            userSettingsRepository.saveLocation(location)
            _currentLocation.postValue(location)
        }
    }

    fun resetState() {
        _targetState.value = TargetResultState.Idle
    }

    fun submitTarget(
        title: String,
        mode: TargetMode,
        firstValue: Int,
        secondValue: Int,
        surahNumber: Int?,
        durationMonths: Int,
        capacity: Double
    ) {
        viewModelScope.launch(errorHandler) {
            _targetState.value = TargetResultState.Loading
            val settings = userSettingsRepository.get()
            val location = settings.location
            if (location == null) {
                _targetState.postValue(TargetResultState.LocationRequired)
                return@launch
            }

            val range: RangeResult.Valid = when (mode) {
                TargetMode.JUZ -> {
                    val startId = quranReader.getFirstAyahIdOfJuz(firstValue)
                    val endId = quranReader.getLastAyahIdOfJuz(secondValue)
                    if (startId == null || endId == null || startId > endId) {
                        _targetState.postValue(
                            TargetResultState.Error(
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.error_invalid_range)
                            )
                        )
                        return@launch
                    }
                    RangeResult.Valid(startId, endId)
                }
                TargetMode.PAGE -> {
                    val startId = quranReader.getFirstAyahIdFromPage(firstValue)
                    val endId = quranReader.getLastAyahIdUpToPage(secondValue)
                    if (startId == null || endId == null || startId > endId) {
                        _targetState.postValue(
                            TargetResultState.Error(
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.error_invalid_range)
                            )
                        )
                        return@launch
                    }
                    RangeResult.Valid(startId, endId)
                }
                TargetMode.SURAH -> {
                    val surah = surahNumber ?: return@launch
                    val maxAyah = quranReader.getSurahAyahCount(surah)
                    if (maxAyah == null) {
                        _targetState.postValue(
                            TargetResultState.FieldError(
                                TargetField.SURAH,
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_surah)
                            )
                        )
                        return@launch
                    }
                    if (firstValue > maxAyah) {
                        _targetState.postValue(
                            TargetResultState.FieldError(
                                TargetField.AYAH_START,
                                TargetErrorMessage.SurahMaxAyah(surah, maxAyah)
                            )
                        )
                        return@launch
                    }
                    if (secondValue > maxAyah) {
                        _targetState.postValue(
                            TargetResultState.FieldError(
                                TargetField.AYAH_END,
                                TargetErrorMessage.SurahMaxAyah(surah, maxAyah)
                            )
                        )
                        return@launch
                    }
                    val startId = quranReader.findAyahId(surah, firstValue)
                    val endId = quranReader.findAyahId(surah, secondValue)
                    if (startId == null || endId == null || startId > endId) {
                        _targetState.postValue(
                            TargetResultState.Error(
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.error_ayah_not_found)
                            )
                        )
                        return@launch
                    }
                    RangeResult.Valid(startId, endId)
                }
            }

            val startDate = clock.now().atZone(location.zoneId).toLocalDate()
            val deadlineDate = startDate.plusMonths(durationMonths.toLong())
            val request = GoalPlanRequest(
                userId = currentUserId(),
                range = range,
                startDate = startDate,
                deadlineDate = deadlineDate,
                capacityPerSession = capacity,
                schedules = null
            )

            val activeGoal = goalRepository.getActive()
            if (activeGoal != null) {
                when (val previewRes = changeGoalUseCase.preview(activeGoal.id, title, request)) {
                    is ChangeGoalResult.Preview -> {
                        _targetState.postValue(TargetResultState.RequiresChangeConfirmation(previewRes))
                    }
                    is ChangeGoalResult.PreviewRejected -> {
                        _targetState.postValue(TargetResultState.PlanRejected(previewRes.result))
                    }
                    is ChangeGoalResult.EmptyTitle -> {
                        _targetState.postValue(
                            TargetResultState.FieldError(
                                TargetField.TITLE,
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_empty_title)
                            )
                        )
                    }
                    is ChangeGoalResult.GoalNotFound -> {
                        _targetState.postValue(
                            TargetResultState.Error(
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_goal_not_found)
                            )
                        )
                    }
                    is ChangeGoalResult.GoalNotActive -> {
                        _targetState.postValue(
                            TargetResultState.Error(
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_goal_not_active)
                            )
                        )
                    }
                    is ChangeGoalResult.Changed -> {
                        _targetState.postValue(TargetResultState.Changed(previewRes.newGoalId))
                    }
                    is ChangeGoalResult.PreviewChanged -> {
                        _targetState.postValue(TargetResultState.RequiresChangeConfirmation(previewRes.updatedPreview))
                    }
                    is ChangeGoalResult.ConfirmationRequired -> {
                        _targetState.postValue(
                            TargetResultState.Error(
                                TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_confirmation_required)
                            )
                        )
                    }
                }
            } else {
                executeCreateGoal(title, request, acceptWarnings = false)
            }
        }
    }

    fun confirmCreateGoal(title: String, request: GoalPlanRequest) {
        viewModelScope.launch(errorHandler) {
            _targetState.value = TargetResultState.Loading
            executeCreateGoal(title, request, acceptWarnings = true)
        }
    }

    fun confirmChangeGoal(preview: ChangeGoalResult.Preview) {
        viewModelScope.launch(errorHandler) {
            _targetState.value = TargetResultState.Loading
            when (val res = changeGoalUseCase.confirm(preview, confirmed = true)) {
                is ChangeGoalResult.Changed -> {
                    _targetState.postValue(TargetResultState.Changed(res.newGoalId))
                }
                is ChangeGoalResult.PreviewChanged -> {
                    _targetState.postValue(TargetResultState.RequiresChangeConfirmation(res.updatedPreview))
                }
                is ChangeGoalResult.PreviewRejected -> {
                    _targetState.postValue(TargetResultState.PlanRejected(res.result))
                }
                is ChangeGoalResult.GoalNotFound -> {
                    _targetState.postValue(
                        TargetResultState.Error(
                            TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_goal_not_found)
                        )
                    )
                }
                is ChangeGoalResult.GoalNotActive -> {
                    _targetState.postValue(
                        TargetResultState.Error(
                            TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_goal_not_active)
                        )
                    )
                }
                is ChangeGoalResult.ConfirmationRequired -> {
                    _targetState.postValue(
                        TargetResultState.Error(
                            TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_confirmation_required)
                        )
                    )
                }
                is ChangeGoalResult.EmptyTitle -> {
                    _targetState.postValue(
                        TargetResultState.FieldError(
                            TargetField.TITLE,
                            TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_empty_title)
                        )
                    )
                }
                is ChangeGoalResult.Preview -> {
                    _targetState.postValue(TargetResultState.RequiresChangeConfirmation(res))
                }
            }
        }
    }

    private suspend fun executeCreateGoal(
        title: String,
        request: GoalPlanRequest,
        acceptWarnings: Boolean
    ) {
        when (val result = createGoalUseCase(title, request, acceptWarnings)) {
            is CreateGoalResult.Created -> {
                _targetState.postValue(TargetResultState.Created(result.goalId))
            }
            is CreateGoalResult.RequiresConfirmation -> {
                _targetState.postValue(
                    TargetResultState.RequiresConfirmation(title, request, result.preview)
                )
            }
            is CreateGoalResult.PreviewRejected -> {
                _targetState.postValue(TargetResultState.PlanRejected(result.result))
            }
            is CreateGoalResult.ActiveGoalExists -> {
                _targetState.postValue(
                    TargetResultState.Error(
                        TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_active_exists)
                    )
                )
            }
            is CreateGoalResult.EmptyTitle -> {
                _targetState.postValue(
                    TargetResultState.FieldError(
                        TargetField.TITLE,
                        TargetErrorMessage.Res(lat.palm.hifzmate.R.string.target_err_empty_title)
                    )
                )
            }
        }
    }
}
