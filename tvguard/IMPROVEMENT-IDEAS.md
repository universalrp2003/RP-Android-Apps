# Android TV Guard — proposed improvements

These are proposals, not claims that changes have shipped or that a TV's physical hardware has been verified.

1. **Explain storage figures together.** Show Android's allocatable space alongside `/data` filesystem free space, in both decimal GB and binary GiB. Explain reclaimable cache, different APIs, and why a smaller user-data partition does not prove fraud or measure the whole chip. Never multiply free space by a presumed disk size or write a disk-filling test.
2. **Make memory actions honest and safe.** Present the before/after available RAM as a snapshot, including decreases, not guaranteed memory freed. Android 14 limits ordinary apps' ability to kill other apps. A future per-app action could open Android's app-information screen for a user-controlled force stop instead of claiming a third-party process has stopped.
3. **Read-only diagnostics for locked debugging.** Show whether developer settings, USB debugging, wireless debugging and Shizuku status are readable; distinguish disabled, unavailable and unknown. Link to official Settings without silently enabling debugging or granting access. Box models and carrier firmware vary: a community workaround for one model is not evidence it works on another. Never bundle an unverified unlock APK or ask the user to factory reset.
4. **Protect local data and avoid surprise cleanup.** Preview candidate files with sizes and locations; require explicit selection and confirmation before deleting anything. Never erase app data, favorites, recordings or reset the TV as a troubleshooting step.
5. **Make the TV remote experience clearer.** Improve focus contrast, large-text layout and a short explanation for unavailable buttons; verify with D-pad and screen reader on a TV emulator and the owner's box.
6. **Explain the overlay.** Label each metric and its units, and distinguish Wi-Fi signal from internet availability; let users place or hide it easily without claiming unmeasured accuracy.
7. **Read-only troubleshooting export.** An opt-in report could summarize app version, platform-reported model and capacity readings, with a preview that removes network identifiers, serial numbers, installed-app names and paths by default. Never upload automatically.

The initial 1.5.12 candidate addresses honest memory-change reporting and explanatory text only. It does not increase physical RAM, unlock Airtel debugging, verify storage chip capacity, or implement the other proposals.
