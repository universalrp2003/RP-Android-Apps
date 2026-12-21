package com.universalrp.tvguard.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.universalrp.tvguard.R
import com.universalrp.tvguard.web.HubRemote
import com.universalrp.tvguard.web.HubShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HomeBluetoothDevice(val id: String, val name: String, val connectedAudio: Boolean, val connectedLink: Boolean, val paired: Boolean)

/** Explicit, ephemeral discovery: no device addresses leave memory or enter the report. */
@SuppressLint("MissingPermission")
@Composable
internal fun TvHomeControls(context: Context, onRecent: () -> Unit) {
    val app = remember { context.applicationContext }
    val manager = remember { app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager }
    val adapter = remember { manager?.adapter }
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<HomeBluetoothDevice>>(emptyList()) }
    var notice by remember { mutableIntStateOf(R.string.home_bt_initial) }
    var pendingPower by remember { mutableStateOf<String?>(null) }
    var discovering by remember { mutableStateOf(false) }
    val seen = remember { mutableMapOf<String, BluetoothDevice>() }
    val audio = remember { mutableSetOf<String>() }
    // ACL events indicate a connection observed while this screen is active; they are not
    // a complete initial inventory, particularly for a remote already connected at startup.
    val connectedLinks = remember { mutableSetOf<String>() }
    val connectedGatt = remember { mutableSetOf<String>() }
    val profiles = remember { mutableMapOf<Int, BluetoothProfile>() }
    var active by remember { mutableStateOf(true) }
    val required = remember {
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    fun allowed() = required.all { ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED }
    fun update() {
        if (!allowed()) { devices = emptyList(); return }
        val paired = try { adapter?.bondedDevices.orEmpty() } catch (_: SecurityException) { emptySet() }
        val all = (paired + seen.values).distinctBy { it.address }
        devices = all.mapNotNull { device ->
            try { HomeBluetoothDevice(device.address, device.name?.takeIf { it.isNotBlank() } ?: app.getString(R.string.home_bt_unnamed), device.address in audio, device.address in connectedLinks || device.address in connectedGatt, device.bondState == BluetoothDevice.BOND_BONDED) }
            catch (_: SecurityException) { null }
        }.sortedWith(compareByDescending<HomeBluetoothDevice> { it.connectedAudio || it.connectedLink }.thenByDescending { it.paired }.thenBy { it.name.lowercase() }).take(30)
    }
    val listener = remember {
        object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (!active) { try { adapter?.closeProfileProxy(profile, proxy) } catch (_: SecurityException) { }; return }
                profiles[profile] = proxy
                try {
                    audio.clear()
                    profiles.values.flatMap { it.connectedDevices }.forEach { audio.add(it.address); seen[it.address] = it }
                    update()
                } catch (_: SecurityException) { notice = R.string.home_bt_permission }
            }
            override fun onServiceDisconnected(profile: Int) { profiles.remove(profile); audio.clear(); update() }
        }
    }
    fun refresh() {
        if (!allowed()) { notice = R.string.home_bt_permission; return }
        try {
            if (adapter == null) { notice = R.string.home_bt_unsupported; return }
            if (!adapter.isEnabled) { seen.clear(); audio.clear(); connectedLinks.clear(); connectedGatt.clear(); devices = emptyList(); notice = R.string.home_bt_off; return }
            adapter.bondedDevices.forEach { seen[it.address] = it }
            // Public GATT/GATT_SERVER status can identify some already-connected BLE remotes.
            // Classic HID and vendor-specific profiles may still be unreported.
            connectedGatt.clear()
            listOf(BluetoothProfile.GATT, BluetoothProfile.GATT_SERVER).forEach { profile ->
                try { manager?.getConnectedDevices(profile)?.forEach { connectedGatt.add(it.address); seen[it.address] = it } }
                catch (_: Exception) { /* Unsupported profiles are unknown, not disconnected. */ }
            }
            audio.clear()
            profiles.values.flatMap { it.connectedDevices }.forEach { audio.add(it.address); seen[it.address] = it }
            listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET).forEach { profile ->
                if (!profiles.containsKey(profile)) adapter.getProfileProxy(app, listener, profile)
            }
            update(); notice = R.string.home_bt_partial
        } catch (_: SecurityException) { notice = R.string.home_bt_permission }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    fun requestOrRefresh() { if (allowed()) refresh() else permissions.launch(required) }
    fun scan() {
        if (!allowed()) { permissions.launch(required); return }
        try {
            if (adapter == null || !adapter.isEnabled) { notice = R.string.home_bt_off; return }
            seen.clear(); refresh()
            discovering = adapter.startDiscovery()
            notice = if (discovering) R.string.home_bt_scanning else R.string.home_bt_scan_failed
        } catch (_: SecurityException) { notice = R.string.home_bt_permission }
    }
    LaunchedEffect(Unit) { if (allowed()) refresh() }
    DisposableEffect(adapter) {
        active = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        @Suppress("DEPRECATION") val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        try { if (device != null && allowed() && seen.size < 100) { seen[device.address] = device; update() } } catch (_: SecurityException) { }
                    }
                    BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        @Suppress("DEPRECATION") val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        try {
                            if (device != null && allowed()) {
                                if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED) { connectedLinks.add(device.address); seen[device.address] = device }
                                else connectedLinks.remove(device.address)
                                refresh()
                            }
                        } catch (_: SecurityException) { notice = R.string.home_bt_permission }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> { discovering = false; notice = R.string.home_bt_partial; update() }
                    BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothDevice.ACTION_BOND_STATE_CHANGED,
                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> refresh()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND); addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED); addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED); addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose {
            active = false
            app.unregisterReceiver(receiver)
            try { if (allowed()) { adapter?.cancelDiscovery(); profiles.forEach { (profile, proxy) -> adapter?.closeProfileProxy(profile, proxy) } } } catch (_: SecurityException) { }
        }
    }
    val action = pendingPower
    if (action != null) AlertDialog(
        onDismissRequest = { pendingPower = null },
        title = { Text(stringResource(if (action == "restart") R.string.home_restart_confirm else R.string.home_off_confirm)) },
        text = { Text(stringResource(R.string.home_power_explain)) },
        confirmButton = { TvFocusButton(stringResource(R.string.home_confirm), {
            pendingPower = null
            scope.launch {
                val command = HubRemote.powerCommand(action)
                val ok = command != null && withContext(Dispatchers.IO) { HubShell.run(command) }
                if (!ok) Toast.makeText(app, R.string.home_power_unavailable, Toast.LENGTH_LONG).show()
            }
        }) },
        dismissButton = { TvFocusButton(stringResource(R.string.care_cancel), { pendingPower = null }, modifier = Modifier.testTag("home-power-cancel")) }
    )
    Column(Modifier.fillMaxWidth().background(Color(0xFF111C2D), RoundedCornerShape(12.dp)).border(1.dp, Color(0xFF29415A), RoundedCornerShape(12.dp)).padding(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
            Text(stringResource(R.string.home_bt_title), color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            TvFocusButton(stringResource(R.string.recent_button), onRecent, modifier = Modifier.testTag("home-recents"))
            TvFocusButton(stringResource(R.string.home_bt_refresh), { requestOrRefresh() }, modifier = Modifier.testTag("home-bt-refresh"))
            TvFocusButton(stringResource(if (discovering) R.string.home_bt_scanning_button else R.string.home_bt_scan), { scan() }, modifier = Modifier.testTag("home-bt-scan"))
            TvFocusButton(stringResource(R.string.home_bt_settings), {
                val opened = try { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
                    catch (_: Exception) { false }
                if (!opened) {
                    try {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        Toast.makeText(app, R.string.home_bt_open_general, Toast.LENGTH_LONG).show()
                    } catch (_: Exception) { Toast.makeText(app, R.string.care_settings_unavailable, Toast.LENGTH_LONG).show() }
                }
            })
            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
            TvFocusButton(stringResource(R.string.home_restart), { pendingPower = "restart" }, modifier = Modifier.testTag("home-restart"))
            Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(20.dp))
            TvFocusButton(stringResource(R.string.home_power_off), { pendingPower = "off" }, color = Color(0xFFF87171), modifier = Modifier.testTag("home-power-off"))
        }
        Spacer(Modifier.height(5.dp))
        if (devices.isEmpty()) Text(stringResource(notice), color = Color.LightGray, fontSize = 12.sp)
        else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(devices, key = { it.id }) { device ->
                    Row(Modifier.background(Color(0xFF1E3045), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, tint = if (device.connectedAudio || device.connectedLink) Color(0xFF6EE7B7) else Color.LightGray, modifier = Modifier.size(15.dp))
                        Text(" ${device.name} · " + stringResource(if (device.connectedAudio) R.string.home_bt_connected_audio else if (device.connectedLink) R.string.home_bt_connected_link else if (device.paired) R.string.home_bt_paired_unknown else R.string.home_bt_found_unknown),
                            color = if (device.connectedAudio || device.connectedLink) Color(0xFF6EE7B7) else Color.LightGray, fontSize = 12.sp)
                    }
                }
            }
            Text(stringResource(notice), color = Color.LightGray, fontSize = 11.sp, maxLines = 1)
        }
    }
}
