package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.MethodParams
import lat.palm.hifzmate.domain.model.PrayerTimes
import java.time.LocalDate

interface PrayerTimeCalculator {

    fun calculate(
        date: LocalDate,
        location: GeoLocation,
        method: MethodParams
    ): PrayerTimes
}