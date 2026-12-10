package fr.librexperia.privacy

import android.app.Application
import fr.librexperia.data.LibreSettings
import fr.librexperia.privacy.data.PrivacyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class PrivacyApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var repository: PrivacyRepository
        private set
    lateinit var settings: LibreSettings
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        repository = PrivacyRepository(this, appScope)
        settings = LibreSettings(this)
    }

    companion object {
        lateinit var instance: PrivacyApp
            private set
    }
}
