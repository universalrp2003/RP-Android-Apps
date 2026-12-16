package com.universalrp.smartfiles

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.universalrp.smartfiles.core.Item
import java.io.File
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.toArgb
import com.universalrp.smartfiles.core.Names
import java.util.UUID

fun shortcutLabel() = tr("முகப்பில் சேர்", "Add to Home screen")

private const val PIN = "com.universalrp.smartfiles.PIN"

// Only resolve opaque IDs created here, never accept a path from an external intent.
fun pinFile(context: Context, file: File) {
    val accepted = runCatching {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return@runCatching false
        if (!manager.isRequestPinShortcutSupported) return@runCatching false
        val prefs = context.getSharedPreferences(PIN, Context.MODE_PRIVATE)
        val id = prefs.all.entries.firstOrNull { it.value == file.path }?.key ?: UUID.randomUUID().toString()
        prefs.edit().putString(id, file.path).apply()
        val category = Names.category(file.name)
        val drawable = context.getDrawable(if (file.isDirectory) R.drawable.ic_folder else categoryIcon(category))!!.mutate()
        drawable.setTint((if (file.isDirectory) FolderColor else badgeColor(category)).toArgb())
        val artwork = if (file.isDirectory) null else Thumbs.cached(file.path, file.lastModified())
        val shortcut = ShortcutInfo.Builder(context, id)
            .setShortLabel(file.name.ifBlank { file.path })
            .setIcon(Icon.createWithBitmap(artwork ?: drawable.toBitmap(128, 128)))
            .setIntent(Intent(context, MainActivity::class.java).setAction(PIN).putExtra(PIN, id))
            .build()
        manager.requestPinShortcut(shortcut, null)
    }.getOrDefault(false)
    if (!accepted) ui.message = tr("குறுக்குவழி சேர்க்க முடியவில்லை", "Launcher cannot add this shortcut")
}

fun MainActivity.consumePin() {
    if (!ui.access || intent.action != PIN) return
    val id = intent.getStringExtra(PIN) ?: return
    intent.removeExtra(PIN)
    val path = getSharedPreferences(PIN, Context.MODE_PRIVATE).getString(id, null) ?: return
    val file = runCatching { File(path).canonicalFile }.getOrNull()
    if (file == null || !file.exists() || Hub.volumes.none { file.startsWith(it.root) }) {
        ui.message = tr("கோப்பு கிடைக்கவில்லை", "Shortcut target unavailable")
        return
    }
    ui.home()
    if (file.isDirectory) ui.openFolder(file.path) else {
        file.parent?.let { ui.openFolder(it) }
        openItem(this, Item(file.path, file.name, false, file.length(), file.lastModified())) {
            ui.shortcutApk = it
        }
    }
}
