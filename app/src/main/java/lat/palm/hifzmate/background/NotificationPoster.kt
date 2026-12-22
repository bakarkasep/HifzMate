package lat.palm.hifzmate.background

import lat.palm.hifzmate.domain.model.MemorizationSession
import lat.palm.hifzmate.domain.model.SurahAyahRange

/** Penampil notifikasi (implementasi nyata: NotificationHelper). Dipisah agar handler bisa diuji. */
interface NotificationPoster {
    /**
     * Tampilkan pengingat sesi. Judul = schedule_label sesi; isi = surah dan rentang ayat.
     * @param ranges rentang per surah; kosong bila gagal dihitung (isi cadangan dipakai)
     * @return true bila notifikasi benar-benar ditampilkan, false bila tidak (izin ditolak, dll.)
     */
    fun postSessionReminder(session: MemorizationSession, ranges: List<SurahAyahRange>): Boolean

    /** Notifikasi "Target Selesai" (kanal kedua). @return true bila tampil. */
    fun postGoalCompleted(goalTitle: String): Boolean
}
