
package lat.palm.hifzmate

import android.app.Application
import lat.palm.hifzmate.background.BackgroundWork
import lat.palm.hifzmate.background.NotificationHelper
import lat.palm.hifzmate.ui.common.SoundEffects
import lat.palm.hifzmate.ui.common.ThemeMode

class HifzMateApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        ThemeMode.apply(ThemeMode.load(this))
        container = AppContainer(this)

        // PP-3: kanal notifikasi dan pekerjaan harian (keduanya aman dipanggil berulang)
        NotificationHelper.createChannels(this)
        SoundEffects.preload(this)
        BackgroundWork.registerDaily(this)
        BackgroundWork.registerRevisionDaily(this)
    }
}
