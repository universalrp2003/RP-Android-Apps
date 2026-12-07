# Phone to Phone 1.3.4

- Completed file downloads and voice messages are saved in **Downloads/Phone to Phone** as well as the encrypted chat inbox. Public copies are **not encrypted**, remain after chat deletion or expiry, and can be read or retained by other apps. Delete them separately in your file manager. The app uses Android scoped storage on Android 10 and newer; Android 8–9 require shared-storage permission. If saving fails, the chat reports it and offers retry while the encrypted file remains available.
- Open uses Android's default app or its app-selection screen, with a read-only grant for the selected file. A suitable viewer must be installed.
- Waiting attachments can be requested and retried, and messages and attachments appear together in time order. Deleting a chat or file here cannot recall copies already received or exported elsewhere.
- Call controls and full-screen video presentation are updated. Android TV audio routing is preserved.

This is an update to `com.rpideas.phonetophone` (version code 8), signed with the same RP Ideas certificate as 1.3.3. Older app versions may not read the newer encrypted chat format; do not downgrade without protecting important data.

The owner previously reported TV audio and video working in an earlier build. The exact 1.3.4 release bytes and the new download behavior have not been independently tested on physical phones or TV devices. Automated checks and an emulator do not prove compatibility on every Android device.
