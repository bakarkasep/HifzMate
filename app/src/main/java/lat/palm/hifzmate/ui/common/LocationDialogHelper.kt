package lat.palm.hifzmate.ui.common

import android.content.Context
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
}
