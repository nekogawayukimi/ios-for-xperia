package fr.librexperia.phone.telecom

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.Connection
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.IdentityHashMap

/** État vidéo de l'appel affiché. */
data class VideoUi(
    /** Demande de passage en vidéo reçue du correspondant (id de l'appel), à accepter ou refuser. */
    val upgradeRequestFrom: String? = null,
    val peerWidth: Int = 0,
    val peerHeight: Int = 0,
    val frontCamera: Boolean = true,
    val cameraOn: Boolean = true,
)

/**
 * Appels vidéo opérateur (ViLTE) : surfaces d'affichage et d'aperçu, caméra, passage
 * audio ↔ vidéo. Fonctionne si l'opérateur et le téléphone proposent la vidéo IMS.
 */
object VideoController {
    private val main = Handler(Looper.getMainLooper())
    private val registered = IdentityHashMap<InCallService.VideoCall, InCallService.VideoCall.Callback>()
    private val _state = MutableStateFlow(VideoUi())
    val state: StateFlow<VideoUi> = _state.asStateFlow()

    private fun callbackFor(callId: String) = object : InCallService.VideoCall.Callback() {
        override fun onSessionModifyRequestReceived(videoProfile: VideoProfile) {
            if (VideoProfile.isVideo(videoProfile.videoState)) _state.update { it.copy(upgradeRequestFrom = callId) }
        }
        override fun onSessionModifyResponseReceived(status: Int, requestedProfile: VideoProfile?, responseProfile: VideoProfile?) {
            CallManager.refresh()
        }
        override fun onCallSessionEvent(event: Int) {}
        override fun onPeerDimensionsChanged(width: Int, height: Int) {
            _state.update { it.copy(peerWidth = width, peerHeight = height) }
        }
        override fun onVideoQualityChanged(videoQuality: Int) {}
        override fun onCallDataUsageChanged(dataUsage: Long) {}
        override fun onCameraCapabilitiesChanged(cameraCapabilities: VideoProfile.CameraCapabilities) {}
    }

    /** Enregistre le rappel vidéo d'un appel (une seule fois par objet VideoCall). */
    fun attach(callId: String, call: Call) {
        val vc = call.videoCall ?: return
        synchronized(registered) {
            if (registered.containsKey(vc)) return
            val cb = callbackFor(callId)
            registered[vc] = cb
            runCatching { vc.registerCallback(cb, main) }
        }
    }

    fun detach(call: Call) {
        val vc = call.videoCall ?: return
        val cb = synchronized(registered) { registered.remove(vc) } ?: return
        runCatching { vc.unregisterCallback(cb) }
    }

    fun setDisplaySurface(call: Call, surface: Surface?) = runCatching { call.videoCall?.setDisplaySurface(surface) }

    fun setPreviewSurface(context: Context, call: Call, surface: Surface?) {
        val vc = call.videoCall ?: return
        runCatching {
            vc.setPreviewSurface(surface)
            vc.setCamera(if (surface != null && _state.value.cameraOn) cameraId(context, _state.value.frontCamera) else null)
            if (surface != null) vc.requestCameraCapabilities()
        }
    }

    fun setDeviceOrientation(call: Call, degrees: Int) = runCatching { call.videoCall?.setDeviceOrientation(degrees) }

    fun switchCamera(context: Context, call: Call) {
        _state.update { it.copy(frontCamera = !it.frontCamera) }
        if (_state.value.cameraOn) runCatching { call.videoCall?.setCamera(cameraId(context, _state.value.frontCamera)) }
    }

    /** Coupe ou rallume la caméra (le correspondant reste visible). */
    fun toggleCamera(context: Context, call: Call) {
        val on = !_state.value.cameraOn
        _state.update { it.copy(cameraOn = on) }
        runCatching {
            call.videoCall?.setCamera(if (on) cameraId(context, _state.value.frontCamera) else null)
            val state = if (on) VideoProfile.STATE_BIDIRECTIONAL else VideoProfile.STATE_RX_ENABLED
            call.videoCall?.sendSessionModifyRequest(VideoProfile(state))
        }
    }

    /** Demande à passer l'appel en vidéo. */
    fun requestUpgrade(call: Call) = runCatching {
        _state.update { it.copy(cameraOn = true) }
        call.videoCall?.sendSessionModifyRequest(VideoProfile(VideoProfile.STATE_BIDIRECTIONAL))
    }.isSuccess

    /** Revient en appel audio. */
    fun downgrade(call: Call) = runCatching {
        call.videoCall?.setCamera(null)
        call.videoCall?.sendSessionModifyRequest(VideoProfile(VideoProfile.STATE_AUDIO_ONLY))
    }

    fun answerUpgrade(call: Call, accept: Boolean) {
        _state.update { it.copy(upgradeRequestFrom = null) }
        runCatching {
            val state = if (accept) VideoProfile.STATE_BIDIRECTIONAL else VideoProfile.STATE_AUDIO_ONLY
            call.videoCall?.sendSessionModifyResponse(VideoProfile(state))
        }
    }

    fun reset() { _state.value = VideoUi() }

    private fun cameraId(context: Context, front: Boolean): String? = runCatching {
        val cm = context.getSystemService(CameraManager::class.java)
        val wanted = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == wanted }
            ?: cm.cameraIdList.firstOrNull()
    }.getOrNull()

    @Suppress("unused")
    private val sessionOk = Connection.VideoProvider.SESSION_MODIFY_REQUEST_SUCCESS
}
