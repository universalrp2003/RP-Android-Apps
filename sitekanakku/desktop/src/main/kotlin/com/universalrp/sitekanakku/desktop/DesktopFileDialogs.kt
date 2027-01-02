package com.universalrp.sitekanakku.desktop

import java.io.File
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

/** Native Open/Save dialogs; no Android intent or SAF APIs are involved. */
object DesktopFileDialogs {
    private fun <T> onEdt(call: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return call()
        var result: T? = null
        var failure: Throwable? = null
        SwingUtilities.invokeAndWait {
            try { result = call() } catch (throwable: Throwable) { failure = throwable }
        }
        failure?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun chooser(title: String, initial: File?, filter: FileNameExtensionFilter, save: Boolean): File? = onEdt {
        val dialog = JFileChooser(initial)
        dialog.dialogTitle = title
        dialog.fileFilter = filter
        val choice = if (save) dialog.showSaveDialog(null) else dialog.showOpenDialog(null)
        if (choice != JFileChooser.APPROVE_OPTION) return@onEdt null
        val selected = dialog.selectedFile
        val extension = filter.extensions.firstOrNull() ?: return@onEdt selected
        if (save && !selected.name.lowercase().endsWith(".$extension")) {
            File(selected.absolutePath + ".$extension")
        } else selected
    }

    fun openJson(): File? = chooser(
        "Open Site Ledger JSON backup", null, FileNameExtensionFilter("JSON (*.json)", "json"), false,
    )

    fun saveJson(initial: File): File? = chooser(
        "Save Site Ledger JSON backup", initial, FileNameExtensionFilter("JSON (*.json)", "json"), true,
    )

    fun saveCsv(initial: File): File? = chooser(
        "Export Site Ledger CSV", initial, FileNameExtensionFilter("CSV (*.csv)", "csv"), true,
    )

    fun savePdf(initial: File): File? = chooser(
        "Export Site Ledger PDF report", initial, FileNameExtensionFilter("PDF (*.pdf)", "pdf"), true,
    )
}
