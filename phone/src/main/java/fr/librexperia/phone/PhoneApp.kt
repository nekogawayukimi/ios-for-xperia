package fr.librexperia.phone

import android.app.Application
import fr.librexperia.phone.data.BlockedNumbersRepository
import fr.librexperia.phone.data.CallLogRepository
import fr.librexperia.phone.data.ContactsRepository
import fr.librexperia.phone.data.PhoneSettings
import fr.librexperia.phone.data.VoicemailRepository
import fr.librexperia.phone.telecom.CallNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Application : dépendances partagées (injection manuelle, comme le launcher). */
class PhoneApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var settings: PhoneSettings private set
    lateinit var contacts: ContactsRepository private set
    lateinit var callLog: CallLogRepository private set
    lateinit var blocked: BlockedNumbersRepository private set
    lateinit var voicemail: VoicemailRepository private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = PhoneSettings(this)
        contacts = ContactsRepository(this)
        callLog = CallLogRepository(this)
        blocked = BlockedNumbersRepository(this)
        voicemail = VoicemailRepository(this)
        CallNotifications.createChannels(this)
    }

    companion object {
        lateinit var instance: PhoneApp
            private set
    }
}
