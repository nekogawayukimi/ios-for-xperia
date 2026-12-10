package fr.librexperia.messages

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import fr.librexperia.data.IncomingUris
import androidx.lifecycle.lifecycleScope
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.rememberReduceMotion
import fr.librexperia.messages.receive.RespondViaMessageService
import fr.librexperia.messages.transport.OutgoingAttachment
import fr.librexperia.messages.ui.ComposeRoute
import fr.librexperia.messages.ui.ListRoute
import fr.librexperia.messages.ui.Navigator
import fr.librexperia.messages.ui.Screen
import fr.librexperia.messages.ui.SettingsRoute
import fr.librexperia.messages.ui.ThreadRoute
import fr.librexperia.messages.ui.TrashRoute
import fr.librexperia.messages.ui.attachmentFrom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_OPEN_THREAD = "fr.librexperia.messages.OPEN_THREAD"
        const val EXTRA_THREAD_ID = "thread_id"
    }

    private val nav = Navigator()
    private val isDefault = mutableStateOf(false)

    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshDefault()
        requestPermissions()
    }
    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        MessagesApp.get(this).contacts.clear()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = MessagesApp.get(this)
        refreshDefault()
        if (savedInstanceState == null) {
            handleIntent(intent)
            if (!isDefault.value) requestDefault() else requestPermissions()
        }
        setContent {
            val prefs by app.prefs.collectAsState()
            val reduceMotion = rememberReduceMotion()
            LibreTheme(prefs.themeMode) {
                BackHandler(enabled = nav.stack.size > 1) { nav.pop() }
                AnimatedContent(
                    targetState = nav.current,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                        } else if (targetState.depth >= initialState.depth && targetState != Screen.List) {
                            slideInHorizontally(LibreMotion.panel()) { it } togetherWith slideOutHorizontally(LibreMotion.panel()) { -it / 4 }
                        } else {
                            slideInHorizontally(LibreMotion.panel()) { -it / 4 } togetherWith slideOutHorizontally(LibreMotion.panel()) { it }
                        }
                    },
                    contentKey = { s -> if (s is Screen.Thread) "t${s.threadId}" else s::class.simpleName },
                    label = "nav",
                    modifier = Modifier.fillMaxSize().background(Libre.colors.background),
                ) { screen ->
                    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
                        when (screen) {
                            Screen.List -> ListRoute(nav, isDefault.value) { requestDefault() }
                            is Screen.Thread -> ThreadRoute(nav, screen)
                            is Screen.Compose -> ComposeRoute(nav, screen)
                            Screen.Settings -> SettingsRoute(nav, isDefault.value) { requestDefault() }
                            Screen.Trash -> TrashRoute(nav)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshDefault()
    }

    private fun refreshDefault() {
        isDefault.value = getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
    }

    private fun requestDefault() {
        val rm = getSystemService(RoleManager::class.java) ?: return
        if (rm.isRoleAvailable(RoleManager.ROLE_SMS) && !rm.isRoleHeld(RoleManager.ROLE_SMS)) {
            runCatching { roleRequest.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS)) }
        }
    }

    private fun requestPermissions() {
        val wanted = buildList {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_PHONE_NUMBERS)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.RECEIVE_MMS)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permissionRequest.launch(wanted.toTypedArray())
    }

    /** Ouvertures depuis une notification, un lien sms:, le partage d'une autre app. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val app = MessagesApp.get(this)
        when (intent.action) {
            ACTION_OPEN_THREAD -> {
                val id = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
                if (id >= 0) nav.reset(Screen.Thread(id))
            }
            Intent.ACTION_SENDTO, Intent.ACTION_VIEW, Intent.ACTION_SEND -> {
                val data = intent.data
                val recipients = if (data != null && data.scheme in setOf("sms", "smsto", "mms", "mmsto")) {
                    RespondViaMessageService.recipientsOf(Uri.decode(data.schemeSpecificPart))
                } else emptyList()
                val text = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: data?.getQueryParameterSafe("body") ?: ""
                val attachments = streams(intent)
                if (recipients.isNotEmpty()) {
                    lifecycleScope.launch {
                        val threadId = withContext(Dispatchers.IO) { runCatching { app.repository.threadIdFor(recipients) }.getOrNull() }
                        nav.reset(
                            if (threadId != null) Screen.Thread(threadId, text, attachments)
                            else Screen.Compose(text, attachments, recipients.map { app.contacts.resolve(it) }),
                        )
                    }
                } else if (text.isNotEmpty() || attachments.isNotEmpty() || intent.action == Intent.ACTION_SENDTO) {
                    nav.reset(Screen.Compose(text, attachments))
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                nav.reset(Screen.Compose(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty(), streams(intent)))
            }
        }
    }

    private fun Uri.getQueryParameterSafe(name: String): String? =
        runCatching { if (isHierarchical) getQueryParameter(name) else Uri.parse("x://y?" + schemeSpecificPart.substringAfter('?', "")).getQueryParameter(name) }.getOrNull()

    private fun streams(intent: Intent): List<OutgoingAttachment> {
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        // Seulement des content:// d'autres apps : un file:// ou notre propre fournisseur
        // ferait joindre (et envoyer) nos fichiers privés.
        return IncomingUris.filter(this, uris).take(5).mapNotNull { attachmentFrom(this, it) }
    }
}
