package com.universalrp.smartfiles.core

import java.util.Locale

enum class Category { IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, APK, OTHER }

object Names {
    private const val FORBIDDEN = "/\\:*?\"<>|"

    /**
     * A name Android's shared storage accepts. The characters refused here are the ones a
     * memory card (FAT, exFAT) cannot store; Android refuses them on phone storage too.
     */
    fun isValid(name: String): Boolean {
        if (name.isBlank() || name == "." || name == "..") return false
        if (name.toByteArray(Charsets.UTF_8).size > 255) return false
        if (name.any { it < ' ' || it in FORBIDDEN }) return false
        return !name.endsWith(" ") && !name.endsWith(".")
    }

    /** Makes a name from an archive or a PC storable: forbidden characters become "_". */
    fun sanitize(name: String): String {
        val cleaned = buildString { for (c in name) append(if (c < ' ' || c in FORBIDDEN) '_' else c) }
            .trimEnd(' ', '.')
        var out = cleaned.ifBlank { "_" }
        while (out.toByteArray(Charsets.UTF_8).size > 255) out = out.dropLast(1)
        return if (out == "." || out == "..") "_" else out
    }

    private val doubleExtensions = setOf("tar.gz", "tar.bz2", "tar.xz", "tar.zst")

    /** "photo.jpg" gives ("photo", ".jpg"); "a.tar.gz" gives ("a", ".tar.gz"); ".bashrc" has no extension. */
    fun split(name: String): Pair<String, String> {
        val lower = name.lowercase(Locale.ROOT)
        for (d in doubleExtensions) {
            if (lower.endsWith(".$d") && name.length > d.length + 1) {
                return name.dropLast(d.length + 1) to name.takeLast(d.length + 1)
            }
        }
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return name to ""
        return name.substring(0, dot) to name.substring(dot)
    }

    fun extension(name: String): String = split(name).second.removePrefix(".").lowercase(Locale.ROOT)

    /** "photo.jpg" -> "photo (1).jpg", then "photo (2).jpg", until [exists] says the name is free. */
    fun keepBoth(name: String, isDir: Boolean, exists: (String) -> Boolean): String {
        if (!exists(name)) return name
        val (stem, ext) = if (isDir) name to "" else split(name)
        val match = Regex("""^(.*) \((\d{1,6})\)$""").find(stem)
        val base = match?.groupValues?.get(1) ?: stem
        var n = match?.groupValues?.get(2)?.toInt()?.plus(1) ?: 1
        while (true) {
            val candidate = "$base ($n)$ext"
            if (!exists(candidate)) return candidate
            n++
        }
    }

    private val categories: Map<String, Category> = buildMap {
        fun put(c: Category, list: String) = list.split(' ').forEach { put(it, c) }
        put(Category.IMAGE, "jpg jpeg png gif webp bmp heic heif avif svg dng cr2 nef arw tif tiff ico")
        put(Category.VIDEO, "mp4 mkv webm avi mov 3gp m4v ts flv wmv mpg mpeg")
        put(Category.AUDIO, "mp3 m4a aac flac wav ogg opus wma amr mid midi")
        put(Category.DOCUMENT, "pdf doc docx xls xlsx ppt pptx txt rtf odt ods odp csv epub md html htm xml json log")
        put(Category.ARCHIVE, "zip 7z rar tar gz tgz bz2 tbz2 xz txz zst iso jar")
        put(Category.APK, "apk xapk apks apkm")
    }

    fun category(name: String): Category {
        val lower = name.lowercase(Locale.ROOT)
        if (doubleExtensions.any { lower.endsWith(".$it") }) return Category.ARCHIVE
        return categories[extension(name)] ?: Category.OTHER
    }

    fun extensionsOf(category: Category): List<String> = categories.filterValues { it == category }.keys.sorted()

    /** 1536 -> "1.5 KB". Units of 1024, as most file managers show. */
    fun size(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes / 1024.0
        var unit = 0
        while (value >= 1024 && unit < units.size - 1) { value /= 1024; unit++ }
        return if (value >= 100) String.format(Locale.ROOT, "%.0f %s", value, units[unit])
        else if (value >= 10) String.format(Locale.ROOT, "%.1f %s", value, units[unit])
        else String.format(Locale.ROOT, "%.2f %s", value, units[unit])
    }

    /** Sort key that puts "file2" before "file10". */
    fun natural(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var si = i
                while (si < a.length && a[si] == '0') si++
                var sj = j
                while (sj < b.length && b[sj] == '0') sj++
                var ei = si
                while (ei < a.length && a[ei].isDigit()) ei++
                var ej = sj
                while (ej < b.length && b[ej].isDigit()) ej++
                val la = ei - si
                val lb = ej - sj
                if (la != lb) return la - lb
                val cmp = a.substring(si, ei).compareTo(b.substring(sj, ej))
                if (cmp != 0) return cmp
                i = ei
                j = ej
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
