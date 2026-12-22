
package lat.palm.hifzmate

import android.app.Application
import lat.palm.hifzmate.background.BackgroundWork
import lat.palm.hifzmate.background.NotificationHelper

class HifzMateApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // PP-3: kanal notifikasi dan pekerjaan harian (keduanya aman dipanggil berulang)
        NotificationHelper.createChannels(this)
        BackgroundWork.registerDaily(this)
    }
}
