
package lat.palm.hifzmate

import android.app.Application

class HifzMateApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
