package fr.librexperia.files.data

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import java.io.File

/** Emplacement de stockage monté : mémoire interne, carte microSD ou clé USB. */
data class Volume(
    val id: String,
    val label: String,
    val root: File,
    val primary: Boolean,
    val removable: Boolean,
) {
    val free: Long get() = runCatching { root.usableSpace }.getOrDefault(0L)
    val total: Long get() = runCatching { root.totalSpace }.getOrDefault(0L)
}

object Volumes {
    fun list(context: Context): List<Volume> {
        val sm = context.getSystemService(StorageManager::class.java)
        val result = mutableListOf<Volume>()
        val removableCount = sm.storageVolumes.count { it.isRemovable && it.state == Environment.MEDIA_MOUNTED }
        for (v in sm.storageVolumes) {
            if (v.state != Environment.MEDIA_MOUNTED && v.state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
            val dir = v.directory ?: continue
            val desc = runCatching { v.getDescription(context) }.getOrNull().orEmpty()
            val label = when {
                v.isPrimary -> "Sur ce téléphone"
                desc.contains("USB", ignoreCase = true) -> desc
                removableCount > 1 && desc.isNotBlank() -> desc
                else -> "Carte microSD"
            }
            result += Volume(v.uuid ?: "primary", label, dir, v.isPrimary, v.isRemovable)
        }
        if (result.none { it.primary }) {
            result.add(0, Volume("primary", "Sur ce téléphone", Environment.getExternalStorageDirectory(), primary = true, removable = false))
        }
        return result.sortedBy { !it.primary }
    }

    fun of(context: Context, path: String): Volume? =
        list(context).filter { path == it.root.absolutePath || path.startsWith(it.root.absolutePath + "/") }
            .maxByOrNull { it.root.absolutePath.length }
}
