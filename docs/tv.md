# TCL Google TV notes

What was found on one TV. Other units and firmware may differ. No TCL firmware is
included in this repo.

| | |
|---|---|
| Chip | MediaTek MT9653, 32-bit only (`armeabi-v7a`), about 2.4 GB RAM |
| Firmware | `V8-T653T02-LF1V339`, Android 14, June 2026 security patch |
| Installed over | `V8-T653T02-LF1V187`, Android 12 |
| V339 zip SHA-256 | starts `5672426176f8`, ends `4425` |

- Sideloaded apps with native code must include `armeabi-v7a`.
- The wireless debugging port can change after a restart or toggle.
- Keep enabled: `com.tcl.ttvs` (casting, TCL updates), `com.tcl.tv` and
  `com.tcl.tvinput` (live TV, HDMI), `com.tcl.exhibit` (art app).
- TCL's `AUTO_START` app permission is off by default, so installed apps can't start
  with the TV until it is allowed.
- Android's public audio API reports the TV speakers even when Optical is selected.
  TCL's `tcl_sys_audio_spdif_outmode` system setting is accurate: 1 for the TV
  speakers, 3 for Optical.
- Accessibility services receive the mute key but not volume up or down.
- `scripts/debloat.sh` lists the apps disabled on this TV and can restore them.
