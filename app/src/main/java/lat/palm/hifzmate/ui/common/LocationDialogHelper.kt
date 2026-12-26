package lat.palm.hifzmate.ui.common

import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import lat.palm.hifzmate.domain.model.GeoLocation
import java.time.ZoneId

object LocationDialogHelper {
    fun show(
        context: Context,
        current: GeoLocation?,
        onSaved: (GeoLocation) -> Unit
    ) {
        val padding = (16 * context.resources.displayMetrics.density).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, 0)
        }

        val etCity = EditText(context).apply {
            hint = "Kota (opsional)"
            setText(current?.cityName.orEmpty())
        }
        val etLat = EditText(context).apply {
            hint = "Latitude (contoh: -6.2088)"
            setText(current?.latitude?.toString().orEmpty())
        }
        val etLon = EditText(context).apply {
            hint = "Longitude (contoh: 106.8456)"
            setText(current?.longitude?.toString().orEmpty())
        }

        container.addView(etCity)
        container.addView(etLat)
        container.addView(etLon)

        AlertDialog.Builder(context)
            .setTitle("Atur Lokasi")
            .setView(container)
            .setPositiveButton("Simpan") { _, _ ->
                val lat = etLat.text.toString().trim().toDoubleOrNull()
                val lon = etLon.text.toString().trim().toDoubleOrNull()
                if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                    Toast.makeText(context, "Koordinat tidak valid", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val city = etCity.text.toString().trim().ifEmpty { null }
                onSaved(
                    GeoLocation(
                        latitude = lat,
                        longitude = lon,
                        zoneId = current?.zoneId ?: ZoneId.systemDefault(),
                        cityName = city
                    )
                )
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
