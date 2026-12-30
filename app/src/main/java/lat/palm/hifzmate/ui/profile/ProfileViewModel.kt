package lat.palm.hifzmate.ui.profile

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.PrayerCorrections
import lat.palm.hifzmate.domain.model.PrayerTimes
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.ui.common.UiState
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ProfileUiModel(
    val displayName: String?,
    val cityName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val prayerMethodKey: String,
    val corrections: PrayerCorrections = PrayerCorrections()
)

/**
 * Profil lewat UserSettingsRepository (lokasi, metode waktu salat). Nama tampilan belum punya
 * API repository, jadi diberikan sebagai lambda dari AppContainer; layar tidak menyentuh DAO.
 * Metode waktu salat hanya KEMENAG yang didukung domain, jadi tidak diubah dari sini.
 */
class ProfileViewModel(
    private val userSettingsRepository: UserSettingsRepository,
    private val loadDisplayName: suspend () -> String?,
    private val saveDisplayName: suspend (String?) -> Unit,
    private val loadCorrections: () -> PrayerCorrections = { PrayerCorrections() },
    /** Menyimpan koreksi lalu menghitung ulang rencana semua target aktif. */
    private val saveCorrections: suspend (PrayerCorrections) -> Unit = {},
    private val previewTimes: (GeoLocation, PrayerCorrections) -> PrayerTimes? = { _, _ -> null }
) : ViewModel() {

    private val _prayerPreview = MutableLiveData<String?>()
    /** Jam salat hari ini menurut hitungan aplikasi (dengan koreksi); null bila lokasi belum ada. */
    val prayerPreview: LiveData<String?> = _prayerPreview

    private val _correctionsSaved = MutableLiveData<Boolean?>()
    val correctionsSaved: LiveData<Boolean?> = _correctionsSaved

    private var lastLocation: GeoLocation? = null

    private val _profileState = MutableLiveData<UiState<ProfileUiModel>>()
    val profileState: LiveData<UiState<ProfileUiModel>> = _profileState

    private val _saveSuccess = MutableLiveData<Boolean>()
    val saveSuccess: LiveData<Boolean> = _saveSuccess

    init {
        loadProfile()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _profileState.value = UiState.Loading
            runCatching {
                val settings = userSettingsRepository.get()
                lastLocation = settings.location
                ProfileUiModel(
                    displayName = loadDisplayName(),
                    cityName = settings.location?.cityName,
                    latitude = settings.location?.latitude,
                    longitude = settings.location?.longitude,
                    prayerMethodKey = settings.prayerMethodKey,
                    corrections = loadCorrections()
                )
            }.onSuccess { _profileState.value = UiState.Success(it) }
                .onFailure { _profileState.value = UiState.Error(it.message ?: "Gagal memuat profil") }
        }
    }

    /** Koordinat (jika diisi) harus lengkap: latitude dan longitude. Lokasi kosong tidak mengubah lokasi tersimpan. */
    fun saveProfile(
        displayName: String?,
        cityName: String?,
        latitude: Double?,
        longitude: Double?
    ) {
        viewModelScope.launch {
            runCatching {
                saveDisplayName(displayName?.trim()?.ifBlank { null })
                if (latitude != null && longitude != null) {
                    val currentZone = userSettingsRepository.get().location?.zoneId
                    userSettingsRepository.saveLocation(
                        GeoLocation(
                            latitude = latitude,
                            longitude = longitude,
                            zoneId = currentZone ?: ZoneId.systemDefault(),
                            cityName = cityName?.trim()?.ifBlank { null }
                        )
                    )
                }
            }.onSuccess {
                _saveSuccess.value = true
                loadProfile()
            }.onFailure {
                _profileState.value = UiState.Error(it.message ?: "Gagal menyimpan profil")
                _saveSuccess.value = false
            }
        }
    }

    fun updatePreview(corrections: PrayerCorrections) {
        val loc = lastLocation
        if (loc == null) {
            _prayerPreview.value = null
            return
        }
        val times = runCatching { previewTimes(loc, corrections) }.getOrNull()
        if (times == null) {
            _prayerPreview.value = null
            return
        }
        val fmt = DateTimeFormatter.ofPattern("HH:mm").withZone(loc.zoneId)
        _prayerPreview.value = buildString {
            append("Subuh ").append(fmt.format(times.fajr))
            append(" • Dzuhur ").append(fmt.format(times.dhuhr))
            times.asr?.let { append(" • Ashar ").append(fmt.format(it)) }
            times.maghrib?.let { append(" • Maghrib ").append(fmt.format(it)) }
            append(" • Isya ").append(fmt.format(times.isha))
        }
    }

    fun saveCorrectionValues(corrections: PrayerCorrections) {
        viewModelScope.launch {
            runCatching { saveCorrections(corrections.clamped()) }
                .onSuccess { _correctionsSaved.value = true }
                .onFailure { _correctionsSaved.value = false }
        }
    }

    fun clearCorrectionsEvent() {
        _correctionsSaved.value = null
    }
}
