package lat.palm.hifzmate.domain.repository

import lat.palm.hifzmate.domain.model.PrayerCorrections

/** Penyimpan koreksi menit salat. Sinkron karena kecil dan dibaca saat menghitung jadwal. */
interface PrayerCorrectionStore {

    fun get(): PrayerCorrections

    fun save(corrections: PrayerCorrections)
}
