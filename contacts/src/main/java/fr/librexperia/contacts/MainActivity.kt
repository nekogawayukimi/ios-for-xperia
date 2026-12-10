package fr.librexperia.contacts

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import fr.librexperia.contacts.data.ContactDraft
import fr.librexperia.contacts.data.Item
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.PhoneField
import fr.librexperia.contacts.ui.ContactsApp
import fr.librexperia.contacts.ui.ExternalRequest
import fr.librexperia.design.LibreTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** App Contacts : liste, fiche, création et modification (cahier des charges, « Contacts »). */
class MainActivity : ComponentActivity() {
    private val vm: ContactsViewModel by viewModels()
    private val request = MutableStateFlow<ExternalRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) request.value = parse(intent)
        setContent {
            val mode by vm.themeMode.collectAsState()
            val pending by request.collectAsState()
            val m = mode
            if (m == null) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            } else {
                LibreTheme(m) {
                    ContactsApp(
                        vm = vm,
                        request = pending,
                        onRequestHandled = { request.value = null },
                        onExternalDone = { uri ->
                            if (uri != null) setResult(Activity.RESULT_OK, Intent().setData(uri))
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        request.value = parse(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPermission()
    }

    private fun parse(intent: Intent?): ExternalRequest? {
        val i = intent ?: return null
        // On n'accepte que des contenus partagés (content://) : un file:// pourrait pointer vers nos fichiers privés.
        val data: Uri? = i.data?.takeIf { it.scheme == "content" }
        val type = i.type ?: data?.let { runCatching { contentResolver.getType(it) }.getOrNull() }
        val isVCard = type != null && (type.contains("vcard", true) || type.contains("directory", true))
        return when (i.action) {
            Intent.ACTION_VIEW -> when {
                data == null -> null
                isVCard || data.lastPathSegment?.endsWith(".vcf", true) == true -> ExternalRequest.Import(data)
                data.authority == ContactsContract.AUTHORITY -> ExternalRequest.View(data)
                else -> null
            }
            Intent.ACTION_EDIT -> data?.takeIf { it.authority == ContactsContract.AUTHORITY }?.let { ExternalRequest.Edit(it) }
            Intent.ACTION_INSERT, Intent.ACTION_INSERT_OR_EDIT -> {
                val name = i.getStringExtra(ContactsContract.Intents.Insert.NAME).orEmpty()
                val phone = i.getStringExtra(ContactsContract.Intents.Insert.PHONE)
                val email = i.getStringExtra(ContactsContract.Intents.Insert.EMAIL)
                val company = i.getStringExtra(ContactsContract.Intents.Insert.COMPANY).orEmpty()
                val notes = i.getStringExtra(ContactsContract.Intents.Insert.NOTES).orEmpty()
                val parts = name.trim().split(Regex("\\s+"), limit = 2)
                ExternalRequest.Insert(
                    ContactDraft(
                        givenName = parts.getOrElse(0) { "" },
                        familyName = parts.getOrElse(1) { "" },
                        organization = company,
                        note = notes,
                        phones = listOfNotNull(phone?.takeIf { it.isNotBlank() }?.let { Item(PhoneField(it)) }),
                        emails = listOfNotNull(email?.takeIf { it.isNotBlank() }?.let { Item(EmailField(it)) }),
                    ),
                )
            }
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val stream = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                stream?.takeIf { it.scheme == "content" }?.let { ExternalRequest.Import(it) }
            }
            else -> null
        }
    }
}
