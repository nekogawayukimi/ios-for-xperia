package fr.librexperia.phone.telecom

import android.net.Uri
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.ContactMatch
import fr.librexperia.phone.logic.PhoneNumbers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicInteger

/** État d'un appel pour l'interface (appels de premier niveau ; une conférence compte pour un). */
data class CallUi(
    val id: String,
    val call: Call,
    val number: String?,
    val name: String?,
    val photoUri: String?,
    val label: String?,
    val state: Int,
    val connectTime: Long,
    val isConference: Boolean,
    val participants: Int,
    val capabilities: Int,
    val accountHandle: PhoneAccountHandle?,
    val incoming: Boolean,
    val disconnectLabel: String?,
    val videoState: Int = VideoProfile.STATE_AUDIO_ONLY,
    val children: List<ConferencePart> = emptyList(),
) {
    val isVideo get() = VideoProfile.isVideo(videoState)
    val canManageConference get() = isConference && children.isNotEmpty()
    val title: String
        get() = when {
            isConference -> "Conférence ($participants)"
            !name.isNullOrBlank() -> name
            number.isNullOrBlank() -> "Numéro masqué"
            else -> PhoneNumbers.format(number)
        }
    val isRinging get() = state == Call.STATE_RINGING
    val isActive get() = state == Call.STATE_ACTIVE
    val isHolding get() = state == Call.STATE_HOLDING
    val isDialing get() = state == Call.STATE_DIALING || state == Call.STATE_CONNECTING || state == Call.STATE_NEW || state == Call.STATE_PULLING_CALL
    val isSelectingAccount get() = state == Call.STATE_SELECT_PHONE_ACCOUNT
    val isEnded get() = state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING
    fun can(capability: Int) = (capabilities and capability) != 0
    val canHold get() = can(Call.Details.CAPABILITY_HOLD) || can(Call.Details.CAPABILITY_SUPPORT_HOLD)
    val canTransfer get() = can(CallTransfer.CAPABILITY_TRANSFER) && CallTransfer.available
    val canConsultTransfer get() = can(CallTransfer.CAPABILITY_TRANSFER_CONSULTATIVE) && CallTransfer.available
    val canVideo get() = can(Call.Details.CAPABILITY_SUPPORTS_VT_LOCAL_BIDIRECTIONAL) && can(Call.Details.CAPABILITY_SUPPORTS_VT_REMOTE_BIDIRECTIONAL)
}

/** Participant d'une conférence. */
data class ConferencePart(val call: Call, val title: String) {
    val canSeparate get() = call.details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)
    val canDisconnect get() = call.details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)
}

data class AudioUi(val route: Int = CallAudioState.ROUTE_EARPIECE, val supported: Int = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER, val muted: Boolean = false) {
    val speaker get() = route == CallAudioState.ROUTE_SPEAKER
    val bluetoothAvailable get() = (supported and CallAudioState.ROUTE_BLUETOOTH) != 0
}

/**
 * Registre des appels en cours, alimenté par [LibreInCallService].
 * Toutes les actions passent par ici pour que l'écran d'appel et les notifications restent cohérents.
 */
object CallManager {
    private val ids = IdentityHashMap<Call, String>()
    private val counter = AtomicInteger()
    private val raw = ArrayList<Call>()
    private val contactCache = HashMap<String, ContactMatch?>()
    private val pendingLookups = HashSet<String>()

    private val _calls = MutableStateFlow<List<CallUi>>(emptyList())
    val calls: StateFlow<List<CallUi>> = _calls.asStateFlow()

    private val _audio = MutableStateFlow(AudioUi())
    val audio: StateFlow<AudioUi> = _audio.asStateFlow()

    /** Appel à transférer une fois le correspondant joint (mode « parler d'abord »). */
    private val _consultFrom = MutableStateFlow<String?>(null)
    val consultFrom: StateFlow<String?> = _consultFrom.asStateFlow()

    /** Dernier appel terminé, pour afficher « Appel terminé » un instant. */
    private val _lastEnded = MutableStateFlow<CallUi?>(null)
    val lastEnded: StateFlow<CallUi?> = _lastEnded.asStateFlow()

    var service: InCallService? = null
        internal set

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state != Call.STATE_RINGING) CallAnnouncer.stop()
            refresh()
        }
        override fun onDetailsChanged(call: Call, details: Call.Details) = refresh()
        override fun onChildrenChanged(call: Call, children: MutableList<Call>) = refresh()
        override fun onParentChanged(call: Call, parent: Call?) = refresh()
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) = refresh()
        override fun onVideoCallChanged(call: Call, videoCall: InCallService.VideoCall?) {
            ids[call]?.let { VideoController.attach(it, call) }
            refresh()
        }
    }

    @Synchronized
    fun add(call: Call) {
        if (ids.containsKey(call)) return
        ids[call] = "c" + counter.incrementAndGet()
        raw += call
        call.registerCallback(callback)
        resolveContact(call)
        VideoController.attach(ids[call]!!, call)
        refresh()
    }

    @Synchronized
    fun remove(call: Call) {
        call.unregisterCallback(callback)
        VideoController.detach(call)
        snapshot(call)?.let { _lastEnded.value = it }
        raw.remove(call)
        if (_consultFrom.value == ids[call]) _consultFrom.value = null
        ids.remove(call)
        if (raw.isEmpty()) VideoController.reset()
        refresh()
    }

    fun updateAudio(state: CallAudioState?) {
        if (state == null) return
        _audio.value = AudioUi(state.route, state.supportedRouteMask, state.isMuted)
    }

    private fun numberOf(call: Call): String? = call.details.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() }

    private fun resolveContact(call: Call) {
        val number = numberOf(call) ?: return
        val key = PhoneNumbers.normalize(number)
        if (contactCache.containsKey(key) || !pendingLookups.add(key)) return
        PhoneApp.instance.appScope.launch {
            val match = PhoneApp.instance.contacts.lookup(number)
            synchronized(this@CallManager) { contactCache[key] = match }
            refresh()
        }
    }

    private fun snapshot(call: Call): CallUi? {
        val id = ids[call] ?: return null
        val d = call.details
        val number = numberOf(call)
        val match = number?.let { contactCache[PhoneNumbers.normalize(it)] }
        val isConf = d.hasProperty(Call.Details.PROPERTY_CONFERENCE)
        return CallUi(
            id = id,
            call = call,
            number = number,
            name = match?.name ?: d.contactDisplayName?.takeIf { it.isNotBlank() } ?: d.callerDisplayName?.takeIf { it.isNotBlank() },
            photoUri = match?.photoUri,
            label = match?.label,
            state = call.details.state,
            connectTime = d.connectTimeMillis,
            isConference = isConf,
            participants = call.children.size.coerceAtLeast(if (isConf) 2 else 1),
            capabilities = d.callCapabilities,
            accountHandle = d.accountHandle,
            incoming = d.callDirection == Call.Details.DIRECTION_INCOMING,
            disconnectLabel = d.disconnectCause?.label?.toString()?.takeIf { it.isNotBlank() },
            videoState = d.videoState,
            children = call.children.map { child ->
                val cn = child.details.handle?.schemeSpecificPart
                val cm = cn?.let { contactCache[PhoneNumbers.normalize(it)] }
                if (cn != null && cm == null) resolveContact(child)
                ConferencePart(child, cm?.name ?: child.details.contactDisplayName?.takeIf { it.isNotBlank() } ?: cn?.let { PhoneNumbers.format(it) } ?: "Participant")
            },
        )
    }

    @Synchronized
    fun refresh() {
        _calls.value = raw.filter { it.parent == null }.mapNotNull { snapshot(it) }
        CallNotifications.update(PhoneApp.instance, _calls.value)
    }

    fun find(id: String): CallUi? = _calls.value.firstOrNull { it.id == id }

    // --- Actions ---

    /** Répond avec le mode proposé (vidéo si l'appel entrant est vidéo), ou en audio seul. */
    fun answer(id: String, audioOnly: Boolean = false) {
        val c = find(id)?.call ?: return
        c.answer(if (audioOnly) VideoProfile.STATE_AUDIO_ONLY else c.details.videoState)
    }

    fun reject(id: String, message: String? = null) {
        val c = find(id)?.call ?: return
        if (message != null) c.reject(true, message) else c.reject(false, null)
    }

    fun hangup(id: String) = find(id)?.call?.disconnect()

    /** Raccroche l'appel actif (ou en attente) puis répond à l'appel entrant. */
    fun endAndAnswer(ringingId: String) {
        _calls.value.filter { it.id != ringingId && !it.isRinging }.forEach { it.call.disconnect() }
        PhoneApp.instance.appScope.launch {
            delay(350)
            answer(ringingId)
        }
    }

    /** Met l'appel en cours en attente et répond (Telecom met lui-même l'appel actif en attente). */
    fun holdAndAnswer(ringingId: String) {
        _calls.value.firstOrNull { it.isActive && it.id != ringingId }?.let { if (it.canHold) it.call.hold() }
        answer(ringingId)
    }

    fun toggleHold(id: String) {
        val c = find(id) ?: return
        if (c.isHolding) c.call.unhold() else c.call.hold()
    }

    /** Permuter : reprend l'appel en attente (l'appel actif passe en attente). */
    fun swap() {
        val list = _calls.value
        val active = list.firstOrNull { it.isActive }
        val held = list.firstOrNull { it.isHolding }
        when {
            active != null && active.isConference && active.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) -> active.call.swapConference()
            held != null -> held.call.unhold()
            active != null -> active.call.hold()
        }
    }

    /** Fusionner les deux appels en conférence, si l'opérateur le permet. */
    fun merge(): Boolean {
        val list = _calls.value
        val active = list.firstOrNull { it.isActive } ?: return false
        val other = list.firstOrNull { it.id != active.id && !it.isRinging } ?: return false
        return when {
            active.call.conferenceableCalls.contains(other.call) -> { active.call.conference(other.call); true }
            active.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) -> { active.call.mergeConference(); true }
            else -> false
        }
    }

    fun canMerge(): Boolean {
        val list = _calls.value
        val active = list.firstOrNull { it.isActive } ?: return false
        val other = list.firstOrNull { it.id != active.id && !it.isRinging } ?: return false
        return active.call.conferenceableCalls.contains(other.call) || active.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)
    }

    fun playDtmf(id: String, digit: Char) {
        val c = find(id)?.call ?: return
        c.playDtmfTone(digit)
        PhoneApp.instance.appScope.launch {
            delay(150)
            c.stopDtmfTone()
        }
    }

    fun setMuted(muted: Boolean) = service?.setMuted(muted)

    fun setSpeaker(on: Boolean) = service?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)

    fun setRoute(route: Int) = service?.setAudioRoute(route)

    fun selectAccount(id: String, handle: PhoneAccountHandle, remember: Boolean) =
        find(id)?.call?.phoneAccountSelected(handle, remember)

    /**
     * Renvoi d'un appel qui sonne vers [number] : Call.deflect() quand l'opérateur le permet
     * (VoLTE) ; sinon l'appel est refusé, ce qui déclenche le renvoi « si occupé » de l'opérateur.
     */
    fun deflect(id: String, number: String) {
        val c = find(id)?.call ?: return
        runCatching { c.deflect(Uri.fromParts("tel", PhoneNumbers.clean(number), null)) }
        PhoneApp.instance.appScope.launch {
            delay(2500)
            if (c.details.state == Call.STATE_RINGING) c.reject(false, null)
        }
    }

    /** Transfert direct (aveugle) : Android 11+, si l'opérateur l'accepte. */
    fun transferDirect(id: String, number: String): Boolean {
        val c = find(id) ?: return false
        if (!c.canTransfer) return false
        return CallTransfer.blind(c.call, Uri.fromParts("tel", PhoneNumbers.clean(number), null))
    }

    /** « Parler d'abord » : on appelle le correspondant, l'appel d'origine passe en attente. */
    fun startConsultTransfer(id: String, number: String, account: PhoneAccountHandle?) {
        _consultFrom.value = id
        CallActions.placeCall(PhoneApp.instance, number, account)
    }

    /** Relie l'appel d'origine (en attente) au correspondant joint, puis l'app se retire. */
    fun completeConsultTransfer(): Boolean {
        val fromId = _consultFrom.value ?: return false
        val from = find(fromId) ?: return false
        val to = _calls.value.firstOrNull { it.id != fromId && (it.isActive || it.isHolding) } ?: return false
        if (!from.canConsultTransfer) return false
        if (!CallTransfer.consultative(from.call, to.call)) return false
        _consultFrom.value = null
        return true
    }

    fun cancelConsult() { _consultFrom.value = null }

    fun clearLastEnded() { _lastEnded.value = null }
}
