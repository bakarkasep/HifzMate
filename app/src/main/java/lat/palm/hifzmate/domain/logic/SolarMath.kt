package lat.palm.hifzmate.domain.logic

import java.time.LocalDate

internal object SolarMath {

    private fun sind(x: Double): Double =
        Math.sin(Math.toRadians(x))

    private fun cosd(x: Double): Double =
        Math.cos(Math.toRadians(x))

    private fun fixAngle(a: Double): Double =
        ((a % 360) + 360) % 360

    private fun fixHour(h: Double): Double =
        ((h % 24) + 24) % 24

    fun julianDayNoon(date: LocalDate): Double {

        return date.toEpochDay() + 2440587.5 + 0.5
    }

    fun solar(
        jdNoon: Double
    ): Pair<Double, Double> {

        val d = jdNoon - 2451545.0

        val g = fixAngle(
            357.529 + 0.98560028 * d
        )

        val q = fixAngle(
            280.459 + 0.98564736 * d
        )

        val l = fixAngle(
            q + 1.915 * sind(g) +
                    0.020 * sind(2 * g)
        )

        val e = 23.439 - 0.00000036 * d

        val ra = fixHour(
            Math.toDegrees(
                Math.atan2(
                    cosd(e) * sind(l),
                    cosd(l)
                )
            ) / 15.0
        )

        val decl = Math.toDegrees(
            Math.asin(sind(e) * sind(l))
        )

        var eqt = q / 15.0 - ra

        eqt = ((eqt + 12) % 24 + 24) % 24 - 12

        return decl to eqt
    }

    fun hourAngle(
        angle: Double,
        lat: Double,
        decl: Double
    ): Double {

        return Math.toDegrees(
            Math.acos(
                (-sind(angle) -
                        sind(lat) * sind(decl)) /
                        (cosd(lat) * cosd(decl))
            )
        ) / 15.0
    }
}