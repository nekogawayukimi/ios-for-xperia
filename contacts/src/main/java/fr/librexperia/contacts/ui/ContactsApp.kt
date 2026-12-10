package fr.librexperia.contacts.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.data.ContactDetail
import fr.librexperia.contacts.data.ContactDraft
import fr.librexperia.contacts.data.ContactRef
import fr.librexperia.contacts.vcard.VCard
import fr.librexperia.contacts.vcard.VCardContact
import fr.librexperia.design.IconTile
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.rememberReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Écrans de l'app, empilés comme une navigation iOS. */
sealed interface Screen {
    data object List : Screen
    data class Detail(val ref: ContactRef) : Screen
    data class Edit(
        val existing: ContactDetail? = null,
        val initial: ContactDraft? = null,
        val profile: Boolean = false,
    ) : Screen
    data object Settings : Screen
    data object Duplicates : Screen
    data object Lists : Screen
    /** Choix d'un contact à lier à [linkFrom] (fusion manuelle des fiches). */
    data class Pick(val linkFrom: ContactDetail) : Screen
}

/** Demande venue d'une autre app (intent VIEW, INSERT, EDIT ou fichier vCard). */
sealed interface ExternalRequest {
    data class View(val uri: Uri) : ExternalRequest
    data class Edit(val uri: Uri) : ExternalRequest
    data class Insert(val draft: ContactDraft) : ExternalRequest
    data class Import(val uri: Uri) : ExternalRequest
}

@Composable
fun ContactsApp(
    vm: ContactsViewModel,
    request: ExternalRequest?,
    onRequestHandled: () -> Unit,
    /** Appelé quand on revient en arrière depuis un écran ouvert par une autre app. */
    onExternalDone: (savedUri: Uri?) -> Unit,
) {
    val hasPermission by vm.hasPermission.collectAsState()
    if (!hasPermission) {
        PermissionScreen(onGranted = { vm.refreshPermission() })
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.List)) }
    var forward by remember { mutableStateOf(true) }
    var external by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<kotlin.collections.List<VCardContact>?>(null) }

    fun push(s: Screen) {
        forward = true
        stack = stack + s
    }
    fun pop() {
        forward = false
        if (stack.size > 1) stack = stack.dropLast(1)
        if (external && stack.size == 1) onExternalDone(null)
    }
    fun replaceTop(s: Screen) {
        forward = true
        stack = stack.dropLast(1) + s
    }

    // Lecture d'un fichier vCard (import ou fichier ouvert depuis une autre app).
    fun readVCard(uri: Uri) {
        scope.launch {
            // Seuls les fichiers partagés par content:// sont acceptés (pas de file:// vers nos données privées),
            // et la taille est plafonnée pour ne pas saturer la mémoire.
            val cards = if (uri.scheme != "content") null else withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buf = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(chunk)
                            if (n < 0) break
                            total += n
                            if (total > VCard.MAX_FILE_BYTES) return@runCatching null
                            buf.write(chunk, 0, n)
                        }
                        VCard.parse(buf.toByteArray())
                    }
                }.getOrNull()
            }
            if (cards.isNullOrEmpty()) {
                Toast.makeText(context, "Aucun contact dans ce fichier", Toast.LENGTH_SHORT).show()
            } else {
                pendingImport = cards
            }
        }
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { readVCard(it) } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val cards = vm.repository.export()
                        context.contentResolver.openOutputStream(uri)?.use { it.write(VCard.write(cards).toByteArray()) }
                        cards.size
                    }.getOrNull()
                }
                Toast.makeText(context, if (ok != null) "$ok contacts exportés" else "Export impossible", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val launchImport = { importer.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "application/octet-stream", "*/*")) }
    val launchExport = { exporter.launch("contacts.vcf") }

    var afterCallPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        afterCallPermission?.invoke()
        afterCallPermission = null
    }
    val withCallPermission: (() -> Unit) -> Unit = { action ->
        if (fr.librexperia.contacts.Actions.canCallDirectly(context)) {
            action()
        } else {
            afterCallPermission = action
            callPermission.launch(Manifest.permission.CALL_PHONE)
        }
    }

    // Demandes venues d'autres apps.
    LaunchedEffect(request) {
        val r = request ?: return@LaunchedEffect
        onRequestHandled()
        when (r) {
            is ExternalRequest.View -> vm.repository.resolve(r.uri)?.let {
                external = true
                stack = listOf(Screen.List, Screen.Detail(it))
            } ?: Toast.makeText(context, "Contact introuvable", Toast.LENGTH_SHORT).show()
            is ExternalRequest.Edit -> vm.repository.resolve(r.uri)?.let { ref ->
                vm.repository.loadDetail(ref)?.let {
                    external = true
                    stack = listOf(Screen.List, Screen.Edit(existing = it))
                }
            }
            is ExternalRequest.Insert -> {
                external = true
                stack = listOf(Screen.List, Screen.Edit(initial = r.draft.copy(account = vm.defaultAccount())))
            }
            is ExternalRequest.Import -> readVCard(r.uri)
        }
    }

    BackHandler(enabled = stack.size > 1 && stack.last() !is Screen.Edit) { pop() }

    AnimatedContent(
        targetState = stack.last(),
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(150)) togetherWith fadeOut(tween(150))
            } else if (forward) {
                slideInHorizontally(tween(320)) { it } togetherWith slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut(tween(320))
            } else {
                slideInHorizontally(tween(320)) { -it / 4 } + fadeIn(tween(320)) togetherWith slideOutHorizontally(tween(320)) { it }
            }
        },
        contentKey = { s ->
            when (s) {
                is Screen.Detail -> "detail-${s.ref.id}-${s.ref.isProfile}"
                is Screen.Edit -> "edit-${s.existing?.ref?.id}-${s.profile}"
                is Screen.Pick -> "pick-${s.linkFrom.ref.id}"
                else -> s.toString()
            }
        },
        label = "nav",
        modifier = Modifier.fillMaxSize().background(Libre.colors.background),
    ) { screen ->
        when (screen) {
            Screen.List -> ContactListScreen(
                vm = vm,
                onOpen = { push(Screen.Detail(it)) },
                onOpenProfile = { ref -> if (ref != null) push(Screen.Detail(ref)) else push(Screen.Edit(profile = true)) },
                onNew = { push(Screen.Edit()) },
                onSettings = { push(Screen.Settings) },
                onLists = { push(Screen.Lists) },
                onImport = launchImport,
                onDuplicates = { push(Screen.Duplicates) },
                withCallPermission = withCallPermission,
            )
            is Screen.Detail -> ContactDetailScreen(
                vm = vm,
                ref = screen.ref,
                onBack = { pop() },
                onEdit = { push(Screen.Edit(existing = it, profile = it.ref.isProfile)) },
                withCallPermission = withCallPermission,
                onLink = { push(Screen.Pick(it)) },
            )
            is Screen.Edit -> ContactEditScreen(
                vm = vm,
                existing = screen.existing,
                initial = screen.initial,
                profile = screen.profile,
                onCancel = { pop() },
                onSaved = { ref ->
                    if (external && screen.existing == null) {
                        onExternalDone(ref?.let { android.provider.ContactsContract.Contacts.getLookupUri(it.id, it.lookupKey) })
                    } else if (screen.existing != null) {
                        forward = false
                        stack = stack.dropLast(1)
                        if (ref != null && stack.lastOrNull() is Screen.Detail) stack = stack.dropLast(1) + Screen.Detail(ref)
                        if (external && stack.size == 1) onExternalDone(null)
                    } else if (ref != null) {
                        replaceTop(Screen.Detail(ref))
                    } else {
                        pop()
                    }
                },
                onDeleted = {
                    forward = false
                    stack = listOf(Screen.List)
                    if (external) onExternalDone(null)
                },
            )
            Screen.Settings -> SettingsScreen(
                vm = vm,
                onBack = { pop() },
                onImport = launchImport,
                onExport = launchExport,
                onDuplicates = { push(Screen.Duplicates) },
            )
            Screen.Duplicates -> DuplicatesScreen(vm, onBack = { pop() })
            Screen.Lists -> ListsScreen(vm, onBack = { pop() })
            is Screen.Pick -> ContactPickerScreen(
                vm = vm,
                title = "Lier à…",
                excludeId = screen.linkFrom.ref.id,
                onBack = { pop() },
                onPick = { picked ->
                    scope.launch {
                        val ok = runCatching { vm.repository.merge(listOf(screen.linkFrom.ref.id, picked.id)) }.isSuccess
                        Toast.makeText(context, if (ok) "Fiches liées" else "Impossible de lier ces fiches", Toast.LENGTH_SHORT).show()
                        // La fiche fusionnée peut changer d'identifiant : on revient à la liste.
                        forward = false
                        stack = listOf(Screen.List)
                        if (external) onExternalDone(null)
                    }
                },
            )
        }
    }

    pendingImport?.let { cards ->
        val account = vm.defaultAccount()
        ChoiceDialog(
            title = if (cards.size > 1) "Importer ${cards.size} contacts ?" else "Importer « ${cards[0].displayName} » ?",
            message = "Ils seront enregistrés dans : ${account.label}.",
            choices = listOf(
                Choice("Importer") {
                    scope.launch {
                        val n = vm.repository.import(cards, account)
                        Toast.makeText(context, if (n > 1) "$n contacts importés" else "$n contact importé", Toast.LENGTH_SHORT).show()
                    }
                },
            ),
            onDismiss = { pendingImport = null },
        )
    }
}

@Composable
private fun PermissionScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.READ_CONTACTS] == true) onGranted() else denied = true
    }
    LaunchedEffect(Unit) {
        launcher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.GET_ACCOUNTS))
    }
    Box(Modifier.fillMaxSize().background(Libre.colors.background).padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(LibreIcons.Contacts, Libre.colors.accent, size = 72.dp)
            Text("Vos contacts", style = Libre.type.title, color = Libre.colors.textPrimary)
            Text(
                "Contacts a besoin d'accéder au carnet d'adresses du téléphone pour afficher, créer et modifier vos contacts, " +
                    "et à la liste des comptes pour choisir où les enregistrer (Google, téléphone, SIM). " +
                    "Rien ne quitte le téléphone.",
                style = Libre.type.body,
                color = Libre.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            AccentButton("Autoriser l'accès", {
                if (denied) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } else {
                    launcher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.GET_ACCOUNTS))
                }
            })
            if (denied) {
                Text(
                    "Si la fenêtre ne s'affiche plus, autorisez « Contacts » dans les réglages de l'app.",
                    style = Libre.type.footnote,
                    color = Libre.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
