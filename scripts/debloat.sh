#!/usr/bin/env bash
# Disable (or restore) unwanted apps on the TV. Reversible; nothing is deleted.
# Written for a TCL Google TV and one person's choices: edit the list before running it.
# Usage: scripts/debloat.sh <tv-ip:port> [disable|restore]
set -euo pipefail
tv=${1:?usage: $0 <tv-ip:port> [disable|restore]}
mode=${2:-disable}
packages=(
  com.tcl.tv.plus com.tcl.messagebox com.tcl.esticker
  com.tcl.ocean.instructions com.tcl.repairguide
  com.google.android.syncadapters.calendar com.google.android.videos
  com.google.android.play.games com.google.android.feedback
  com.tcl.smartalexa com.tcl.browser com.tcl.channelplus
  com.google.android.youtube.tvmusic com.tcl.tv.tclhome_passive com.tcl.t_solo
)
case $mode in
  disable) action=disable-user ;;
  restore) action=enable ;;
  *) echo "unknown mode: $mode" >&2; exit 2 ;;
esac
for p in "${packages[@]}"; do
  adb -s "$tv" shell pm "$action" --user 0 "$p" </dev/null || echo "failed: $p" >&2
done
