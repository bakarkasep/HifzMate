package lat.palm.hifzmate.domain.model

import java.time.ZoneId

data class GeoLocation(
    val latitude: Double,
    val longitude: Double,
    val zoneId: ZoneId,
    val cityName: String?
)