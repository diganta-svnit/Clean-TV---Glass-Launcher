# CLAUDE.md — Glass Home

**Read `HANDOVER.md` (this folder) before doing anything.** It is the full project handover (architecture,
device quirks, decisions, failed approaches, backlog, preferences). The owner's Mac has a fuller private copy
at `../HANDOVER.md` (the `TV Launcher` folder that contains this repo).

## What this is
Glass Home (`tv.glasshome.launcher`): a native Java Android TV launcher with an "Apple liquid glass" look — live
video wallpaper chosen by sunrise/sunset + weather, frosted-glass panes that follow the video (glass tracks), tray
of streaming apps, TMDB Trending (Films + Series rows), Continue watching (Watch Next etc.), light-streak volume
overlay. Plus `PROMPT.md`: one prompt for a coding agent to debloat an Android TV with cleanyourtv and install
Glass Home. Built and tested on a Xiaomi MiTV-AXSO0 (Android TV 9, SDK 28, 1 GB RAM, 1280×720 UI, GLES 2.0).

## Current state
Version **0.12** (Rabbit Ears: a cartoon TV under the clock that shows how awake the TV is after power-on;
HANDOVER.md §2.0) installed on the owner's TV. Nothing in progress.
ADB on the TV is closed; the owner must re-enable USB + "MiTV Adb" debugging and accept the prompt.

## Build (JDK 17, Android SDK 34, AGP 8.5.2, Gradle 8.9, no dependencies)
```bash
export JAVA_HOME="$HOME/Library/Java/JavaVirtualMachines/jdk-17.0.21+9/Contents/Home"
cd launcher && ./gradlew --no-daemon -q assembleRelease   # → app/build/outputs/apk/release/app-release.apk
```
`app/build.gradle` reads `../tmdb_key.txt` and `../glass.properties` (both git-ignored). The owner's device builds
use the copy in `../cleanyourtv/my-tv/glass-launcher` (has their private key/config next to it): edit here, then
`rsync -a --exclude build launcher/app/ ../cleanyourtv/my-tv/glass-launcher/app/` and build there.
Release is signed with `~/.android/debug.keystore` (keep it: `pm install -r` needs the same key).

## Install on the TV (cleanyourtv tools, no adb binary)
```bash
CY=../cleanyourtv; P(){ "$CY/tools/venv/bin/python" -I "$@"; }; export TV_HOST=<tv ip>
P $CY/tools/b64push.py <apk> /data/local/tmp/glass.apk
P $CY/tools/tv.py "pm install -r /data/local/tmp/glass.apk; rm /data/local/tmp/glass.apk; input keyevent HOME"
P $CY/tools/tv.py --screenshot shots/NN.png
```
Close ADB at the end with the one-shot detached script in HANDOVER.md §5.9 (revoking first drops new connections).

## Conventions (owner's preferences)
- Explain before big changes; give a recommendation. Test on the real TV and show screenshots / perf numbers.
- **Ask before every `git push`** and before changing release assets. Commit as `Glass Home 0.N: <change>`, bump
  versionCode/versionName per installed change, commit email = GitHub noreply only.
- TV: disable, never uninstall system apps; ask before disabling anything not on `my-tv/debloat.txt`; uninstall only
  user apps the owner names. Close ADB at the end of each session. Work with the apps already on the TV.
- Never print/commit the TMDB token or `glass.properties`; no IPs, city, email or viewing history in public files;
  delete temp files from the TV; no leftover debug logging of viewing data.
- Java, 4 spaces, ≤120 cols, Javadoc explaining *why*; zero per-frame allocations in render paths (1 GB TV).
- English-only UI; tray order Netflix, Prime Video, YouTube, JioHotstar, Apple TV, Sony LIV, All apps.
