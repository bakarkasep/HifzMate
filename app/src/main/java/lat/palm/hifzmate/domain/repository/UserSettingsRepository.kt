package lat.palm.hifzmate.domain.repository

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.UserSettings

interface UserSettingsRepository {

    suspend fun get(): UserSettings

    suspend fun saveLocation(l: GeoLocation)

    suspend fun saveMethod(key: String)
}