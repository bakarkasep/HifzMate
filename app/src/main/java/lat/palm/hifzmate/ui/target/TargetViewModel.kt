package lat.palm.hifzmate.ui.target

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.logic.TargetSchedules
import lat.palm.hifzmate.domain.model.ChangeGoalResult
import lat.palm.hifzmate.domain.model.CreateGoalError
import lat.palm.hifzmate.domain.model.CreateGoalResult
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.GoalPlanRequest
import lat.palm.hifzmate.domain.model.GoalPlanResult
import lat.palm.hifzmate.domain.model.PlanWarning
import lat.palm.hifzmate.domain.model.RangeResult
import lat.palm.hifzmate.domain.model.ReminderSchedule
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.GoalRepository
import lat.palm.hifzmate.domain.repository.QuranReader
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.domain.usecase.CalculatePlanUseCase
import lat.palm.hifzmate.domain.usecase.ChangeGoalUseCase
import lat.palm.hifzmate.domain.usecase.CreateGoalUseCase
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
    TITLE, SURAH, AYAH_START, AYAH_END
}

sealed interface TargetErrorMessage {
    data class Res(val resId: Int) : TargetErrorMessage
    data class SurahMaxAyah(val surahNum: Int, val maxAyah: Int) : TargetErrorMessage
    data class Text(val value: String) : TargetErrorMessage
}

/** Cara menentukan rentang hafalan di form Target. */
enum class TargetMode { SURAH, JUZ }

/** Pilihan waktu hafalan pada form Target. */
enum class TargetTimeChoice { SUBUH, MAGHRIB, BOTH, CUSTOM }

/** Isian form Target (satu layar). */
data class TargetFormInput(
    val startSurah: Int,
    val startAyah: Int,
    val endSurah: Int,
    val endAyah: Int,
    val deadline: LocalDate,
    val timeChoice: TargetTimeChoice,
    /** Menit dalam sehari (0..1439), dipakai bila [timeChoice] = CUSTOM. */
    val customMinutes: List<Int> = emptyList(),
    /** Mode rentang; bila JUZ, [startJuz]..[endJuz] dipakai dan isian surah/ayat diabaikan. */
    val mode: TargetMode = TargetMode.SURAH,
    val startJuz: Int = 1,
    val endJuz: Int = 1
)

/** Pratinjau rencana yang tampil langsung di bawah form. */
sealed interface TargetPreviewState {
    object None : TargetPreviewState
    data class Ready(
        val ayahCount: Int,
        val sessionCount: Int,
        val averagePages: Double,
        val maxPages: Double,
        val firstSessionAt: Instant?,
        val zone: ZoneId,
        val warnings: List<PlanWarning>
    ) : TargetPreviewState
    data class Rejected(val result: GoalPlanResult) : TargetPreviewState
    data class Invalid(val message: TargetErrorMessage) : TargetPreviewState
}

class TargetViewModel(
    private val createGoalUseCase: CreateGoalUseCase,
    private val changeGoalUseCase: ChangeGoalUseCase,
    private val calculatePlanUseCase: CalculatePlanUseCase,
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

    private val _preview = MutableLiveData<TargetPreviewState>(TargetPreviewState.None)
    val preview: LiveData<TargetPreviewState> = _preview

    private val _currentLocation = MutableLiveData<GeoLocation?>()
    val currentLocation: LiveData<GeoLocation?> = _currentLocation

    private var previewJob: Job? = null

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

    private fun rejectedState(result: GoalPlanResult): TargetResultState =
        if (result is GoalPlanResult.Rejected &&
            result.code == CreateGoalError.LOCATION_REQUIRED
        ) {
            TargetResultState.LocationRequired
        } else {
            TargetResultState.PlanRejected(result)
        }

    private sealed interface Built {
        data class Ok(val request: GoalPlanRequest) : Built
        data class Bad(val message: TargetErrorMessage, val field: TargetField?) : Built
    }

    private fun res(id: Int) = TargetErrorMessage.Res(id)

    /** Memvalidasi isian form lalu membentuk permintaan rencana (belum menyimpan apa pun). */
    private suspend fun build(input: TargetFormInput): Built {

        // Rentang ayat: mode Juz memakai pemetaan juz di database Quran; mode Surah memakai surah+ayat.
        val (startId, endId) = if (input.mode == TargetMode.JUZ) {
            if (input.startJuz !in 1..30 || input.endJuz !in 1..30) {
                return Built.Bad(res(lat.palm.hifzmate.R.string.target_form_err_juz), null)
            }
            if (input.startJuz > input.endJuz) {
                return Built.Bad(res(lat.palm.hifzmate.R.string.target_form_err_juz_order), null)
            }
            val first = quranReader.getFirstAyahIdOfJuz(input.startJuz)
            val last = quranReader.getLastAyahIdOfJuz(input.endJuz)
            if (first == null || last == null) {
                return Built.Bad(res(lat.palm.hifzmate.R.string.error_ayah_not_found), null)
            }
            first to last
        } else {
            run {
                val startMax = quranReader.getSurahAyahCount(input.startSurah)
                    ?: return Built.Bad(res(lat.palm.hifzmate.R.string.target_err_surah), TargetField.SURAH)
                val endMax = quranReader.getSurahAyahCount(input.endSurah)
                    ?: return Built.Bad(res(lat.palm.hifzmate.R.string.target_err_surah), TargetField.SURAH)

                if (input.startAyah !in 1..startMax) {
                    return Built.Bad(
                        TargetErrorMessage.SurahMaxAyah(input.startSurah, startMax),
                        TargetField.AYAH_START
                    )
                }
                if (input.endAyah !in 1..endMax) {
                    return Built.Bad(
                        TargetErrorMessage.SurahMaxAyah(input.endSurah, endMax),
                        TargetField.AYAH_END
                    )
                }

                val startId = quranReader.findAyahId(input.startSurah, input.startAyah)
                val endId = quranReader.findAyahId(input.endSurah, input.endAyah)

                if (startId == null || endId == null) {
                    return Built.Bad(res(lat.palm.hifzmate.R.string.error_ayah_not_found), null)
                }
                if (startId > endId) {
                    return Built.Bad(res(lat.palm.hifzmate.R.string.target_form_err_order), TargetField.AYAH_END)
                }
                startId to endId
            }
        }
        val schedules: List<ReminderSchedule> = when (input.timeChoice) {
            TargetTimeChoice.SUBUH -> listOf(TargetSchedules.subuh())
            TargetTimeChoice.MAGHRIB -> listOf(TargetSchedules.maghrib())
            TargetTimeChoice.BOTH -> listOf(TargetSchedules.subuh(), TargetSchedules.maghrib())
            TargetTimeChoice.CUSTOM -> input.customMinutes
                .filter { it in 0..1439 }
                .distinct()
                .sorted()
                .map { TargetSchedules.freeHour(it) }
        }

        if (schedules.isEmpty()) {
            return Built.Bad(res(lat.palm.hifzmate.R.string.target_form_err_no_time), null)
        }

        val zone = userSettingsRepository.get().location?.zoneId ?: ZoneId.systemDefault()
        val startDate = clock.now().atZone(zone).toLocalDate()

        return Built.Ok(
            GoalPlanRequest(
                userId = currentUserId(),
                range = RangeResult.Valid(startId, endId),
                startDate = startDate,
                deadlineDate = input.deadline,
                capacityPerSession = null,
                schedules = schedules
            )
        )
    }

    /** Pesan bila target baru tidak boleh dibuat (batas jumlah atau ayat tumpang tindih); null bila boleh. */
    private suspend fun blockedMessage(request: GoalPlanRequest): String? {
        val active = goalRepository.getAllActive()
        if (active.size >= CreateGoalUseCase.MAX_ACTIVE_GOALS) {
            return "Target aktif sudah ${CreateGoalUseCase.MAX_ACTIVE_GOALS}. Hapus salah satu dulu."
        }
        val range = request.range as? RangeResult.Valid ?: return null
        val clash = active.firstOrNull {
            range.startId <= it.endAyahId && it.startAyahId <= range.endId
        } ?: return null
        return "Ayat ini sudah ada di target \"${clash.title}\". Pilih ayat yang lain."
    }

    /** Menghitung pratinjau (tanpa menyimpan) setiap isian berubah; panggilan beruntun dibatalkan. */
    fun updatePreview(input: TargetFormInput) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch(errorHandler) {
            delay(250)

            val request = when (val built = build(input)) {
                is Built.Bad -> {
                    _preview.postValue(TargetPreviewState.Invalid(built.message))
                    return@launch
                }
                is Built.Ok -> built.request
            }

            val blocked = blockedMessage(request)
            if (blocked != null) {
                _preview.postValue(TargetPreviewState.Invalid(TargetErrorMessage.Text(blocked)))
                return@launch
            }

            val result: GoalPlanResult = calculatePlanUseCase(request)

            when (result) {
                is GoalPlanResult.Ready -> {
                    val zone = userSettingsRepository.get().location?.zoneId
                        ?: ZoneId.systemDefault()
                    _preview.postValue(
                        TargetPreviewState.Ready(
                            ayahCount = result.remainingAyahCount,
                            sessionCount = result.sessionCount,
                            averagePages = result.averagePagesPerSession,
                            maxPages = result.maxPagesPerSession,
                            firstSessionAt = result.plan.assignments
                                .firstOrNull()?.first?.scheduledAt,
                            zone = zone,
                            warnings = result.plan.warnings
                        )
                    )
                }
                else -> _preview.postValue(TargetPreviewState.Rejected(result))
            }
        }
    }

    fun submitTarget(title: String, input: TargetFormInput) {
        viewModelScope.launch(errorHandler) {
            _targetState.value = TargetResultState.Loading

            val request = when (val built = build(input)) {
                is Built.Bad -> {
                    _targetState.postValue(
                        if (built.field != null) {
                            TargetResultState.FieldError(built.field, built.message)
                        } else {
                            TargetResultState.Error(built.message)
                        }
                    )
                    return@launch
                }
                is Built.Ok -> built.request
            }

            executeCreateGoal(title, request, acceptWarnings = false)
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
                    _targetState.postValue(rejectedState(res.result))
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
                _targetState.postValue(rejectedState(result.result))
            }
            is CreateGoalResult.RangeOverlaps -> {
                _targetState.postValue(
                    TargetResultState.Error(
                        TargetErrorMessage.Text(
                            "Ayat ini sudah ada di target \"${result.goalTitle}\". Pilih ayat yang lain."
                        )
                    )
                )
            }
            is CreateGoalResult.TooManyActiveGoals -> {
                _targetState.postValue(
                    TargetResultState.Error(
                        TargetErrorMessage.Text(
                            "Target aktif sudah ${result.max}. Hapus salah satu dulu."
                        )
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
