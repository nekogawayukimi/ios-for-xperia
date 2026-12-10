package fr.librexperia.files.data

import fr.librexperia.files.core.FileKind
import fr.librexperia.files.core.Sortable
import java.io.File

/** Instantané d'un fichier ou d'un dossier, prêt à afficher. */
data class FileItem(
    val path: String,
    override val name: String,
    override val isDir: Boolean,
    override val size: Long,
    override val modified: Long,
    /** Nombre d'éléments visibles d'un dossier, -1 si inconnu. */
    val childCount: Int = -1,
) : Sortable {
    val file: File get() = File(path)
    val kind: FileKind get() = if (isDir) FileKind.Folder else FileKind.of(name)
    val extension: String get() = FileKind.extensionOf(name)
    val parentPath: String get() = File(path).parent ?: "/"

    companion object {
        fun of(f: File, showHidden: Boolean = false): FileItem {
            val dir = f.isDirectory
            return FileItem(
                path = f.absolutePath,
                name = f.name,
                isDir = dir,
                size = if (dir) 0L else f.length(),
                modified = f.lastModified(),
                childCount = if (dir) f.list()?.count { showHidden || !it.startsWith(".") } ?: 0 else -1,
            )
        }
    }
}
