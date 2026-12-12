package id.nocturne.music

import android.app.Application
import id.nocturne.music.data.YouTubeCatalog
import id.nocturne.music.playback.InnerTubeXResolver
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.Module

class NocturneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        YouTubeCatalog.init(this)
        InnerTubeXResolver.init(this)
        startKoin {
            androidContext(this@NocturneApp)
            modules(emptyList<Module>())
        }
    }
}
