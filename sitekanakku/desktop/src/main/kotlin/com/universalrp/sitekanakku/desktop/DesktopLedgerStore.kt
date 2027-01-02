package com.universalrp.sitekanakku.desktop

import com.universalrp.sitekanakku.LedgerCodec
import com.universalrp.sitekanakku.LedgerData
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Filesystem repository with the same versioned JSON document as Android. */
class DesktopLedgerStore(private val file: File) {
    val path: String get() = file.path

    @Synchronized
    fun read(): LedgerData {
        if (!file.isFile) return LedgerData()
        return file.bufferedReader(Charsets.UTF_8).use { LedgerCodec.decode(it.readText()) }
    }

    @Synchronized
    fun write(data: LedgerData) {
        file.parentFile?.mkdirs()
        val temporary = File.createTempFile(file.name + ".", ".tmp", file.parentFile)
        try {
            temporary.writeText(LedgerCodec.encode(data), Charsets.UTF_8)
            try {
                Files.move(
                    temporary.toPath(), file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temporary.delete()
        }
    }

    @Synchronized
    fun update(transform: (LedgerData) -> LedgerData): LedgerData {
        val next = transform(read())
        write(next)
        return next
    }

    companion object {
        /** Explicit parameters make the platform contract testable on any OS. */
        fun ledgerFile(
            osName: String = System.getProperty("os.name").orEmpty(),
            appData: String? = System.getenv("APPDATA"),
            home: String = System.getProperty("user.home").orEmpty(),
            xdgConfigHome: String? = System.getenv("XDG_CONFIG_HOME"),
        ): File {
            if (osName.lowercase().contains("win")) {
                val roaming = appData?.takeIf { it.isNotBlank() }
                    ?: File(home, "AppData/Roaming").path
                return File(roaming, "Site Ledger/ledger.json")
            }
            val config = xdgConfigHome?.takeIf { it.isNotBlank() }
                ?: File(home, ".config").path
            return File(config, "site-ledger/ledger.json")
        }
    }
}
