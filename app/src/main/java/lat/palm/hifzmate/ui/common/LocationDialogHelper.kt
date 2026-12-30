package lat.palm.hifzmate.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.domain.model.DeviceLocationResult
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.DialogLocationBinding
import lat.palm.hifzmate.domain.model.GeoLocation
import java.time.ZoneId

object LocationDialogHelper {

    fun show(
        context: Context,
        current: GeoLocation?,
        onSave: (GeoLocation) -> Unit
    ) {
        val binding = DialogLocationBinding.inflate(LayoutInflater.from(context))
        current?.let { loc ->
            binding.etCityName.setText(loc.cityName)
            binding.etLatitude.setText(loc.latitude.toString())
            binding.etLongitude.setText(loc.longitude.toString())
            binding.etZoneId.setText(loc.zoneId.id)
        } ?: run {
            binding.etZoneId.setText(ZoneId.systemDefault().id)
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.location_dialog_title)
            .setView(binding.root)
            .setNegativeButton(R.string.location_dialog_cancel, null)
            .setPositiveButton(R.string.location_dialog_save, null)
            .create()

        setupGps(context, binding, dialog)

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                var valid = true

                val city = binding.etCityName.text?.toString()?.trim().orEmpty()
                if (city.isEmpty()) {
                    binding.tilCityName.error = context.getString(R.string.location_err_city)
                    valid = false
                } else {
                    binding.tilCityName.error = null
                }

                val lat = binding.etLatitude.text?.toString()?.trim()?.toDoubleOrNull()
                if (lat == null || lat !in -90.0..90.0) {
                    binding.tilLatitude.error = context.getString(R.string.location_err_lat)
                    valid = false
                } else {
                    binding.tilLatitude.error = null
                }

                val lon = binding.etLongitude.text?.toString()?.trim()?.toDoubleOrNull()
                if (lon == null || lon !in -180.0..180.0) {
                    binding.tilLongitude.error = context.getString(R.string.location_err_lon)
                    valid = false
                } else {
                    binding.tilLongitude.error = null
                }

                val zoneStr = binding.etZoneId.text?.toString()?.trim().orEmpty()
                val zoneId = runCatching { ZoneId.of(zoneStr) }.getOrNull()
                if (zoneId == null) {
                    binding.tilZoneId.error = context.getString(R.string.location_err_zone)
                    valid = false
                } else {
                    binding.tilZoneId.error = null
                }

                if (valid && lat != null && lon != null && zoneId != null) {
                    onSave(
                        GeoLocation(
                            latitude = lat,
                            longitude = lon,
                            zoneId = zoneId,
                            cityName = city
                        )
                    )
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    /** Tombol "Gunakan lokasi saya": minta izin bila perlu, ambil lokasi, isi kolom (belum disimpan). */
    private fun setupGps(context: Context, binding: DialogLocationBinding, dialog: AlertDialog) {
        val activity = findActivity(context)
        val provider = (context.applicationContext as? HifzMateApp)?.container?.deviceLocationProvider
        val owner = activity as? LifecycleOwner
        if (provider == null || owner == null) {
            binding.btnUseGps.visibility = View.GONE
            binding.tvGpsStatus.visibility = View.GONE
            return
        }

        fun setStatus(resId: Int) = binding.tvGpsStatus.setText(resId)

        fun fetch() {
            binding.btnUseGps.isEnabled = false
            setStatus(R.string.location_gps_searching)
            owner.lifecycleScope.launch {
                val result = provider.getCurrentLocation()
                if (!dialog.isShowing) return@launch
                binding.btnUseGps.isEnabled = true
                when (result) {
                    is DeviceLocationResult.Found -> {
                        val loc = result.location
                        binding.etLatitude.setText(String.format(java.util.Locale.US, "%.6f", loc.latitude))
                        binding.etLongitude.setText(String.format(java.util.Locale.US, "%.6f", loc.longitude))
                        binding.etZoneId.setText(loc.zoneId.id)
                        binding.btnOpenLocationSettings.visibility = View.GONE
                        if (loc.cityName != null) {
                            binding.etCityName.setText(loc.cityName)
                            setStatus(R.string.location_gps_found)
                        } else {
                            // Geocoder sering tidak tersedia; kota tidak boleh menghalangi penyimpanan.
                            if (binding.etCityName.text.isNullOrBlank()) {
                                binding.etCityName.setText(R.string.location_default_city)
                            }
                            setStatus(R.string.location_gps_found_no_city)
                        }
                    }
                    is DeviceLocationResult.PermissionDenied -> setStatus(R.string.location_gps_denied)
                    is DeviceLocationResult.ProviderDisabled -> {
                        setStatus(R.string.location_gps_disabled)
                        binding.btnOpenLocationSettings.visibility = View.VISIBLE
                    }
                    is DeviceLocationResult.Timeout -> setStatus(R.string.location_gps_timeout)
                    is DeviceLocationResult.Failed -> setStatus(R.string.location_gps_failed)
                }
            }
        }

        binding.btnOpenLocationSettings.setOnClickListener {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }

        binding.btnUseGps.setOnClickListener {
            if (provider.hasPermission()) {
                fetch()
            } else {
                val requester = activity as? LocationPermissionRequester
                if (requester == null) {
                    setStatus(R.string.location_gps_denied)
                } else {
                    requester.requestLocationPermission { granted ->
                        if (!dialog.isShowing) return@requestLocationPermission
                        if (granted) fetch() else setStatus(R.string.location_gps_denied)
                    }
                }
            }
        }
    }
}
