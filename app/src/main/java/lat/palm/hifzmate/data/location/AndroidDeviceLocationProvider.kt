package lat.palm.hifzmate.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlin.coroutines.resume
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import lat.palm.hifzmate.domain.model.DeviceLocationResult
import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.repository.DeviceLocationProvider

private const val TAG = "HifzMateGps"

/**
 * Lokasi lewat LocationManager bawaan Android (tanpa Google Play Services).
 * Urutan: GPS dan jaringan bersamaan (yang pertama dipakai) -> lokasi terakhir yang diketahui.
 * Nama kota diambil dari Geocoder bila tersedia (butuh internet); bila gagal, nama kota null.
 * Zona waktu = zona waktu perangkat.
 */
class AndroidDeviceLocationProvider(context: Context) : DeviceLocationProvider {

    private val appContext = context.applicationContext
    private val manager: LocationManager? = appContext.getSystemService(LocationManager::class.java)

    override fun hasPermission(): Boolean =
        granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    override suspend fun getCurrentLocation(): DeviceLocationResult {
        if (!hasPermission()) return DeviceLocationResult.PermissionDenied
        val lm = manager ?: return DeviceLocationResult.Failed("LocationManager tidak tersedia")

        return try {
            val gpsOn = enabled(lm, LocationManager.GPS_PROVIDER)
            val netOn = enabled(lm, LocationManager.NETWORK_PROVIDER)
            if (!gpsOn && !netOn) return DeviceLocationResult.ProviderDisabled

            // GPS dan jaringan dicoba bersamaan; yang pertama memberi lokasi dipakai.
            // (Dulu berurutan: GPS 15 dtk lalu jaringan 8 dtk, sehingga di dalam ruangan sering gagal.)
            val providers = buildList {
                if (gpsOn && granted(Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
                if (netOn) add(LocationManager.NETWORK_PROVIDER)
            }
            var location: Location? = withTimeoutOrNull(FRESH_TIMEOUT_MS) { firstFix(lm, providers) }
            if (location == null) location = lastKnown(lm)
            if (location == null) return DeviceLocationResult.Timeout

            val city = cityName(location.latitude, location.longitude)
            DeviceLocationResult.Found(
                GeoLocation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    zoneId = ZoneId.systemDefault(),
                    cityName = city
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            DeviceLocationResult.PermissionDenied
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mengambil lokasi", e)
            DeviceLocationResult.Failed(e.message ?: "Gagal mengambil lokasi")
        }
    }

    /** Fix pertama yang berhasil dari [providers] yang dijalankan paralel; null bila semuanya gagal. */
    private suspend fun firstFix(lm: LocationManager, providers: List<String>): Location? =
        coroutineScope {
            val jobs = providers.map { async { fresh(lm, it) } }
            val pending = jobs.toMutableList()
            var result: Location? = null
            while (pending.isNotEmpty() && result == null) {
                val (done, value) = select<Pair<Deferred<Location?>, Location?>> {
                    pending.forEach { d -> d.onAwait { d to it } }
                }
                pending.remove(done)
                result = value
            }
            jobs.forEach { it.cancel() }
            result
        }

    private fun enabled(lm: LocationManager, provider: String): Boolean =
        try {
            lm.isProviderEnabled(provider)
        } catch (e: Exception) {
            false
        }

    @SuppressLint("MissingPermission")
    private fun lastKnown(lm: LocationManager): Location? =
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { p ->
                try {
                    lm.getLastKnownLocation(p)
                } catch (e: Exception) {
                    null
                }
            }
            .maxByOrNull { it.time }

    /** Satu fix baru dari [provider]; dibatalkan bersih bila coroutine dibatalkan atau waktu habis. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun fresh(lm: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(appContext)) { loc ->
                    if (cont.isActive) cont.resume(loc)
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (cont.isActive) cont.resume(location)
                    }

                    @Deprecated("Diperlukan untuk API lama")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                cont.invokeOnCancellation { lm.removeUpdates(listener) }
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        }

    /** Reverse geocoding terbaik-usaha; null bila tidak ada layanan, tidak ada internet, atau waktu habis. */
    @Suppress("DEPRECATION")
    private suspend fun cityName(lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        return try {
            withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
                val geocoder = Geocoder(appContext, Locale("id", "ID"))
                if (Build.VERSION.SDK_INT >= 33) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<android.location.Address>) {
                                val a = addresses.firstOrNull()
                                if (cont.isActive) cont.resume(a?.let { pickCityName(it.locality, it.subAdminArea, it.adminArea) })
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                            ?.let { pickCityName(it.locality, it.subAdminArea, it.adminArea) }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val FRESH_TIMEOUT_MS = 25_000L
        const val GEOCODE_TIMEOUT_MS = 5_000L
    }
}
