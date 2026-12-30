package lat.palm.hifzmate.data.user.repository

import android.content.Context
import lat.palm.hifzmate.domain.model.PrayerCorrections
import lat.palm.hifzmate.domain.repository.PrayerCorrectionStore

/** Koreksi disimpan di SharedPreferences agar tidak perlu mengubah skema Room. */
class SharedPrefsPrayerCorrectionStore(context: Context) : PrayerCorrectionStore {

    private val prefs =
        context.applicationContext.getSharedPreferences("hifzmate_prayer", Context.MODE_PRIVATE)

    override fun get(): PrayerCorrections = PrayerCorrections(
        fajr = prefs.getInt("fajr", 0),
        dhuhr = prefs.getInt("dhuhr", 0),
        maghrib = prefs.getInt("maghrib", 0),
        isha = prefs.getInt("isha", 0),
        asr = prefs.getInt("asr", 0)
    ).clamped()

    override fun save(corrections: PrayerCorrections) {
        val c = corrections.clamped()
        prefs.edit()
            .putInt("fajr", c.fajr)
            .putInt("dhuhr", c.dhuhr)
            .putInt("maghrib", c.maghrib)
            .putInt("isha", c.isha)
            .putInt("asr", c.asr)
            .apply()
    }
}
