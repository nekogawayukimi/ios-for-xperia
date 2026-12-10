package fr.librexperia.files.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Compression et décompression ZIP (java.util.zip), protégées contre les chemins sortants (« zip slip »). */
object ZipTools {
    data class Entry(val name: String, val size: Long, val isDir: Boolean)

    /** Compresse [sources] dans [destDir] : « Nom.zip » pour un seul élément, sinon « Archive.zip ». */
    fun compress(sources: List<File>, destDir: File): File {
        require(sources.isNotEmpty())
        val desired = if (sources.size == 1) "${Names.split(sources[0].name).first.ifEmpty { sources[0].name }}.zip" else "Archive.zip"
        val target = File(destDir, Names.unique(desired, destDir.list()?.toSet() ?: emptySet()))
        try {
            ZipOutputStream(BufferedOutputStream(target.outputStream())).use { zip ->
                for (src in sources) add(zip, src, src.name)
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return target
    }

    private fun add(zip: ZipOutputStream, file: File, path: String) {
        if (file.isDirectory) {
            zip.putNextEntry(ZipEntry("$path/").apply { time = file.lastModified() })
            zip.closeEntry()
            file.listFiles()?.sortedBy { it.name }?.forEach { add(zip, it, "$path/${it.name}") }
        } else {
            zip.putNextEntry(ZipEntry(path).apply { time = file.lastModified() })
            BufferedInputStream(file.inputStream()).use { it.copyTo(zip, 256 * 1024) }
            zip.closeEntry()
        }
    }

    /** Contenu d'une archive, pour l'aperçu. */
    fun list(zipFile: File, limit: Int = 2000): List<Entry> = ZipFile(zipFile).use { zf ->
        zf.entries().asSequence().take(limit).map { Entry(it.name, it.size, it.isDirectory) }.toList()
    }

    /**
     * Décompresse dans un dossier frère portant le nom de l'archive (« Archive 2 » si pris).
     * Retourne le dossier créé.
     */
    fun extract(zipFile: File, destDir: File = zipFile.parentFile!!): File {
        val base = Names.split(zipFile.name).first.ifEmpty { "Archive" }
        val out = File(destDir, Names.unique(base, destDir.list()?.toSet() ?: emptySet()))
        if (!out.mkdirs()) throw FileOps.OpException("Impossible de créer « ${out.name} ».")
        val root = out.canonicalPath + File.separator
        try {
            ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    val f = File(out, e.name)
                    if (!(f.canonicalPath + File.separator).startsWith(root)) {
                        throw FileOps.OpException("Archive refusée : chemin « ${e.name} » hors du dossier.")
                    }
                    if (e.isDirectory) {
                        f.mkdirs()
                    } else {
                        f.parentFile?.mkdirs()
                        f.outputStream().use { zin.copyTo(it, 256 * 1024) }
                        if (e.time > 0) f.setLastModified(e.time)
                    }
                    zin.closeEntry()
                }
            }
        } catch (e: Exception) {
            out.deleteRecursively()
            throw e
        }
        return out
    }
}
