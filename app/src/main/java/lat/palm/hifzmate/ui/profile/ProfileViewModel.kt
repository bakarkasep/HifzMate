package lat.palm.hifzmate.ui.profile

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.repository.UserSettingsRepository
import lat.palm.hifzmate.ui.common.UiState
import java.time.ZoneId

data class ProfileUiModel(
    val displayName: String?,
    val cityName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val prayerMethodKey: String
)

/**
 * Profil lewat UserSettingsRepository (lokasi, metode waktu salat). Nama tampilan belum punya
 * API repository, jadi diberikan sebagai lambda dari AppContainer; layar tidak menyentuh DAO.
 * Metode waktu salat hanya KEMENAG yang didukung domain, jadi tidak diubah dari sini.
 */
class ProfileViewModel(
    private val userSettingsRepository: UserSettingsRepository,
    private val loadDisplayName: suspend () -> String?,
    private val saveDisplayName: suspend (String?) -> Unit
) : ViewModel() {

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
                ProfileUiModel(
                    displayName = loadDisplayName(),
                    cityName = settings.location?.cityName,
                    latitude = settings.location?.latitude,
                    longitude = settings.location?.longitude,
                    prayerMethodKey = settings.prayerMethodKey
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
}
