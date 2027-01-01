package com.universalrp.sitekanakku

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider

object ExportShare {
    fun shareText(context: Context, text: String, language: AppLanguage): Boolean = try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, L10n.get(language, "whatsappReport"))
        }
        context.startActivity(Intent.createChooser(intent, L10n.get(language, "shareWhatsApp")))
        true
    } catch (error: Exception) {
        Toast.makeText(context, L10n.get(language, "exportError"), Toast.LENGTH_SHORT).show()
        false
    }

    fun sharePdf(
        context: Context,
        fileName: String,
        text: String,
        language: AppLanguage,
    ): Boolean = try {
        val file = PdfExporter.write(context, fileName, text)
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, L10n.get(language, "exportPdf")).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        true
    } catch (error: Exception) {
        Toast.makeText(context, L10n.get(language, "exportError"), Toast.LENGTH_SHORT).show()
        false
    }
}
