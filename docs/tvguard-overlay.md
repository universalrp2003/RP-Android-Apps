# Android TV Guard — the status strip over other apps

The strip draws six readings on top of whatever is on screen:

**processor load · free RAM · free storage · temperature · internet quality · today's data use**

The sixth, data use, is new in **1.5.10** (published 14 December 2026; built as the 1.5.9 candidate); 1.5.7 and earlier
show the first five.

It is off by default. It sits at the **top** of the screen, on one line, with no panel behind
it. It can be moved.

## Turning it on

1. **Tools & Settings → Expert settings** → turn on the master switch.
2. Turn on **Status pill over other apps** (it is first in the list).
3. Grant **Display over other apps** when asked. Android does not allow this from a normal
   dialog: it opens a system page, and the app re-checks when you come back.

The **Status bar** switch above it is separate and only controls the in-app header (the app
name and clock). Turning it off does **not** turn the strip off.

## Moving the strip

A remote has no pointer, so the strip is positioned with buttons, not by dragging:

**Tools & Settings → the `Pill: …` row → ◀ ▶ ▲ ▼**

Each press moves it one step and it is saved immediately, including across restarts and
app updates. In 1.3 and earlier a position saved by an older version could keep the strip
mid-screen after an update; that saved position is now discarded once so the strip returns
to the top.

## What each reading means, and what it does not mean

| Reading | Example | Source | Honest limitation |
|---|---|---|---|
| Processor load | `98%` | `/proc/stat` counters, about every 2.5 s | Percentage of processor **busy time**, for the whole device. It is not clock speed and not one app. |
| Free RAM | `846 MB` | `ActivityManager.MemoryInfo` | What Android reports as available. Some is reclaimable cache, so the TV can free more under pressure. |
| Free storage | `26.0 GB` | `StorageManager` volumes, largest real one | **Changed in 1.4.** This used to read the data partition alone, which is a small slice of the drive: a 16 GB TV showed "26.0 GB free", which cannot be true. The figure now comes from the roomiest volume that exists, and a value larger than its own capacity is rejected rather than shown. |
| Temperature | `43.2 °C` | `/sys/class/thermal/thermal_zone*`, hottest readable zone | **Not every TV exposes a sensor.** Many OEM builds expose none to an unprivileged app, and some report `0`, which means uncalibrated rather than 0 °C. Then the strip shows `-- °C`. This is the SoC sensor, not room temperature. |
| Internet quality | `good` / `medium` / `bad` | Real TCP latency to public DNS, about every 15 s | Actual round-trip latency, not download speed. `offline` means no usable connection. Shows `--` when nothing can be measured. |
| Data use today (**since 1.5.10**) | `500 MB ↓ 345 MB ↑` | Android's whole-TV byte counters (`TrafficStats`), about every 5 s | Download first, then upload. Every app and every connection on the TV, **local-network traffic included**; not what one app used and not necessarily what the internet provider bills. White, never coloured: it is an amount, not a verdict. `-- ↓ -- ↑` when the TV keeps no counters. See [below](#data-use-today-and-this-month). |
| Security shield (opt-in, **1.5.2**) | `secure` / `review` / `alert` | The Security audit's five findings, sampled about every 60 s | Off by default. Turned on inside **Expert settings → Security audit**; adds a sixth cell and needs the pill on. See [tvguard-security-audit.md](tvguard-security-audit.md). |

Internet quality is a single colour-coded word on purpose: it carries the meaning without
turning the strip into a sentence.

## Colour thresholds

| Reading | Green | Yellow | Red |
|---|---|---|---|
| Processor load | under 50% | 50–80% | over 80% |
| Free RAM | over 25% of total | 12–25% | under 12% |
| Free storage | over 20% of total | 8–20% | under 8% |
| Temperature | under 55 °C | 55–70 °C | over 70 °C |
| Internet quality | under 60 ms | 60–150 ms | over 150 ms |
| Security shield (opt-in) | no alerts, no warnings | no alerts, one or more warnings | one or more alerts |

A reading that cannot be measured is shown in grey, never as a guessed green value; the shield says `unavailable`.

## Data use: today and this month

*1.5.9 candidate, not published. The owner saw the strip reading on a real TV with the 1.5.8
test build (14 December 2026: `31 KB ↓ 24 KB ↑` right of `good`). Everything else below is what
the code does and what its tests check.*

**Where it shows.** On the strip, directly right of the internet-quality word: today's download
and upload. In **Tools & Settings**, the first card is **Data usage** (shown while the strip is
on) with today's figure on it; pressing OK opens a screen with **Today** and **This month** side
by side, each with Download ↓, Upload ↑ and Total.

The 1.5.8 test build showed the totals only as one small grey line under the `Pill: …` row. On
the TV the owner could not find it ("Where to find total usage there is no extra menu in
settings"), so 1.5.9 replaced that line with the card and the screen.

**When it starts again.** Today's figure at midnight; the month's total on the 1st. Both follow
the TV's own time zone. There is no button to reset them and no way to choose a different day of
the month.

**Units.** `KB`, `MB`, `GB`, with 1 GB = 1,000 MB as on Android's own data-usage screen. Values
are cut, not rounded up: 1,259 MB shows as `1.25 GB`.

**Where the numbers come from.** Android keeps two counters for the whole TV: bytes received and
bytes sent since the TV was switched on. TV Guard reads them (no permission, no "usage access"
page) and adds the difference between two readings to the totals. The totals are saved in one
small private file about every 30 seconds while they change, and immediately when the TV goes
to standby, shuts down or the strip is closed. Nothing is sent anywhere.

**What is and is not counted**

| Situation | What happens |
|---|---|
| The strip is on | Everything the TV sends and receives is counted, about every 5 seconds. |
| The strip was off for a while, the TV stayed on | The next reading catches up. If the gap stayed inside one day it counts for today and the month; if it crossed midnight, for the month only; if it crossed the 1st, it is **not counted**, because how much belongs to the new month cannot be known. |
| The TV was restarted or unplugged | Android's counters restart from zero. Everything since the restart is counted. What was used in the up-to-30 seconds before a sudden power cut is lost. |
| The very first reading after the feature is first switched on | Only marks the starting point. Earlier use is not claimed. |
| The TV's clock is not set yet (many boxes start in 1970 or on their firmware's date after a power cut) | Nothing is changed until the clock shows a date on or after 1 December 2026; then everything since the restart is counted at once. Without this rule a wrong date would look like a new month and empty the totals at every power-on. |
| The counters jump backwards without a restart (some TVs do this when Wi-Fi or a VPN reconnects) | Nothing is added for that reading; counting continues from the new value. |
| The TV keeps no such counters | The strip shows `-- ↓ -- ↑` and Tools says so. |

**Honest limits**

- It is the **TV's** total, not the internet connection's: a film played from a phone or a NAS on
  the same Wi-Fi, and files moved through the Wi-Fi file hub, are counted too. Other devices in
  the house are not.
- A VPN app can make Android count the same traffic twice (once inside the tunnel, once outside).
- Because unplaceable amounts are left out, a total can be **lower** than the real use. It is not
  padded or estimated.
- Changing the TV's date by hand to another day or month starts that total again.
- An internet provider measures at its own equipment and by its own billing dates; the two
  figures will not match exactly.

The rules are in `network/DataUsage.kt` and each row above is a case in `DataUsageRulesTest`.

## Language

The app is fully available in **English and Tamil**. Android 13 and later can switch the app
language from **Settings → System → Languages & input → App languages → Android TV Guard**.
On older versions the language follows the TV's system language. Every label, dialog,
button and message has a Tamil version, and the memory reminder below is deliberate.

## Two things that changed in 1.4 because they were wrong or confusing

- **The AI/voice feature is gone.** The microphone, the assistant switch and its permission
  were all removed, so the app no longer asks for the microphone at all.
- **Free storage was wrong.** Explained in the table above.
