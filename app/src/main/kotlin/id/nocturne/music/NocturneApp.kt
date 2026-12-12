package id.nocturne.music

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.Module

class NocturneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@NocturneApp)
            modules(emptyList<Module>())
        }
    }
}
