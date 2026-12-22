package lat.palm.hifzmate.data.system

import java.time.Instant
import lat.palm.hifzmate.domain.repository.Clock

/** Jam sistem sungguhan. Nama berbeda dari android.os.SystemClock agar tidak tertukar. */
class SystemTimeClock : Clock {
    override fun now(): Instant = Instant.now()
}
