package fr.librexperia.files

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import fr.librexperia.data.IncomingUris
import fr.librexperia.files.data.Importer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * « Enregistrer dans Fichiers » : reçoit un partage (fichiers ou texte) et l'enregistre dans
 * Téléchargements › Reçus, qui apparaît dans l'onglet Partagés.
 */
class ReceiveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Environment.isExternalStorageManager()) {
            Toast.makeText(this, "Ouvrez d'abord Fichiers pour autoriser l'accès au stockage.", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        // Seulement des content:// d'autres apps : sinon une app sans droit de stockage pourrait
        // faire copier par Fichiers (qui a l'accès à tout le stockage) un fichier privé vers Téléchargements.
        val received = streams(intent)
        val uris = IncomingUris.filter(this, received)
        if (received.isNotEmpty() && uris.isEmpty()) {
            Toast.makeText(this, "Ce contenu ne peut pas être enregistré.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val dest = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Reçus")
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when {
                        uris.isNotEmpty() -> Importer.import(this@ReceiveActivity, uris, dest)
                        !text.isNullOrBlank() -> listOf(Importer.importText(text, dest, intent.getStringExtra(Intent.EXTRA_SUBJECT)?.take(60)?.replace(Regex("[\\\\/:*?\"<>|]"), "_") ?: "Texte reçu"))
                        else -> emptyList()
                    }
                }
            }
            val msg = result.fold(
                onSuccess = { files ->
                    if (files.isNotEmpty()) android.media.MediaScannerConnection.scanFile(this@ReceiveActivity, files.map { it.absolutePath }.toTypedArray(), null, null)
                    when (files.size) {
                        0 -> "Rien à enregistrer."
                        1 -> "« ${files[0].name} » enregistré dans Téléchargements › Reçus."
                        else -> "${files.size} fichiers enregistrés dans Téléchargements › Reçus."
                    }
                },
                onFailure = { it.message ?: "L'enregistrement a échoué." },
            )
            Toast.makeText(this@ReceiveActivity, msg, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @Suppress("DEPRECATION")
    private fun streams(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(
            if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM),
        )
        Intent.ACTION_SEND_MULTIPLE -> (
            if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
            ).orEmpty()
        else -> emptyList()
    }
}
