package lat.palm.hifzmate.domain.logic

import lat.palm.hifzmate.domain.model.GeoLocation
import lat.palm.hifzmate.domain.model.MethodParams
import lat.palm.hifzmate.domain.model.PrayerTimes

import java.time.LocalDate

class FakePrayerTimeCalculator :
    PrayerTimeCalculator {

    var callCount = 0
        private set

    override fun calculate(
        date: LocalDate,
        location: GeoLocation,
        method: MethodParams
    ): PrayerTimes {

        callCount++

        val zone = location.zoneId

        return PrayerTimes(

            fajr = date
                .atTime(4, 30)
                .atZone(zone)
                .toInstant(),

            dhuhr = date
                .atTime(12, 0)
                .atZone(zone)
                .toInstant(),

            isha = date
                .atTime(19, 30)
                .atZone(zone)
                .toInstant()
        )
    }
}