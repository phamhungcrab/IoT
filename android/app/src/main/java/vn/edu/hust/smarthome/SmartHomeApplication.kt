package vn.edu.hust.smarthome

import android.app.Application
import vn.edu.hust.smarthome.core.di.AppContainer
import vn.edu.hust.smarthome.core.di.DefaultAppContainer

class SmartHomeApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = DefaultAppContainer(context = this)
    }
}
