package net.prototux.aare

import android.app.Application

class AareApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        // If Android killed Mereview while Phone Screen had changed wm size/density,
        // recover the saved display values as soon as the app process comes back.
        net.prototux.aare.mirror.PhoneScreenDisplayProfile.recover(this)
        DiagLog.init(this)
    }

    companion object {
        lateinit var instance: AareApp
            private set
    }
}
