package fr.librexperia.files.core

/** Famille d'un fichier, déduite de son extension : sert à l'icône, au badge et à l'aperçu. */
enum class FileKind(val badge: String, val label: String) {
    Folder("", "Dossier"),
    Image("IMG", "Image"),
    Video("VID", "Vidéo"),
    Audio("SON", "Audio"),
    Pdf("PDF", "Document PDF"),
    Document("DOC", "Document"),
    Spreadsheet("XLS", "Feuille de calcul"),
    Presentation("PPT", "Présentation"),
    Text("TXT", "Texte"),
    Archive("ZIP", "Archive"),
    Apk("APK", "Application Android"),
    Other("", "Fichier");

    /** Aperçu intégré disponible dans l'app. */
    val hasPreview: Boolean
        get() = this == Image || this == Video || this == Audio || this == Pdf || this == Text || this == Archive || this == Apk

    companion object {
        private val byExt: Map<String, FileKind> = buildMap {
            listOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif").forEach { put(it, Image) }
            listOf("mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v").forEach { put(it, Video) }
            listOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "amr", "mid").forEach { put(it, Audio) }
            put("pdf", Pdf)
            listOf("doc", "docx", "odt", "rtf", "pages", "epub").forEach { put(it, Document) }
            listOf("xls", "xlsx", "ods", "numbers").forEach { put(it, Spreadsheet) }
            listOf("ppt", "pptx", "odp", "key").forEach { put(it, Presentation) }
            listOf("txt", "md", "log", "csv", "json", "xml", "html", "htm", "css", "js", "kt", "java", "py", "sh", "ini", "conf", "yml", "yaml", "srt", "vcf", "ics").forEach { put(it, Text) }
            listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz").forEach { put(it, Archive) }
            listOf("apk", "apks", "xapk").forEach { put(it, Apk) }
        }

        fun of(name: String): FileKind = byExt[extensionOf(name)] ?: Other

        /** Extension en minuscules, sans le point ; vide pour « .profile » ou « Makefile ». */
        fun extensionOf(name: String): String {
            val dot = name.lastIndexOf('.')
            return if (dot <= 0 || dot == name.length - 1) "" else name.substring(dot + 1).lowercase()
        }
    }
}
