package fr.librexperia.files.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import fr.librexperia.files.core.FileKind
import java.io.File
import java.util.ArrayDeque

/** Lecture du système de fichiers et de l'index MediaStore (Récents, recherche globale). */
class FileRepository(private val context: Context, private val trash: TrashStore) {

    fun volumes(): List<Volume> = Volumes.list(context)

    fun list(dir: File, showHidden: Boolean): List<FileItem> {
        val children = dir.listFiles() ?: return emptyList()
        return children.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .filter { it.name != TrashStore.DIR_NAME }
            .map { FileItem.of(it, showHidden) }
            .toList()
    }

    /** Recherche récursive dans un dossier (nom contenant [query], sans tenir compte de la casse). */
    fun searchIn(dir: File, query: String, showHidden: Boolean, limit: Int = 400): List<FileItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val out = mutableListOf<FileItem>()
        val queue = ArrayDeque<File>().apply { add(dir) }
        while (queue.isNotEmpty() && out.size < limit) {
            if (Thread.currentThread().isInterrupted) break
            val d = queue.poll() ?: break
            val kids = d.listFiles() ?: continue
            for (f in kids) {
                if (!showHidden && f.name.startsWith(".")) continue
                if (f.name == TrashStore.DIR_NAME) continue
                // Android/data et Android/obb sont fermés depuis Android 11.
                if (f.isDirectory && f.name == "Android" && f.parentFile?.parentFile?.name == "emulated") continue
                if (f.name.lowercase().contains(q)) out += FileItem.of(f, showHidden)
                if (f.isDirectory) queue.add(f)
            }
        }
        return out
    }

    private val filesUri: Uri get() = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

    @Suppress("DEPRECATION")
    private fun query(selection: String?, args: Array<String>?, limit: Int): List<FileItem> {
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE,
        )
        val out = mutableListOf<FileItem>()
        val bundle = android.os.Bundle().apply {
            if (selection != null) putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            if (args != null) putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            putStringArray(android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Files.FileColumns.DATE_MODIFIED))
            putInt(android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION, android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
            putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, limit * 2)
        }
        runCatching {
            context.contentResolver.query(filesUri, projection, bundle, null)?.use { c ->
                val iData = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                while (c.moveToNext() && out.size < limit) {
                    val path = c.getString(iData) ?: continue
                    if (trash.isTrashPath(path) || path.contains("/.")) continue
                    val f = File(path)
                    if (!f.exists()) continue
                    out += FileItem.of(f)
                }
            }
        }
        return out
    }

    /**
     * Fichiers récents : modifiés récemment (index MediaStore) ou ouverts dans l'app ([opened],
     * chemin → date d'ouverture). La date retenue est la plus récente des deux.
     */
    fun recents(opened: Map<String, Long> = emptyMap(), limit: Int = 150): List<FileItem> {
        val modified = query("${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL AND ${MediaStore.Files.FileColumns.SIZE} > 0", null, limit)
        val byPath = LinkedHashMap<String, FileItem>()
        modified.forEach { byPath[it.path] = it }
        opened.forEach { (path, at) ->
            val base = byPath[path] ?: runCatching { FileItem.of(File(path)) }.getOrNull() ?: return@forEach
            byPath[path] = if (at > base.modified) base.copy(modified = at) else base
        }
        return byPath.values.sortedByDescending { it.modified }.take(limit)
    }

    /** Recherche dans tout le stockage (index MediaStore, fichiers et dossiers). */
    fun searchEverywhere(query: String, limit: Int = 300): List<FileItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return query("${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'", arrayOf("%$escaped%"), limit)
    }

    /**
     * « Partagés » : ce qui arrive d'autres appareils ou d'autres apps (Bluetooth, Quick Share,
     * Enregistrer dans Fichiers, pièces jointes de messageries).
     */
    fun sharedFolders(): List<File> {
        val roots = volumes().map { it.root }
        val names = listOf(
            "Download/Reçus", "Download/Bluetooth", "Bluetooth", "Download/Quick Share", "Download/Nearby Share",
            "Download/WhatsApp", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents",
            "Download/Telegram", "Telegram/Telegram Documents", "Download/Signal",
        )
        return roots.flatMap { r -> names.map { File(r, it) } }.filter { it.isDirectory }
    }

    fun shared(limit: Int = 300): List<FileItem> =
        sharedFolders().flatMap { dir -> dir.walkTopDown().maxDepth(3).filter { it.isFile && !it.name.startsWith(".") }.map { FileItem.of(it) }.toList() }
            .distinctBy { it.path }
            .sortedByDescending { it.modified }
            .take(limit)

    /** Dossier où « Enregistrer dans Fichiers » dépose ce qu'on reçoit. */
    fun receivedDir(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Reçus")

    fun defaultFavorites(): List<String> = listOf(
        Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_DCIM, Environment.DIRECTORY_DOCUMENTS,
    ).map { Environment.getExternalStoragePublicDirectory(it).absolutePath }

    fun mime(file: File): String {
        val ext = FileKind.extensionOf(file.name)
        if (ext == "apk") return "application/vnd.android.package-archive"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    fun uri(file: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)

    /** Prévient l'index MediaStore d'un changement (galerie, Récents). */
    fun notifyChanged(vararg files: File) {
        val paths = files.map { it.absolutePath }.toTypedArray()
        if (paths.isNotEmpty()) android.media.MediaScannerConnection.scanFile(context, paths, null, null)
    }

    fun viewIntent(file: File): Intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri(file), mime(file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun shareIntent(files: List<File>): Intent {
        val uris = ArrayList(files.map { uri(it) })
        val type = files.map { mime(it) }.distinct().singleOrNull() ?: "*/*"
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) }
        }
        send.type = type
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        return Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Suppress("unused")
    private fun contentUriFor(id: Long) = ContentUris.withAppendedId(filesUri, id)
}
