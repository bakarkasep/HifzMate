package lat.palm.hifzmate.ui.profile

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.data.user.dao.UserProfileDao
import lat.palm.hifzmate.data.user.entity.UserProfileEntity
import lat.palm.hifzmate.ui.common.UiState
import java.time.ZoneId

class ProfileViewModel(
    private val userProfileDao: UserProfileDao
) : ViewModel() {

    private val _profileState = MutableLiveData<UiState<UserProfileEntity?>>()
    val profileState: LiveData<UiState<UserProfileEntity?>> = _profileState

    private val _saveSuccess = MutableLiveData<Boolean>()
    val saveSuccess: LiveData<Boolean> = _saveSuccess

    private var currentProfile: UserProfileEntity? = null

    init {
        loadProfile()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _profileState.value = UiState.Loading
            runCatching {
                userProfileDao.getProfile()
            }.onSuccess { profile ->
                currentProfile = profile
                _profileState.value = UiState.Success(profile)
            }.onFailure { e ->
                _profileState.value = UiState.Error(e.message ?: "Gagal memuat profil")
            }
        }
    }

    fun saveProfile(
        displayName: String?,
        cityName: String?,
        latitude: Double?,
        longitude: Double?,
        prayerMethod: String
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val method = prayerMethod.ifBlank { "KEMENAG" }
            val existing = currentProfile
            runCatching {
                if (existing == null) {
                    val entity = UserProfileEntity(
                        displayName = displayName?.ifBlank { null },
                        cityName = cityName?.ifBlank { null },
                        latitude = latitude,
                        longitude = longitude,
                        timezoneId = ZoneId.systemDefault().id,
                        prayerMethod = method,
                        createdAt = now,
                        updatedAt = now
                    )
                    val newId = userProfileDao.insert(entity)
                    entity.copy(id = newId)
                } else {
                    val updated = existing.copy(
                        displayName = displayName?.ifBlank { null },
                        cityName = cityName?.ifBlank { null },
                        latitude = latitude,
                        longitude = longitude,
                        timezoneId = existing.timezoneId ?: ZoneId.systemDefault().id,
                        prayerMethod = method,
                        updatedAt = now
                    )
                    userProfileDao.update(updated)
                    updated
                }
            }.onSuccess { saved ->
                currentProfile = saved
                _profileState.value = UiState.Success(saved)
                _saveSuccess.value = true
            }.onFailure { e ->
                _profileState.value = UiState.Error(e.message ?: "Gagal menyimpan profil")
                _saveSuccess.value = false
            }
        }
    }
}
