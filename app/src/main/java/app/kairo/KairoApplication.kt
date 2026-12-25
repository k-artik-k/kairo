package app.kairo

import android.app.Application
import app.kairo.core.notifications.KairoNotificationHelper
import app.kairo.di.KairoAppContainer

class KairoApplication : Application() {

    lateinit var container: KairoAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = KairoAppContainer(this)
        KairoNotificationHelper.ensureChannels(this)
    }
}
