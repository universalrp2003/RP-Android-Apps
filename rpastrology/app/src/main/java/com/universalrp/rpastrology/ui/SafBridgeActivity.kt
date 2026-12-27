package com.universalrp.rpastrology.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ProfileJson
import com.universalrp.rpastrology.engine.ProfileStore

/**
 * Invisible trampoline for SAF JSON backup export/import (0.7.0 fix).
 *
 * The launchers are registered here as activity properties — i.e.
 * before onCreate/STARTED, the textbook-safe timing — instead of
 * inside Compose. Some OEM builds (notably MIUI) crash when a
 * launcher is registered mid-composition; this pattern avoids the
 * ActivityResultRegistry-in-Compose path entirely. The activity is
 * translucent, shows nothing, and finishes as soon as the picker
 * returns; all file work happens on-device with the user's chosen
 * document only.
 */
class SafBridgeActivity : ComponentActivity() {

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                val text = ProfileJson.encodeBackup(
                    ProfileStore(this).load(),
                    AstrologySettings.load(this)
                )
                contentResolver.openOutputStream(uri)?.use {
                    it.write(text.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            Toast.makeText(
                this,
                getString(if (ok) R.string.json_exported_toast else R.string.json_import_failed),
                Toast.LENGTH_LONG
            ).show()
        }
        finish()
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var importedCount = 0
            val ok = runCatching {
                val text = contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                } ?: error("unreadable")
                val (importedProfiles, importedSettings) =
                    ProfileJson.decodeBackup(text) ?: error("bad backup")
                val store = ProfileStore(this)
                val existingIds = store.load().map { it.id }.toSet()
                val fresh = importedProfiles.filter { it.id !in existingIds }
                importedCount = fresh.size
                val merged = store.load() + fresh
                store.saveAll(merged)
                AstrologySettings.save(this, importedSettings)
                true
            }.getOrDefault(false)
            Toast.makeText(
                this,
                if (ok) getString(R.string.json_imported_count, importedCount)
                else getString(R.string.json_import_failed),
                Toast.LENGTH_LONG
            ).show()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.getStringExtra(EXTRA_MODE)) {
            MODE_EXPORT -> exportLauncher.launch("rp_astrology_charts_backup.json")
            MODE_IMPORT -> // Xiaomi/MIUI-safe MIME set (owner 0.8.0): some MIUI pickers
            // return nothing for a bare application/json filter.
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            else -> finish()
        }
    }

    companion object {
        private const val EXTRA_MODE = "saf_mode"
        private const val MODE_EXPORT = "export"
        private const val MODE_IMPORT = "import"

        fun exportIntent(context: Context): Intent =
            Intent(context, SafBridgeActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_EXPORT)

        fun importIntent(context: Context): Intent =
            Intent(context, SafBridgeActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_IMPORT)
    }
}
