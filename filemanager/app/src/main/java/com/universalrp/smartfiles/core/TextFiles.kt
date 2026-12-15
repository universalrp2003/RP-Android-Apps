package com.universalrp.smartfiles.core

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Reading and saving text for the built-in viewer and editor.
 *
 * A file is offered for changing only when every byte of it can be written back exactly as it
 * was: it must be whole, and valid UTF-8. Anything else (too large, another encoding, not text
 * at all) is shown but cannot be changed here, so the editor never damages a file by saving it.
 * A save goes into a new file beside the old one, which takes the old one's place only when it
 * is complete; a save that breaks off leaves the old file as it was.
 */
object TextFiles {
    /** The most that is read for showing. A longer file is shown from its start. */
    const val VIEW_LIMIT = 2 * 1024 * 1024
    /** The largest file that can be changed here. */
    const val EDIT_LIMIT = 256 * 1024

    private val kinds = setOf(
        "txt", "log", "md", "markdown", "json", "xml", "csv", "tsv", "html", "htm", "css", "js", "ts", "kt", "kts", "java",
        "py", "sh", "bat", "cmd", "ini", "conf", "cfg", "yaml", "yml", "toml", "properties", "gradle", "srt", "vtt", "lrc",
        "sub", "sql", "c", "h", "cpp", "hpp", "cs", "php", "rb", "go", "rs", "tex", "nfo", "m3u", "m3u8", "pls", "cue",
        "env", "list", "diff", "patch", "pem", "crt",
    )

    /** A kind of file that a tap opens in the text viewer. */
    fun isText(name: String): Boolean = Names.extension(name) in kinds

    enum class ReadOnly { TOO_LARGE, NOT_UTF8 }

    /**
     * @param text what is shown; line ends are "\n" when [crlf] is true
     * @param bom the file begins with the UTF-8 mark, which is not part of [text]
     * @param crlf every line of the file ends with "\r\n"; a save writes them that way again
     * @param readOnly why the file cannot be changed here, or null when it can
     * @param cut only the start of the file is in [text]
     */
    class Loaded(val text: String, val bom: Boolean, val crlf: Boolean, val readOnly: ReadOnly?, val cut: Boolean,
                 val modified: Long, val size: Long)

    private fun strict(bytes: ByteArray, from: Int): String? = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, from, bytes.size - from)).toString()
    } catch (e: CharacterCodingException) { null }

    @Throws(IOException::class)
    fun load(file: File): Loaded {
        val modified = file.lastModified()
        val size = file.length()
        val want = minOf(size, VIEW_LIMIT.toLong()).toInt()
        val bytes = ByteArray(want)
        var got = 0
        FileInputStream(file).use { input ->
            while (got < want) {
                val n = input.read(bytes, got, want - got)
                if (n < 0) break
                got += n
            }
        }
        val data = if (got == want) bytes else bytes.copyOf(got)
        val cut = size > data.size
        val bom = data.size >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte()
        val utf16 = data.size >= 2 && ((data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte()) || (data[0] == 0xFE.toByte() && data[1] == 0xFF.toByte()))
        val exact = if (cut || utf16 || data.any { it == 0.toByte() }) null else strict(data, if (bom) 3 else 0)
        if (exact == null) {
            // Shown as well as it can be; never written back.
            val shown = if (utf16) String(data, Charsets.UTF_16) else String(data, if (bom) 3 else 0, data.size - (if (bom) 3 else 0), Charsets.UTF_8)
            return Loaded(shown.replace("\r\n", "\n"), bom, false, if (cut) ReadOnly.TOO_LARGE else ReadOnly.NOT_UTF8, cut, modified, size)
        }
        // Only when every line end is "\r\n" can they be put back exactly; a file that mixes
        // both kinds keeps its "\r" characters in the text, and they are saved where they were.
        val crlf = exact.contains("\r\n") && !Regex("(?<!\r)\n|\r(?!\n)").containsMatchIn(exact)
        return Loaded(if (crlf) exact.replace("\r\n", "\n") else exact, bom, crlf,
            if (size > EDIT_LIMIT) ReadOnly.TOO_LARGE else null, false, modified, size)
    }

    /** The bytes a save writes for [text]. */
    fun encode(text: String, bom: Boolean, crlf: Boolean): ByteArray {
        val body = (if (crlf) text.replace("\r\n", "\n").replace("\n", "\r\n") else text).toByteArray(Charsets.UTF_8)
        return if (bom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body else body
    }

    /** True when the file is still the one that was read: nothing else has written it since. */
    fun unchanged(file: File, loaded: Loaded): Boolean = file.isFile && file.lastModified() == loaded.modified && file.length() == loaded.size

    /**
     * Writes [text] in place of [file]. The new content is written and flushed to the storage
     * under another name first; a failure before the exchange leaves [file] untouched.
     */
    @Throws(IOException::class)
    fun save(file: File, text: String, bom: Boolean, crlf: Boolean) {
        val dir = file.absoluteFile.parentFile ?: throw IOException("no folder")
        val part = File(dir, ".sfm-" + UUID.randomUUID().toString().take(8) + ".part")
        try {
            FileOutputStream(part).use { out ->
                out.write(encode(text, bom, crlf))
                out.flush()
                out.fd.sync()
            }
            try {
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: IOException) {
            part.delete()
            throw e
        } catch (e: RuntimeException) {
            part.delete()
            throw IOException(e)
        }
    }
}
