package fr.librexperia.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri

/**
 * Filtre des URI reçues d'autres apps (partage, VIEW, EXTRA_STREAM).
 *
 * Une app qui nous envoie une URI la fait lire avec NOS droits : un file:// ou un content://
 * de notre propre fournisseur pointerait vers nos fichiers privés (ou, pour Fichiers, vers
 * tout le stockage). On n'accepte donc que des content:// servis par une autre app, qui
 * a accordé elle-même la lecture.
 */
object IncomingUris {
    fun isSafe(context: Context, uri: Uri?): Boolean {
        if (uri == null || uri.scheme != ContentResolver.SCHEME_CONTENT) return false
        val authority = uri.authority?.takeIf { it.isNotBlank() } ?: return false
        // Plusieurs autorités possibles (« a;b ») : chacune doit venir d'une autre app.
        return authority.split(';').none { a ->
            val owner = runCatching { context.packageManager.resolveContentProvider(a, 0)?.packageName }.getOrNull()
            owner == context.packageName || a.startsWith(context.packageName + ".")
        }
    }

    fun filter(context: Context, uris: List<Uri>): List<Uri> = uris.filter { isSafe(context, it) }
}
