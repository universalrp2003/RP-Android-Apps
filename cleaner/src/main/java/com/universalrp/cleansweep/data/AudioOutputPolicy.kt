package com.universalrp.cleansweep.data

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * v3.23 — "Auto-news only on earphones / Bluetooth".
 *
 * Some owners want the screen-off news bulletin to stay private to a headset instead of coming out
 * of the phone speaker in a room. This decides whether a personal audio output is connected, so the
 * automatic path can defer. It is deliberately one-way: a manual tap always plays, and a speaker
 * route (built-in, receiver, or an external speaker the phone reports as `TYPE_SPEAKER`) is NOT
 * "headphones", because the whole point is not surprising people nearby.
 *
 * Only routing state is read. Nothing here inspects media content, call state or contacts.
 */
object AudioOutputPolicy {

    /** Kinds of personal audio output the guard accepts. */
    enum class Route { WIRED, USB, BLUETOOTH_CLASSIC, BLUETOOTH_LE }

    /**
     * `Map<Int, Route>` written out, so a missing platform constant is one readable error instead of
     * a cascade of "cannot infer type parameter" on every line that touches this map.
     */
    private val PERSONAL_TYPES: Map<Int, Route> = mapOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET to Route.WIRED,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES to Route.WIRED,
        AudioDeviceInfo.TYPE_USB_HEADSET to Route.USB,
        AudioDeviceInfo.TYPE_USB_ACCESSORY to Route.USB,
        AudioDeviceInfo.TYPE_USB_DEVICE to Route.USB,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO to Route.BLUETOOTH_CLASSIC,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to Route.BLUETOOTH_CLASSIC,
        // Android 12's LE-audio route is `TYPE_BLE_HEADSET` (there is no TYPE_BLUETOOTH_LE constant).
        // The same name Ramesh Radio's announcer app already uses; it is a compile-time int, so the
        // comparison is simply false on a phone old enough not to have the route.
        AudioDeviceInfo.TYPE_BLE_HEADSET to Route.BLUETOOTH_LE,
    )

    /** Personal-audio outputs Android currently reports as available for playback. Empty when unknown. */
    fun connectedRoutes(context: Context): Set<Route> {
        val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return emptySet()
        val routes = LinkedHashSet<Route>()
        val devices = runCatching { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
        devices?.forEach { device ->
            runCatching { if (device.isSink) PERSONAL_TYPES[device.type]?.let { routes.add(it) } }
        }
        // Some stacks report an active SCO/A2DP path only through the legacy flags, and a
        // getDevices() call can come back empty on a headset that was just connected. Either
        // signal is enough: the cost of a false positive is one deferred announcement.
        runCatching { if (manager.isBluetoothA2dpOn) routes.add(Route.BLUETOOTH_CLASSIC) }
        runCatching { if (manager.isBluetoothScoOn) routes.add(Route.BLUETOOTH_CLASSIC) }
        return routes
    }

    /** True when wired, USB or Bluetooth audio is available — the only routes auto-news may use when guarded. */
    fun headphonesConnected(context: Context): Boolean = connectedRoutes(context).isNotEmpty()
}
