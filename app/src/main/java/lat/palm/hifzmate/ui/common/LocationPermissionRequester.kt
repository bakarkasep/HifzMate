package lat.palm.hifzmate.ui.common

/** Diimplementasikan Activity agar dialog/fragment bisa meminta izin lokasi tanpa mendaftar launcher sendiri. */
interface LocationPermissionRequester {
    fun requestLocationPermission(onResult: (granted: Boolean) -> Unit)
}
