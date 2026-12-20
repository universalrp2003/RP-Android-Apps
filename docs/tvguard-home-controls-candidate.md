# TV Guard home controls — candidate testing

The Bluetooth controls add Android's Nearby Devices runtime permissions
(`BLUETOOTH_CONNECT` and `BLUETOOTH_SCAN` on Android 12+) and, on Android 11
and earlier, location permission for discovery. Bluetooth is optional; the app
asks only when the user chooses Refresh or Scan, and does not pair devices.
Discovery is temporary and does not upload device names or addresses.

Connected audio profiles are reported when Android makes them available. Other
paired or discovered devices are labelled with an unknown connection state;
Android does not expose a complete connected-device inventory to ordinary apps.
The OS Bluetooth settings screen handles pairing and connection. The list is
limited and may be incomplete, especially when the platform filters discovery.

Restart and shutdown require an explicitly confirmed request and a working root
or authorized Shizuku shell. They may be unavailable on unprivileged TVs. The
app does not attempt to bypass Android's power restrictions.

**Release gate:** these new dangerous permissions require physical-device
installation evidence for the exact tested APK before publication under the
repository's release rules. A signed CI artifact is an unpublished candidate,
not evidence of physical testing. The candidate verification prints the APK
permission delta but does not waive the publication gate.
