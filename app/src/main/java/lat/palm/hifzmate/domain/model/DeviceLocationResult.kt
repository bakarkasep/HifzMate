package lat.palm.hifzmate.domain.model

/** Hasil mengambil lokasi perangkat. Setiap kegagalan punya jenis sendiri agar UI bisa menjelaskan. */
sealed interface DeviceLocationResult {
    data class Found(val location: GeoLocation) : DeviceLocationResult
    object PermissionDenied : DeviceLocationResult
    /** GPS/penyedia lokasi mati di pengaturan perangkat. */
    object ProviderDisabled : DeviceLocationResult
    object Timeout : DeviceLocationResult
    data class Failed(val message: String) : DeviceLocationResult
}
