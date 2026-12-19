package lat.palm.hifzmate.domain.repository

import java.time.Instant

interface Clock {

    fun now(): Instant
}