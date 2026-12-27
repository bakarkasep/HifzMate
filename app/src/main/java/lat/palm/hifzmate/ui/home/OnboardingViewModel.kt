package lat.palm.hifzmate.ui.home

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.repository.UserSettingsRepository

/** Menyimpan nama dan lokasi yang diisi pada layar sambutan. Keduanya boleh dilewati. */
class OnboardingViewModel(
    private val userSettingsRepository: UserSettingsRepository,
    private val loadDisplayName: suspend () -> String?,
    private val saveDisplayName: suspend (String?) -> Unit
) : ViewModel() {

    private val _name = MutableLiveData<String?>()
    val name: LiveData<String?> = _name

    private val _location = MutableLiveData<GeoLocation?>()
    val location: LiveData<GeoLocation?> = _location

    init {
        viewModelScope.launch {
            runCatching {
                _name.postValue(loadDisplayName())
                _location.postValue(userSettingsRepository.get().location)
            }
        }
    }

    fun saveName(value: String?) {
        val clean = value?.trim()?.ifBlank { null }
        viewModelScope.launch {
            runCatching { saveDisplayName(clean) }
            _name.postValue(clean)
        }
    }

    fun saveLocation(location: GeoLocation) {
        viewModelScope.launch {
            runCatching { userSettingsRepository.saveLocation(location) }
            _location.postValue(location)
        }
    }
}
