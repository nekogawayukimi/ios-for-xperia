package fr.librexperia.files.core

import java.io.File
import java.io.IOException

/** Opérations sur les fichiers, en java.io pur (testables sur la JVM). */
object FileOps {
    class OpException(message: String) : IOException(message)

    fun isInside(child: File, parent: File): Boolean {
        val c = child.canonicalPath
        val p = parent.canonicalPath
        return c == p || c.startsWith(p.trimEnd('/') + "/")
    }

    private fun takenNames(dir: File): Set<String> = dir.list()?.toSet() ?: emptySet()

    /** Copie [src] dans [destDir] ; renomme en « nom 2 » si le nom est pris. Retourne la copie. */
    fun copyInto(src: File, destDir: File, onProgress: (Long) -> Unit = {}): File {
        if (!src.exists()) throw OpException("« ${src.name} » n'existe plus.")
        if (src.isDirectory && isInside(destDir, src)) throw OpException("Impossible de copier « ${src.name} » dans lui-même.")
        if (!destDir.isDirectory && !destDir.mkdirs()) throw OpException("Dossier de destination inaccessible.")
        val target = File(destDir, Names.unique(src.name, takenNames(destDir)))
        copyRecursive(src, target, onProgress)
        return target
    }

    private fun copyRecursive(src: File, target: File, onProgress: (Long) -> Unit) {
        if (src.isDirectory) {
            if (!target.mkdirs() && !target.isDirectory) throw OpException("Impossible de créer « ${target.name} ».")
            src.listFiles()?.forEach { copyRecursive(it, File(target, it.name), onProgress) }
        } else {
            src.inputStream().use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw OpException("Opération annulée.")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        onProgress(n.toLong())
                    }
                }
            }
            target.setLastModified(src.lastModified())
        }
    }

    /** Déplace [src] dans [destDir] (renommage direct si même volume, sinon copie puis suppression). */
    fun moveInto(src: File, destDir: File): File {
        if (!src.exists()) throw OpException("« ${src.name} » n'existe plus.")
        if (src.parentFile?.canonicalPath == destDir.canonicalPath) return src
        if (src.isDirectory && isInside(destDir, src)) throw OpException("Impossible de déplacer « ${src.name} » dans lui-même.")
        if (!destDir.isDirectory && !destDir.mkdirs()) throw OpException("Dossier de destination inaccessible.")
        val target = File(destDir, Names.unique(src.name, takenNames(destDir)))
        if (src.renameTo(target)) return target
        copyRecursive(src, target) {}
        if (!src.deleteRecursively()) throw OpException("La copie a réussi mais « ${src.name} » n'a pas pu être retiré.")
        return target
    }

    fun rename(src: File, newName: String): File {
        Names.validate(newName)?.let { throw OpException(it) }
        if (newName == src.name) return src
        val target = File(src.parentFile, newName)
        // Changement de casse seule : passer par un nom temporaire (systèmes insensibles à la casse).
        if (target.exists() && !newName.equals(src.name, ignoreCase = true)) throw OpException("Le nom « $newName » est déjà utilisé.")
        if (newName.equals(src.name, ignoreCase = true)) {
            val tmp = File(src.parentFile, ".renommage-${System.nanoTime()}")
            if (!src.renameTo(tmp) || !tmp.renameTo(target)) throw OpException("Impossible de renommer « ${src.name} ».")
            return target
        }
        if (!src.renameTo(target)) throw OpException("Impossible de renommer « ${src.name} ».")
        return target
    }

    fun createFolder(parent: File, desired: String = "Nouveau dossier"): File {
        Names.validate(desired)?.let { throw OpException(it) }
        val dir = File(parent, Names.unique(desired, takenNames(parent)))
        if (!dir.mkdirs()) throw OpException("Impossible de créer le dossier.")
        return dir
    }

    fun duplicate(src: File): File = copyInto(src, src.parentFile ?: throw OpException("Dossier parent inaccessible."))

    /** Taille totale (dossiers parcourus récursivement) et nombre de fichiers. */
    fun measure(file: File): Pair<Long, Int> {
        if (!file.isDirectory) return file.length() to 1
        var size = 0L
        var count = 0
        file.walkTopDown().forEach { if (it.isFile) { size += it.length(); count++ } }
        return size to count
    }
}
