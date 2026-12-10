package fr.librexperia.launcher

import android.app.Application
import fr.librexperia.launcher.data.AppRepository
import fr.librexperia.launcher.data.IconCache
import fr.librexperia.launcher.data.LauncherSettings
import fr.librexperia.launcher.data.LayoutStore
import fr.librexperia.launcher.wallpaper.WallpaperRepository

/** Point d'accès aux briques partagées du launcher (injection manuelle). */
class LibreLauncherApp : Application() {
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
    lateinit var widgets: fr.librexperia.launcher.widgets.WidgetHost
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = LauncherSettings(this)
        apps = AppRepository(this)
        icons = IconCache(this, apps)
        layout = LayoutStore(this, apps, settings)
        wallpapers = WallpaperRepository(this)
        widgets = fr.librexperia.launcher.widgets.WidgetHost(this)
    }

    companion object {
        lateinit var instance: LibreLauncherApp
            private set
    }
}
