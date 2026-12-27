package lat.palm.hifzmate.data.location

/** Memilih nama kota dari hasil geocoder: kota/kecamatan lebih dulu, lalu kabupaten, lalu provinsi. */
internal fun pickCityName(locality: String?, subAdminArea: String?, adminArea: String?): String? =
    listOf(locality, subAdminArea, adminArea)
        .firstOrNull { !it.isNullOrBlank() }
        ?.trim()
