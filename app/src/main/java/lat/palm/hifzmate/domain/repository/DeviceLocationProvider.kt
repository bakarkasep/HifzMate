package lat.palm.hifzmate.domain.repository

import lat.palm.hifzmate.domain.model.DeviceLocationResult

/** Lokasi perangkat (GPS). Implementasi Android ada di data/location. */
interface DeviceLocationProvider {

    fun hasPermission(): Boolean

    /** Tidak melempar exception; semua kegagalan dikembalikan sebagai [DeviceLocationResult]. */
    suspend fun getCurrentLocation(): DeviceLocationResult
}
