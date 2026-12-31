# Soundbar Volume Sync

**Keeps your TV and soundbar volume in sync.**

Control a Sonos soundbar with your Android TV remote, even when the cable between them
can't carry volume control.

It was made for optical, which carries sound but no volume commands. The app watches
the TV's volume and sends the same level to the soundbar over your home network. It
also follows changes made in the Sonos app.

> **Unofficial personal project, provided as is.** Not affiliated with, endorsed by
> or supported by Sonos or TCL. Their names are used only to say what this works with.

## Will it work for me?

It has been tested on **one setup**: a TCL Google TV on Android 14 and a Sonos Ray.

| | |
|---|---|
| Android | 13 or newer. It won't install on Android 12. |
| Network | TV and soundbar on the same subnet |
| Connection | Tested over optical only |
| Other Sonos models | Should work, not tested |
| Other soundbar brands | Not supported yet |
| Other TV brands | Basic sync may work. The volume bar probably won't appear. |

Sonos doesn't officially support the local control this uses (UPnP on port 1400),
so a Sonos update could break it.

## Build

You need:

- JDK 17
- The Android SDK with platform 36, plus `adb` (part of platform-tools)

```bash
git clone <this repo's URL>
cd Soundbar-Volume-Sync
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew :soundbar-volume-sync:testDebugUnitTest :soundbar-volume-sync:assembleDebug
```

That SDK path is the macOS default. On Linux it is usually `$HOME/Android/Sdk`.
The APK is written to
`soundbar-volume-sync/build/outputs/apk/debug/soundbar-volume-sync-debug.apk`.

This is a debug build signed with a key made on your own computer. To update the app
later, build on the same computer, or uninstall it first.

## Install with adb

### 1. Connect to the TV

1. On the TV, open **Settings > System > About** and press **Android TV OS build**
   seven times to unlock Developer options. Names vary by TV.
2. In **Settings > System > Developer options**, turn on **Wireless debugging** or
   **USB debugging**.
3. Connect from your computer, using the address and port the TV shows. If it shows
   no port, try 5555.

```bash
export TV=<tv-ip>:<port>
adb connect "$TV"
```

Accept the prompt on the TV. If Wireless debugging asks you to pair first, choose
**Pair device with pairing code** and run this with the address, port and code it
shows. The pairing port is different from the connection port.

```bash
adb pair <tv-ip>:<pairing-port>
```

### 2. Install the app

```bash
adb -s "$TV" install -r soundbar-volume-sync/build/outputs/apk/debug/soundbar-volume-sync-debug.apk
```

### 3. Let it start with the TV (TCL only)

TCL blocks apps from starting on their own unless they are allowed. Other brands can
skip this; the command fails harmlessly there.

```bash
adb -s "$TV" shell cmd appops set app.soundbarvolumesync AUTO_START allow
```

### 4. Open it once

Open **Soundbar Volume Sync** on the TV, or run:

```bash
adb -s "$TV" shell am start -n app.soundbarvolumesync/.MainActivity
```

With one Sonos speaker it connects by itself. With several, choose yours there. Then
set the TV's sound output to **Optical**, which also turns off the TV's speakers.

### 5. Turn on the volume bar (optional, TCL only)

On Optical, a TCL TV shows "does not support volume adjustment" on every press, even
though this app is changing the volume. The volume bar covers that message with the
real level.

It uses Android's accessibility permission only to draw on top of the screen. It asks
for no access to button presses or screen contents.

Turn on **Soundbar Volume Sync volume bar** in the TV's Accessibility settings, or run
this, which keeps any other accessibility services you use:

```bash
BAR=app.soundbarvolumesync/app.soundbarvolumesync.BarService
NOW=$(adb -s "$TV" shell settings get secure enabled_accessibility_services | tr -d '\r')
case "$NOW" in
  *"$BAR"*) ;;
  null|"") adb -s "$TV" shell settings put secure enabled_accessibility_services "$BAR" ;;
  *) adb -s "$TV" shell settings put secure enabled_accessibility_services "$NOW:$BAR" ;;
esac
adb -s "$TV" shell settings put secure accessibility_enabled 1
```

### 6. Finish

Restart the TV and check that the volume still works. Then turn debugging off again:
anyone you approve over adb has broad control of the TV.

## Update or uninstall

Rebuild and repeat step 2 to update. To remove the app:

```bash
adb -s "$TV" uninstall app.soundbarvolumesync
```

## How it behaves

- **No jumps:** it copies the soundbar's level to the TV first, and never sends a
  level before that.
- **Limit:** the TV can't raise the soundbar above 50 by default. Change it in the app.
- **Fast presses:** a burst is combined into a few updates ending on the right level.
- **Sonos app changes:** checked every 2 seconds while the screen is on.
- **Privacy:** it talks only to Sonos speakers on your network. No accounts, analytics
  or internet services.

## Troubleshooting

```bash
adb -s "$TV" logcat -s SoundbarVolumeSync
```

| Problem | Try |
|---|---|
| No speakers found | Put both devices on the same subnet. Guest networks and client isolation block discovery. |
| Stops working after a restart | Repeat step 3, then open the app once. |
| Volume stops at 50 | Press **Raise limit** in the app. |
| Bar is in the wrong place | It is positioned for the TV above. Adjust the sizes in `VolumeBar.kt`. |
| TCL's message flashes first | Known issue: the bar can only cover it just after it appears. |

## Also in this repo

- [docs/tv.md](docs/tv.md): notes on that TCL Google TV's hardware, firmware and packages
- [scripts/debloat.sh](scripts/debloat.sh): disables or restores a list of apps on that TV.
  **It reflects one person's choices.** Read the list and remove anything you use,
  such as YouTube Music, before running it.

Each app is its own Gradle module, listed in `settings.gradle.kts`.

## License

[MIT](LICENSE)
