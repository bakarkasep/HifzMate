package lat.palm.hifzmate.data.user.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lat.palm.hifzmate.data.user.dao.UserProfileDao
import lat.palm.hifzmate.data.user.entity.UserProfileEntity
import lat.palm.hifzmate.data.user.mapper.toMillis
import lat.palm.hifzmate.data.user.mapper.toSettings
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.UserSettings
import lat.palm.hifzmate.domain.repository.Clock
import lat.palm.hifzmate.domain.repository.UserSettingsRepository

/**
 * Pengaturan pengguna disimpan di satu baris user_profile. Bila baris itu belum ada, dibuat
 * otomatis (metode waktu salat bawaan KEMENAG, lokasi kosong).
 */
class RoomUserSettingsRepository(
    private val userProfileDao: UserProfileDao,
    private val clock: Clock
) : UserSettingsRepository {

    // Mencegah dua pemanggilan bersamaan membuat dua baris profil.
    private val profileLock = Mutex()

    override suspend fun get(): UserSettings = ensureProfile().toSettings()

    override suspend fun saveLocation(l: GeoLocation) {
        val profile = ensureProfile()
        userProfileDao.update(
            profile.copy(
                cityName = l.cityName,
                latitude = l.latitude,
                longitude = l.longitude,
                timezoneId = l.zoneId.id,
                updatedAt = clock.now().toMillis()
            )
        )
    }

    override suspend fun saveMethod(key: String) {
        val profile = ensureProfile()
        userProfileDao.update(
            profile.copy(prayerMethod = key, updatedAt = clock.now().toMillis())
        )
    }

    /** Id profil tunggal; dibuat bila belum ada. Dipakai pemanggil yang butuh userId. */
    suspend fun currentUserId(): Long = ensureProfile().id

    private suspend fun ensureProfile(): UserProfileEntity = profileLock.withLock {
        userProfileDao.getProfile()?.let { return@withLock it }
        val now = clock.now().toMillis()
        val fresh = UserProfileEntity(createdAt = now, updatedAt = now)
        val id = userProfileDao.insert(fresh)
        fresh.copy(id = id)
    }
}
