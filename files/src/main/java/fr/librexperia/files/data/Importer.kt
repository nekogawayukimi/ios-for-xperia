package fr.librexperia.files.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import fr.librexperia.files.core.FileOps
import fr.librexperia.files.core.Names
import java.io.File

/** Copie des contenus reçus d'autres apps (partage, Google Drive via le sélecteur système) dans un dossier. */
object Importer {
    fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    fun import(context: Context, uris: List<Uri>, destDir: File): List<File> {
        if (!destDir.isDirectory && !destDir.mkdirs()) throw FileOps.OpException("Impossible de créer « ${destDir.name} ».")
        return uris.mapIndexed { i, uri ->
            val raw = displayName(context, uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Fichier ${i + 1}"
            val clean = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "Fichier ${i + 1}" }
            val target = File(destDir, Names.unique(clean, destDir.list()?.toSet() ?: emptySet()))
            val input = context.contentResolver.openInputStream(uri) ?: throw FileOps.OpException("« $clean » est illisible.")
            input.use { inp -> target.outputStream().use { inp.copyTo(it, 256 * 1024) } }
            target
        }
    }

    fun importText(text: String, destDir: File, title: String = "Texte reçu"): File {
        destDir.mkdirs()
        val target = File(destDir, Names.unique("$title.txt", destDir.list()?.toSet() ?: emptySet()))
        target.writeText(text)
        return target
    }
}
