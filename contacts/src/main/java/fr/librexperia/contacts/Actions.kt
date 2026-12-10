package fr.librexperia.contacts

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** Actions vers les autres apps (Téléphone, Messages, e-mail, plans, partage). */
object Actions {
    private fun start(context: Context, intent: Intent, fallback: String = "Aucune app ne peut ouvrir ce lien") {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, fallback, Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, fallback, Toast.LENGTH_SHORT).show()
        }
    }

    fun canCallDirectly(context: Context) =
        context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    /** Appelle directement si l'autorisation est accordée, sinon ouvre le clavier avec le numéro. */
    fun call(context: Context, number: String, video: Boolean = false) {
        val uri = Uri.fromParts("tel", number, null)
        if (canCallDirectly(context)) {
            val intent = Intent(Intent.ACTION_CALL, uri)
            if (video) intent.putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL)
            start(context, intent, "Impossible de passer l'appel")
        } else {
            start(context, Intent(Intent.ACTION_DIAL, uri), "Aucune app Téléphone")
        }
    }

    fun message(context: Context, number: String) =
        start(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)), "Aucune app de messages")

    fun email(context: Context, address: String) =
        start(context, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(address))), "Aucune app d'e-mail")

    fun map(context: Context, address: String) =
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))), "Aucune app de plans")

    /** Ouvre un site d'une fiche ; seuls http et https sont acceptés (pas de javascript:, intent:, file:…). */
    fun openWeb(context: Context, url: String) {
        if (!fr.librexperia.contacts.logic.isSafeWebUrl(url)) {
            Toast.makeText(context, "Adresse non prise en charge", Toast.LENGTH_SHORT).show()
            return
        }
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE), "Aucun navigateur")
    }

    fun copy(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /** Partage une fiche au format vCard (fichier temporaire exposé par FileProvider). */
    fun shareVCard(context: Context, fileName: String, vcard: String) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val safe = fileName.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().ifEmpty { "contact" }
        val file = File(dir, "$safe.vcf")
        file.writeText(vcard)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/x-vcard")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(safe, uri)
        start(context, Intent.createChooser(send, "Partager le contact"))
    }
}
