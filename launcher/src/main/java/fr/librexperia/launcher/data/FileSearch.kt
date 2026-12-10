package fr.librexperia.launcher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat

/** Fichier trouvé par la recherche (photos, vidéos, musique, téléchargements visibles). */
data class FileHit(val name: String, val uri: Uri, val mime: String, val modified: Long, val kind: Kind) {
    enum class Kind { Image, Video, Audio, Other }
}

object FileSearch {
    /** Autorisations demandées : médias (Android 13+), et accès partiel aux photos (14+). */
    val permissions: Array<String> = buildList {
        add(Manifest.permission.READ_MEDIA_IMAGES)
        add(Manifest.permission.READ_MEDIA_VIDEO)
        add(Manifest.permission.READ_MEDIA_AUDIO)
        if (Build.VERSION.SDK_INT >= 34) add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    }.toTypedArray()

    fun hasAccess(context: Context): Boolean = permissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Fichiers dont le nom contient [q] (ou les plus récents si [q] est vide), du plus récent au plus ancien. */
    fun search(context: Context, q: String, limit: Int = 5): List<FileHit> {
        if (!hasAccess(context)) return emptyList()
        val uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val proj = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
        )
        // Le texte cherché passe en argument lié, jamais dans la requête elle-même.
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val selection = if (q.isBlank()) "${MediaStore.Files.FileColumns.MEDIA_TYPE} != 0"
        else "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'"
        val args = if (q.isBlank()) null else arrayOf("%$escaped%")
        val sort = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        return runCatching {
            context.contentResolver.query(uri, proj, selection, args, sort)?.use { c ->
                buildList {
                    while (c.moveToNext() && size < limit) {
                        val id = c.getLong(0)
                        val kind = when (c.getInt(4)) {
                            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> FileHit.Kind.Image
                            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> FileHit.Kind.Video
                            MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> FileHit.Kind.Audio
                            else -> FileHit.Kind.Other
                        }
                        add(FileHit(c.getString(1) ?: "", ContentUris.withAppendedId(uri, id), c.getString(2) ?: "*/*", c.getLong(3) * 1000, kind))
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}
