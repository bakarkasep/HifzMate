package lat.palm.hifzmate.ui.common

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import lat.palm.hifzmate.R

/**
 * Efek suara lembut di dalam aplikasi (bukan notifikasi). Dua nada pendek di res/raw:
 * chime hangat (layar syukur) dan ketukan halus (aksi kecil). Mengikuti saklar "Efek suara"
 * di Profil, dan tidak berbunyi saat ponsel dalam mode senyap atau getar.
 */
object SoundEffects {
    enum class Sfx { CHIME, TAP }

    private const val PREFS = "hifzmate_prefs"
    private const val KEY_ENABLED = "sfx_enabled"

    private var pool: SoundPool? = null
    private val soundIds = HashMap<Sfx, Int>()
    private val loadedIds = HashSet<Int>()

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Memuat nada lebih awal (dipanggil saat aplikasi dibuka) supaya bunyi pertama tidak terlambat. */
    @Synchronized
    fun preload(context: Context) {
        if (pool != null || !isEnabled(context)) return
        val app = context.applicationContext
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sp = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attrs).build()
        sp.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) synchronized(this) { loadedIds.add(id) }
        }
        soundIds[Sfx.CHIME] = sp.load(app, R.raw.sfx_chime_warm, 1)
        soundIds[Sfx.TAP] = sp.load(app, R.raw.sfx_tap_soft, 1)
        pool = sp
    }

    @Synchronized
    fun play(context: Context, sfx: Sfx) {
        if (!isEnabled(context)) return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        preload(context)
        val id = soundIds[sfx] ?: return
        if (id !in loadedIds) return
        val volume = if (sfx == Sfx.CHIME) 0.7f else 0.5f
        pool?.play(id, volume, volume, 1, 0, 1f)
    }
}
