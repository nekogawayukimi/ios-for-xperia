package fr.verre.launcher

import android.app.Application
import fr.verre.launcher.data.AppRepository
import fr.verre.launcher.data.IconCache
import fr.verre.launcher.data.LauncherSettings
import fr.verre.launcher.data.LayoutStore
import fr.verre.launcher.wallpaper.WallpaperRepository

/** Point d'accès aux briques partagées du launcher (injection manuelle). */
class VerreLauncherApp : Application() {
    lateinit var settings: LauncherSettings
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var icons: IconCache
        private set
    lateinit var layout: LayoutStore
        private set
    lateinit var wallpapers: WallpaperRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = LauncherSettings(this)
        apps = AppRepository(this)
        icons = IconCache(this, apps)
        layout = LayoutStore(this, apps, settings)
        wallpapers = WallpaperRepository(this)
    }

    companion object {
        lateinit var instance: VerreLauncherApp
            private set
    }
}
