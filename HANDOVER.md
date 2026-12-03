# HANDOVER: Glass Home launcher + Xiaomi Mi TV debloat

Written 2026-11-21 by the previous Claude Code instance (Opus 5.5) for an account migration. A fresh instance with
zero prior context should be able to continue from here. Read this whole file before doing anything on the TV.

- **Two copies exist.** The complete one is `TV Launcher/HANDOVER.md` (outside git; it has a "Private details"
  appendix with the TV's IP address, city and similar). The copy in `TV Launcher/glass-repo/HANDOVER.md` is
  committed to a **public** GitHub repo, so the private appendix is replaced by a pointer there.
- Facts marked **[UNVERIFIED]** were not confirmed from files or the device. Places where the code and our
  discussions disagree are marked **[DISCREPANCY]**.
- "The user" = the owner of the TV and of the GitHub account `diganta-svnit`. Use they/them.

---

## 0. TL;DR for the next instance

1. The project is **Glass Home** (`tv.glasshome.launcher`), a native Android TV launcher with an "Apple liquid
   glass" look: live video wallpaper that follows the time of day and weather, frosted-glass panels, a tray of
   streaming apps, TMDB Trending, Continue watching, a light-streak volume overlay. It runs as Home on the user's
   **Xiaomi Mi TV MiTV-AXSO0** (Android TV 9, 1 GB RAM), after the TV was debloated with **cleanyourtv**.
2. **State:** everything works. Latest version **0.12** (Rabbit Ears, see §2.0) is installed on the TV. Check
   `git status`/`git log origin/main..` in `glass-repo` to see whether it has been pushed. ADB is closed at the
   end of every session (debugging off, authorisations revoked).
3. **Source of truth:** `TV Launcher/glass-repo` (git, public: github.com/diganta-svnit/Clean-TV---Glass-Launcher).
   The user's **device builds** are made from `TV Launcher/cleanyourtv/my-tv/glass-launcher`, a copy kept in sync
   with `rsync` because that location has the user's private `tmdb_key.txt` and `glass.properties` next to it.
4. **Before touching the TV:** the user must switch on USB debugging + "MiTV Adb debugging" and accept the prompt.
   Use `cleanyourtv/tools/tv.py` (pure-Python ADB, no `adb` binary on PATH). **When finished, close ADB with the
   one-shot detached script in §5.9** (revoking first drops the connection, so it must be one script).
5. **Always ask before:** pushing to GitHub, disabling anything not on `my-tv/debloat.txt`, uninstalling anything,
   changing release assets. Test on the real TV and show screenshots before calling something done.

### 0.1 Working in this environment (practical notes for Claude Code)

- The user runs Claude Code in the **Claude desktop app (Code tab)** on macOS, opening the **`TV Launcher`** folder.
- Paths contain spaces (the `TV Launcher` folder lives under a cloud-synced folder): always quote them.
- Anything that talks to the TV or GitHub needs the Bash sandbox off (`dangerouslyDisableSandbox: true`).
- `tv.py` blocks while the TV shows "Allow USB debugging?"; give it a long timeout (≥120 s) or run in background.
- Foreground `sleep` is blocked by the harness; use `python3 -c "import time;time.sleep(N)"` or on-TV `sleep`.
- The Bash tool's working directory resets between calls when it leaves the session folders; `cd` explicitly.
- **Rules collision:** `cleanyourtv/CLAUDE.md` imports `cleanyourtv/AGENTS.md`, which forbids network access,
  blur, video and new permissions **for cleanyourtv's own launcher and PRs to that repo**. Those rules do **not**
  apply to Glass Home (it lives in its own repo by design, as AGENTS.md itself recommends for heavy restyles).
  They **do** apply to anything done to the TV's debloat (disable-never-uninstall, Home guard, protected
  packages, close ADB) and to the upstream clone (never commit/push to `Gathin23/cleanyourtv`).
- `cleanyourtv/my-tv/glass-launcher/README.md` is an **old** phase-by-phase README from before publishing; it says
  the dock order is `DOCK` in `MainActivity.java` — **[DISCREPANCY]** the dock now comes from `glass.properties`
  (`tray=`) via BuildConfig. The current docs are `glass-repo/README.md` and this file.
- Previous instance's memory notes: `~/.claude/projects/<TV Launcher folder path, dashed>/memory/`
  (`MEMORY.md`, `glass-home-launcher.md`). They're machine-local, so a new account on the same Mac/user may or may
  not load them **[UNVERIFIED]**. Everything in them is in this file. One note there says the ISP's DNS blocks TMDB
  "so the app should use DoH" — superseded (Private DNS solved it; see §6). It also links `[[tv-cleanup-state]]`,
  a note that was never written.
- Session pattern that worked: confirm the plan in one short message, do the work, show screenshots/numbers,
  ask "push?", then close ADB.

---

## 1. PROJECT OVERVIEW

### 1.1 What it is

Two things built on one TV, plus a public repo so others can reproduce it:

1. **Debloat** of a Xiaomi Mi TV using the open-source **cleanyourtv** project (github.com/Gathin23/cleanyourtv,
   MIT). Packages are **disabled, never uninstalled** (system apps). The user's list is `my-tv/debloat.txt`.
2. **Glass Home**, the user's own native launcher (Java, no AndroidX/third-party libraries), package
   `tv.glasshome.launcher`. Look: "Apple liquid glass". It replaced cleanyourtv's reference launcher
   (`com.gathin.tvhome`, which is still installed as a fallback Home and hidden from Glass Home's app list).
3. **Public repo** `diganta-svnit/Clean-TV---Glass-Launcher`: launcher source, `PROMPT.md` (a one-shot prompt
   any coding agent can follow to debloat a TV with cleanyourtv and install Glass Home), wallpaper tools, and a
   GitHub **Release v0.5** with two wallpaper packs (720p and 1080p) including "glass tracks".

### 1.2 Goal

A calm, fast, ad-free TV home screen on budget hardware that feels like Apple TV's liquid glass, with:
- live wallpaper chosen from the real sunrise/sunset and current weather,
- frosted glass that blurs whatever moves behind it,
- the user's six streaming apps one press away, plus frequently used apps,
- Trending films/series that are actually on the installed apps (TMDB),
- Continue watching from real data on the TV,
- and, for others: one prompt that sets all of this up on their own Android TV.

### 1.3 Target hardware (verified from `my-tv/backup/getprop.txt`, `/proc/meminfo`, `wm size` on the TV)

| Item | Value |
|---|---|
| Brand / model | Xiaomi **MiTV-AXSO0** (`ro.product.model`) |
| Codename / board | `dangal` (device, product, board) |
| Marketed as | "Mi TV 4C Pro 2019 / Mi TV 4A Pro" per cleanyourtv's example notes **[UNVERIFIED for this unit; panel size unknown]** |
| SoC | Amlogic, platform **`txlx`** (`ro.board.platform`; `ro.hardware=amlogic`, vendor package `com.droidlogic`). `txlx` is Amlogic's T962X/T962E family **[UNVERIFIED exact part number]** |
| CPU ABI | 32-bit **armeabi-v7a** only (4 cores) |
| GPU | OpenGL ES **2.0** (`ro.opengles.version=131072`), Mali-class **[UNVERIFIED model]** |
| RAM | **1 GB** (MemTotal 1,014,724 kB), `ro.config.low_ram=true`, 256 MB swap (zram) |
| Storage | `/data` 4.4 GB total, ~1.6 GB free on 2026-11-21; `/system` 1.8 GB. Probably an 8 GB eMMC **[UNVERIFIED]** |
| Display (UI) | **1280×720**, density 213 (`wm size`). Panel resolution not determined **[UNVERIFIED]** |
| Android | Android TV **9** (SDK **28**), build `PI.6036 release-keys`, fingerprint `Xiaomi/dangal/dangal:9/PI/6036:user/release-keys`, security patch 2021-06-05, `ro.build.type=user`, `ro.adb.secure=1` |
| Xiaomi home (PatchWall) | `com.mitv.tvhome.atv`, version **4.21.149** (updated by Xiaomi's updater 2026-11-19), **disabled** |
| Audio | A soundbar on **HDMI ARC** with HDMI-CEC **System Audio** active (model in Private details) |
| Network | Wi-Fi (not USB Ethernet). Private DNS set to `dns.adguard-dns.com` |

### 1.4 What "done" looks like

The core project is done: debloated TV, Glass Home as Home with all features, public repo with setup prompt and
wallpaper packs, a launch video made. "Done" for future work = each new change is built, installed and tested on
the real TV (screenshots, and performance numbers for anything visual/animated), shown to the user, then pushed
to GitHub **only after the user says so**, and ADB closed at the end of the session.

---

## 2. CURRENT STATE (most important)

### 2.0 Update 2026-12-03: Glass Home 0.12, "Rabbit Ears"

- **What:** a small cartoon TV under the clock (`TvBuddy.java`) with a one-line message: "TV is waking up" (tilted,
  eyes shut, "z z", navy screen), "TV is stretching" (arms up, yawn, peach screen), "TV is wide awake" (big eyes,
  smile, sky-blue screen, one hop, fades after 3 min). Hidden in Home states 1–3 (the tray moves into its spot)
  and when Glass Home starts on an already-settled TV. Never focusable. Drawn from Paths built once (no assets).
- **Signal (`Readiness.java`):** 1-minute load average from the `uptime` command (apps can't read
  `/proc/loadavg` on Android 9, but `uptime` uses the sysinfo() syscall), every 10 s, only while Home is
  resumed. Cut-offs: **≥10 waking, 7.5–10 stretching, <7.5 awake**. Steps one level at a time: 3 calm readings
  (30 s) to step up, 2 busy ones to step down; after >1 min away from Home the first reading counts directly.
- **Calibration (two real restarts, 2026-12-03):** load 18.8 at 3 min, 10–11.6 at 4, 7.2–9.1 at 5, then 3–6 in
  normal use (6.4 while the owner said it felt smooth: on 1 GB, swapping keeps load up). Verified on the TV:
  "waking up" at 3.9 min, "wide awake" at 7.8 min, gone at 9.7 min. Home idle jank 0%, p90 10 ms, 48 MB.
- **Restarting the TV over ADB doesn't work on this firmware** (`svc power reboot` → `Killed`, exit 137; the
  REBOOT intent is refused; a detached `setsid nohup` script didn't reboot either). Ask the owner: Settings →
  Device Preferences → About → Restart. (Earlier ADB-close reboots probably came from toggling debugging.)
- Mockups (private, show the city): `cleanyourtv/my-tv/mockups/tv-buddy.html` (chosen: option 1) and
  `speed-indicator.html` (earlier pill/butter/chai ideas). Boot screenshots: `my-tv/shots/boot*/`.

### 2.1 Where things stand (2026-11-21, ~22:10 IST)

- **Glass Home 0.11** (`versionCode 11`) is installed on the TV and set as Home. Same code is committed and pushed
  (`a6eb149 Glass Home 0.11: clearer glass`, branch `main`, in sync with `origin/main`). No uncommitted changes in
  `glass-repo` before this handover commit.
- **Last change made:** 0.11, glass panels over the wallpaper made ~38% more transparent (frost drawn at alpha
  158/255, veil and sheen ~35% lighter), menus kept solid, stacked-card layers clipped to the pane's top edge.
  **Tested on device:** yes, before/after screenshots compared, outline artefact found and fixed, re-tested.
- **Last task done:** a TV health check (2026-11-21 evening): debloat intact, storage lean, two of my leftover
  files deleted from the TV, **JioCinema (`com.jio.media.stb.ondemand`) uninstalled** at the user's request
  (MUBI deliberately kept), then **ADB closed** with the one-shot script; port 5555 refused 3 times.
- **No task is in progress.** The user then asked for this handover.

### 2.2 What works (all tested on the real TV)

| Feature | Notes |
|---|---|
| Home as default | `cmd package set-home-activity --user 0 tv.glasshome.launcher/.MainActivity`; stock `com.google.android.tvlauncher` disabled |
| Live video wallpaper | 12 clips (morning/day/evening/night × clear/cloudy/rain); mist and windy → cloudy clip; chosen by sunrise/sunset + weather; pausable; poster frame covers gaps |
| Wallpaper picker + pin + reset | Settings → Wallpaper grid (Automatic + 12 clips); pinned key in pref `wall`; "Reset wallpaper to automatic" row appears only when pinned |
| Glass panels | Sample a blurred copy of the wallpaper under their on-screen position; since 0.10 follow the video frame by frame via **glass tracks**; since 0.7 darken over bright wallpapers; since 0.11 clearer (alpha 158) except menus |
| Clock + weather | Top-right glass pill; Open-Meteo **ECMWF** model (`models=ecmwf_ifs025`), refresh ≤ every 30 min; city search in Settings (Open-Meteo geocoding) |
| Tray | Home row: 6 dock apps + All apps (7th). Down: 14 tiles (6 dock + 7 most-used + All apps as 14th). Down again: stacks |
| Stacks | Trending and Continue watching glass cards (fanned posters). OK opens a wide panel + a narrow list |
| Trending (TMDB) | Films row and Series row (12 each), landscape backdrops, Up/Down between rows, each row remembers focus; language filter in Settings; title sheet (Open on app, Watch trailer, optional Find with Google) |
| Continue watching | Sources in order: Android **Watch Next** (works since the user allowed Google's watch sync; started/next-episode items only, ≤3 per app, ≤90 days, skips ≥95% watched), media-session history (DUMP), Netflix's own "Continue Watching" preview card, video apps used in the last 14 days; max 7, newest first |
| Hold OK on app tile | Open / Uninstall (user-installed apps only; system apps show App info only) / App info; works in tray and All apps |
| Volume light | Overlay on any app: vertical streak of light, lens-flare head, trail, number, mute ember; needed because the soundbar on ARC hides Android's own volume bar |
| App list refresh | Tray and All apps refresh within ~0.4 s on package added/removed/changed (0.9) |
| Inputs pill | HDMI inputs (with connected device names) + Live TV (`com.android.tv`) |
| Settings menu rows | City · Wallpaper · Reset wallpaper (if pinned) · Trending language · Find with Google button (default Off) · Volume light (On/Off/Needs permission) · Refresh Trending · Android TV settings |

### 2.3 Partially working / limitations

- **Tray expand/collapse animation is janky on this TV**: ~39–41% janky frames (measured before and after 0.10;
  not caused by recent work). Cause suspected: many glass panes + state animation on a weak GPU. See §9.
- **Glass track built on the TV is slow** (~1–2 frames/s → ~7 min per 22 s clip) when a clip has no `.glass`
  file. Packs ship tracks, so this only matters for user-added clips. See §9.
- **Volume light latency** ~0.34 s after Android's volume change (Android's broadcast delay, not fixable in-app).
  Unmute announcement arrives ~1 s after the key (TV round-trips to the soundbar over CEC).
- **Continue watching ordering/variety** is heuristic (≤3 per app, 90-day window, skips 95%-watched).
- **Find with Google** on the title sheet opens Google Assistant setup, because Assistant was never set up on the
  TV. It is hidden by default (Settings switch).
- **First minutes after boot are sluggish**: Google Play Services, `dex2oat` and streaming apps with boot
  receivers (JioHotstar, Prime Video, MUBI, Netflix, Spotify) start together. Not caused by Glass Home.

### 2.4 Broken

Nothing known to be broken. See §9 for bugs/tech debt.

### 2.5 TV state right now (as left)

- ADB **closed**: USB debugging and MiTV Adb debugging off, authorisations revoked, TV rebooted, port 5555 refuses.
- Glass Home grants on the TV: usage access (`GET_USAGE_STATS` appop allow), `READ_TV_LISTINGS` granted,
  `android.permission.DUMP` granted, `SYSTEM_ALERT_WINDOW` appop allow, `REQUEST_DELETE_PACKAGES` (normal).
- Wallpaper: at last look it was **pinned to Night · Rain** by the user (not by me). Automatic = pref `wall` absent.
- Wallpaper files on the TV: `/sdcard/Android/data/tv.glasshome.launcher/files/wallpapers/` = 12 `.mp4`, 24 `.jpg`
  (poster + `-blur`), 12 `.glass` (720p set, ~52 MB).
- Uninstalled during the project (user-installed apps, at the user's request): Aaj Tak, ALT Balaji, EPIC ON,
  Hungama Play (two packages), MX Player, NDTV, Popcorn Time, Voot, Netflix **phone** build
  (`com.netflix.mediaclient`), JioCinema. Kept on request: Aptoide TV, MUBI.
- Disabled (26 packages): everything in `my-tv/debloat.txt` that exists on the TV, plus
  `com.google.android.tvlauncher` (stock launcher, disabled so it cannot take Home back).

---

## 3. ARCHITECTURE

### 3.1 Folder map (Mac)

```
<TV Launcher folder>/     ← "TV Launcher" (open this)
├── HANDOVER.md               ← this file (complete version, NOT in git)
├── CLAUDE.md                 ← short pointer for Claude Code (not in git)
├── glass-repo/               ← git: github.com/diganta-svnit/Clean-TV---Glass-Launcher (PUBLIC). Source of truth
│   ├── HANDOVER.md / CLAUDE.md   ← public versions (no private appendix)
│   ├── README.md, PROMPT.md, LICENSE (MIT), glass.properties.example, .gitignore
│   ├── docs/home.jpg, docs/all-apps.jpg      ← README screenshots (home one taken with Reykjavik as city)
│   ├── launcher/             ← Gradle project (app module "app")
│   │   └── app/src/main/java/tv/glasshome/launcher/*.java  (17 classes, ~4,800 lines)
│   ├── wallpapers/README.md, wallpapers/convert.sh
│   ├── brag-assets/  brag-output/   ← launch-video material/output (git-ignored, local only)
│   └── .impeccable/          ← tool cache, ignored via .git/info/exclude [UNVERIFIED what created it]
├── cleanyourtv/              ← git clone of github.com/Gathin23/cleanyourtv (upstream, NOT ours; don't push)
│   ├── tools/                ← tv.py (ADB client), b64push.py, adb-closed.py, disable.sh, restore.sh, recovery.py…
│   │   └── venv/             ← Python 3.9 venv with adb_shell 0.4.4 (and tools/requirements.txt deps)
│   ├── tools/adbkey/         ← this Mac's ADB key pair (private; git-ignored upstream)
│   ├── launcher/…/config.xml ← locally modified for com.gathin.tvhome (dock, columns=6, live TV) — uncommitted
│   └── my-tv/                ← the user's private TV workspace (untracked in the upstream clone)
│       ├── README.md, START-HERE.md       ← debloat record + the original prompt context
│       ├── debloat.txt                     ← the user's approved debloat list
│       ├── batches/1..6-*.txt              ← the list split into the batches applied
│       ├── backup/                         ← full pre-debloat backup (packages, getprop, settings, recovery json)
│       ├── build-install.log               ← log of cleanyourtv's launcher install (2026-11-15)
│       ├── glass-launcher/                 ← BUILD COPY of glass-repo/launcher (rsync'd); has local.properties
│       ├── glass.properties                ← the user's launcher config (city, region, tray…) — private
│       ├── tmdb_key.txt                    ← TMDB API read token (241 bytes) — SECRET, never print
│       ├── shots/                          ← ~83 screenshots from the TV (private: shows city/history)
│       └── wallpapers/                     ← 12 original clips (529 MB, mixed 4K/1080p/720p), VIDEO-LIST.md,
│           ├── tv/                         ←   720p converted set: .mp4 + .jpg + -blur.jpg + .glass (48 files)
│           └── tv1080/                     ←   1080p converted set (48 files)
├── bin-dl/                   ← GitHub CLI 2.104.0 (gh_2.104.0_macOS_arm64/bin/gh), signed in as diganta-svnit
└── mi-wallpaper-preview/     ← 9 wallpapers extracted from Xiaomi's Mi Wallpaper app (Xiaomi's images; private viewing only)
```

Other Mac locations: `~/.cleanyourtv/recovery-<ip>-*.json` (cleanyourtv restore records),
`~/.android/debug.keystore` (signs the release APK!), `~/.claude/skills/brag-slim/` (video skill),
`~/.claude/projects/<…-TV-Launcher>/memory/` (previous instance's memory notes).

### 3.2 Runtime components (launcher)

```
                                ┌──────────────────────── MainActivity (single Activity, all UI in code) ─────────────────────────┐
 Open-Meteo ─HTTP─> Weather ───>│ clock pill (glass)   pills: Inputs / Settings (glass)                                            │
 Open-Meteo ─HTTP─> Places  ───>│ Settings menu (glass, SOLID) ── City search / Wallpaper picker / language / switches             │
                                │                                                                                                  │
 wallpapers/*.mp4 ─> VideoWall ─┼─> TextureView (video, behind everything) ─┐                                                      │
 wallpapers/*.jpg ─────────────┼─> poster ImageView (covers gaps)           │                                                      │
 wallpapers/*-<size>.glass ─> GlassTrack ─frameAt(pos)─> 160×90 blurred bitmap ─> GlassFrame.setBlur() ─> every pane redraws      │
   (fallback: TextureView.getBitmap every 1.5 s + BoxBlur)                                                                         │
                                │ tray (GlassFrame) ── AppTile ×14 <── Apps.load(dock from BuildConfig, usage stats)               │
                                │ stacks: Trending card / Continue watching card (GlassFrame ×2)                                   │
                                │ discover: wide panel + narrow list (GlassFrame ×2)                                               │
 TMDB ─HTTP─> Tmdb ───────────> │   Trending: Films row + Series row, title sheet, trailer (YouTube intent)                        │
 Images (LRU+disk cache) ─────> │   posters/backdrops/thumbnails                                                                   │
 Watch Next (TvProvider) ─> WatchNext ─┐                                                                                           │
 PreviewPrograms (Netflix card) ───────┼─> Watching.load() ──> Continue watching (≤7)                                              │
 dumpsys media_session ─> NowPlaying ──┤        (MediaListener history prefs)                                                     │
 UsageStats (recent video apps) ───────┘                                                                                           │
                                │ All apps panel (glass), Wallpaper picker panel (glass)                                           │
                                └──────────────────────────────────────────────────────────────────────────────────────────────────┘
 VOLUME_CHANGED / STREAM_MUTE_CHANGED broadcasts ─> VolumeService (foreground service) ─> overlay window ─> VolumeLight (view)
 PACKAGE_ADDED/REMOVED/CHANGED/REPLACED ─> MainActivity receiver ─> loadApps() (debounced 400 ms)
```

### 3.3 Source files (all in `glass-repo/launcher/app/src/main/java/tv/glasshome/launcher/`)

| File | Lines | Role |
|---|---|---|
| `MainActivity.java` | 2232 | Everything UI: layout built in code (`build()`), states 0–3, manual D-pad navigation (`navigate()`), menus (`openMenu`), Settings, Inputs, All apps, Trending, Continue watching, wallpaper selection/picker, weather display, package-change receiver, long-press OK handling, title sheet |
| `GlassFrame.java` | 232 | A glass pane `FrameLayout`: draws blurred wallpaper (shared static bitmap via `BitmapShader`, mapped with `getLocationInWindow`), white veil gradient, top sheen, rim, focus ring, optional stacked-card layers; brightness-adaptive dark tint (`dimAlpha()`); `setSolid()` for menus; `CLEAR=158`, `SOLID=255` |
| `VideoWall.java` | 261 | Plays the wallpaper clip (`MediaPlayer` → `TextureView`), loops silently, poster crossfade, pause/resume, drives glass refresh from `onSurfaceTextureUpdated` (≤30/s with a track, every 1.5 s without), builds missing glass tracks on a background thread (`glass-track`), `prepareAll()` |
| `GlassTrack.java` | 177 | Loads/builds `.glass` files (concatenated 160×90 blurred JPEGs). `frameAt(pos,dur)` decodes into one reused bitmap. `build()` uses `MediaMetadataRetriever.getFramesAtIndex` (API 28+). `fileFor(clip)` = `<name>-<clip bytes>.glass` beside the clip. `prune()` deletes orphans |
| `BoxBlur.java` | 82 | 3-pass box blur on 160×90 bitmaps; `Reusable` variant with preallocated buffers (zero allocations per frame) |
| `VolumeService.java` | 171 | Foreground service (channel "volume", IMPORTANCE_MIN). Listens for `android.media.VOLUME_CHANGED_ACTION` and `STREAM_MUTE_CHANGED_ACTION`, filters to STREAM_MUSIC (mute: any stream, uses `EXTRA_STREAM_VOLUME_MUTED`), keeps the light at the last audible level while muted, adds/removes a `TYPE_APPLICATION_OVERLAY` window (kept 20 s after fade). `sync()` starts/stops per pref `volumeLight` and `Settings.canDrawOverlays` |
| `VolumeLight.java` | 241 | Custom view: spring-animated level, trail, shimmer, bloom, anamorphic flare, halo, number, "MUTED"; software layer only below API 28 (BlurMaskFilter) |
| `Apps.java` | 123 | Lists launchable apps (LEANBACK_LAUNCHER + LAUNCHER), hides `HIDDEN` + itself; tray = dock (from `BuildConfig.DOCK`) then most-used by foreground time, then alphabetical |
| `AppTile.java` | 112 | One tile: TV banner or icon+label; focus grow + ring; "All apps" variant (`setMore`) |
| `Images.java` | 105 | Poster loader: memory LRU (10 MB), disk cache `cacheDir/posters`, HTTP; local files downsampled to ~400 px; `content://` via ContentResolver |
| `Tmdb.java` | 201 | TMDB v3 with Bearer read token: watch providers for `REGION`, discover films (last 400 days) and series (aired last 120 days, first aired last 2 years, fallback), interleaved 12+12; where-to-watch; trailer key |
| `Weather.java` | 121 | Open-Meteo forecast (`MODEL = "ecmwf_ifs025"`), parse current temp/code/wind + sunrise/sunset; `condition()` → clear/cloudy/mist/rain/windy; `timeOfDay()` |
| `Places.java` | 99 | Open-Meteo geocoding search; recent cities in pref `recentCities` (JSON, max 6) |
| `Readiness.java` | ~140 | (0.12) TV readiness from the load average via `uptime`, 3 levels with hysteresis |
| `TvBuddy.java` | ~380 | (0.12) Rabbit Ears view: three moods, crossfade, hop, fade-out; drawn from Paths |
| `WatchNext.java` | 75 | Reads `TvContract.WatchNextPrograms` (needs READ_TV_LISTINGS) |
| `Watching.java` | 236 | Merges Watch Next + media history + preview "continue" cards + recent video apps → ≤7 items |
| `NowPlaying.java` | 128 | Runs `dumpsys media_session` (needs DUMP), parses sessions, upserts into MediaListener's history |
| `MediaListener.java` | 178 | NotificationListenerService that records media sessions. **Refused on this low-RAM TV**; its history storage (prefs "watching", key "history") is reused by NowPlaying |

Resources: `res/values/styles.xml` (`Theme.GlassHome`, fullscreen, black window), `res/drawable/banner.xml`
(gradient banner). No layouts, no strings.xml (UI is English-only and built in code).

### 3.4 States and navigation (MainActivity)

- **State 0**: home row (6 dock + All apps at slot 7). Video plays.
- **State 1**: tray expanded to 2 rows (14 slots; All apps 14th). Video paused.
- **State 2**: tray moves up; two stacks (Trending, Continue watching) below. Video paused.
- **State 3**: a stack opened: wide panel (cards) + narrow list (the other stack). Video paused.
- Overlays: menu (`openMenu`), All apps panel, wallpaper picker panel. `overlayOpen()`/`closeOverlays()`.
- Focus groups (tags `int[]{group, index}`): `G_PILL=0, G_TRAY=2, G_STACK=3, G_ALL=4, G_MENU=5, G_CARD=6,
  G_LIST=7, G_WALL=8`. **All D-pad movement is handled manually** in `dispatchKeyEvent` → `navigate()` so focus
  never goes into hidden layers. Trending wide panel has two rows (`rowSplit`, `rowLast[2]`).
- Keys: D-pad (navigation), OK/ENTER (short press = click; hold ≥600 ms or key-repeat long-press = app menu on
  app tiles, `okKey()`), BACK (close overlay → collapse state), MENU key (opens All apps), HOME (`onNewIntent` →
  reset to state 0, refocus first tile twice via `refocusHomeSoon()`).
- Video plays only in state 0 with no overlay and window focus (`updatePlayback()`).

### 3.5 Data storage on the TV

- SharedPreferences `home`: `cityName`, `cityLat`, `cityLon` (doubles as long bits), `recentCities`, `langCode`
  (legacy int `lang` migrated), `wall` (pinned wallpaper key), `googleSearch`, `volumeLight`, `weather` (cached
  JSON), `weatherAt`, `weatherModel`.
- SharedPreferences `watching`: `history` (JSON array of media sessions, ≤20).
- `cacheDir/posters/` (HTTP image cache, unbounded — see §9).
- External files: `files/wallpapers/` (clips, posters, blur posters, glass tracks).

### 3.6 Build-time configuration (`app/build.gradle` → `BuildConfig`)

- `TMDB_TOKEN` from `../tmdb_key.txt` (relative to the Gradle root, i.e. next to the `launcher` folder).
- From `../glass.properties`: `CITY_NAME`, `CITY_LAT`, `CITY_LON`, `REGION` (default US), `LANGUAGE`, `DOCK`
  (default Netflix TV, Prime, YouTube TV, Disney+, Apple TV).
- **Consequence:** building from `glass-repo/launcher` gives an APK with **no TMDB key and default tray/city**
  (those files aren't in the repo). Build from `cleanyourtv/my-tv/glass-launcher` for the user's TV.

---

## 4. TECH STACK AND ENVIRONMENT

| Item | Version / location |
|---|---|
| Language | Java 17 source/target (`compileOptions`), no Kotlin |
| Android Gradle Plugin | **8.5.2** (`launcher/build.gradle`) |
| Gradle | **8.9** (wrapper, sha256 pinned) |
| compileSdk / targetSdk / minSdk | **34 / 34 / 26** |
| Dependencies | **None** (framework only). Repositories google/mavenCentral declared |
| Build features | `buildConfig true`; release: `minifyEnabled true`, `shrinkResources true`, R8, empty `proguard-rules.pro` |
| Signing | release uses **`signingConfigs.debug`** → `~/.android/debug.keystore` |
| JDK | Temurin/OpenJDK **17.0.21** at `~/Library/Java/JavaVirtualMachines/jdk-17.0.21+9/Contents/Home` (system `/usr/bin/java` is a stub; always set `JAVA_HOME`) |
| Android SDK | `~/Library/Android/sdk`: `platforms/android-34`, `build-tools/34.0.0`, `platform-tools`, `cmdline-tools/latest` (`adb` exists there but is **not on PATH**; not used) |
| ADB client | cleanyourtv `tools/tv.py` + `tools/b64push.py` on Python **3.9.6** venv `cleanyourtv/tools/venv` with **adb_shell 0.4.4** |
| ffmpeg | **7.1** binary from PyPI `imageio-ffmpeg`, venv `~/.local/ffmpeg-venv`, path `~/.local/ffmpeg-venv/lib/python3.9/site-packages/imageio_ffmpeg/binaries/ffmpeg-macos-aarch64-v7.1` (has drawtext/libfreetype, libx264). **No Homebrew** (user chose PyPI) |
| GitHub CLI | **gh 2.104.0** at `TV Launcher/bin-dl/gh_2.104.0_macOS_arm64/bin/gh`, logged in as `diganta-svnit` (`~/.config/gh/hosts.yml`) |
| git | 2.54.0 (Apple). Repo-local identity in `glass-repo`: `user.name=diganta-svnit`, email = GitHub **noreply** (`<id>+diganta-svnit@users.noreply.github.com`). Global git config untouched, no global credential helper |
| Mac | macOS **27.0.1** (build 26A434), Apple Silicon **arm64**, zsh |
| Chrome | `/Applications/Google Chrome.app` (used headless for title cards in the launch video) |
| Emulator | **None.** Everything is tested on the real TV. There is no AVD set up |
| Claude skill | `brag-slim` at `~/.claude/skills/brag-slim/SKILL.md` (from latent-spaces/brag, commit 0637943) |
| Not installed | Node.js, Homebrew, system ffmpeg, `adb` on PATH, Android Studio **[UNVERIFIED: Android Studio]** |

---

## 5. BUILD, DEPLOY, AND RUN

All commands from macOS zsh. In zsh, variables don't word-split; use a function for the venv python:
`P(){ "$CY/tools/venv/bin/python" -I "$@"; }`. Most commands that reach the TV need the sandbox disabled
(`dangerouslyDisableSandbox: true` in Claude Code's Bash tool) because they open network sockets.

```bash
TVL="<path to the TV Launcher folder>"
CY="$TVL/cleanyourtv"
export JAVA_HOME="$HOME/Library/Java/JavaVirtualMachines/jdk-17.0.21+9/Contents/Home"
export TV_HOST=<tv ip>          # see Private details; port 5555
P(){ "$CY/tools/venv/bin/python" -I "$@"; }
```

### 5.1 From a clean clone (someone else's TV)

Follow `glass-repo/PROMPT.md` (it is the canonical procedure: clone cleanyourtv inside the repo, venv, debloat per
cleanyourtv's rules, `glass.properties`, `tmdb_key.txt`, build, install, grants, wallpapers, checks, close ADB).

### 5.2 Normal edit → build → install loop (the user's TV)

1. Edit in **`glass-repo/launcher/...`** (source of truth).
2. Bump `versionCode`/`versionName` in `glass-repo/launcher/app/build.gradle` (we bumped every release: 0.5 → 0.11).
3. Sync to the build copy and build:
   ```bash
   cd "$TVL/glass-repo"
   rsync -a --exclude build launcher/app/ ../cleanyourtv/my-tv/glass-launcher/app/
   cd ../cleanyourtv/my-tv/glass-launcher && ./gradlew --no-daemon -q assembleRelease
   ```
   Output: `cleanyourtv/my-tv/glass-launcher/app/build/outputs/apk/release/app-release.apk` (~64 KB).
   (`-q` hides normal output; a "uses or overrides a deprecated API" note is expected.)
4. Install (TV must have debugging on — §5.4):
   ```bash
   cd "$CY"
   P tools/b64push.py my-tv/glass-launcher/app/build/outputs/apk/release/app-release.apk /data/local/tmp/glass.apk
   P tools/tv.py "pm install -r /data/local/tmp/glass.apk; rm /data/local/tmp/glass.apk; input keyevent HOME"
   ```
   `b64push.py` prints an md5 comparison and `MATCH`. `pm install -r` keeps data and permissions.
5. Screenshot and look: `P tools/tv.py --screenshot my-tv/shots/NN.png [KEY ...] [--wait S]` (1280×720 PNG).
6. Show the user, then commit/push only when they say so (§5.8).

Signing: the APK is signed with `~/.android/debug.keystore`. **If that keystore changes (new Mac/user), `pm install
-r` fails with a signature mismatch**; you'd have to uninstall Glass Home first (losing its prefs, grants and
wallpaper folder) or copy the old keystore. Keep `~/.android/debug.keystore`.

### 5.3 First-time install on a TV (what was done on this TV)

```bash
P tools/tv.py "cmd package set-home-activity --user 0 tv.glasshome.launcher/.MainActivity"
P tools/tv.py "appops set tv.glasshome.launcher GET_USAGE_STATS allow"
P tools/tv.py "pm grant tv.glasshome.launcher android.permission.READ_TV_LISTINGS"
P tools/tv.py "pm grant tv.glasshome.launcher android.permission.DUMP"
P tools/tv.py "appops set tv.glasshome.launcher SYSTEM_ALERT_WINDOW allow"
P tools/tv.py "input keyevent HOME; sleep 3; dumpsys activity activities | grep -E 'mResumedActivity|mFocusedApp'"
```
Wallpapers: `for f in my-tv/wallpapers/tv/*; do P tools/b64push.py "$f" "/sdcard/Android/data/tv.glasshome.launcher/files/wallpapers/$(basename "$f")"; done`
(open Glass Home once first so the folder exists).

### 5.4 ADB connection

- On the TV (remote): Settings → Device Preferences → About → press **Build** 7× (already done) → Developer
  options → turn on **USB debugging** and **MiTV Adb debugging** (the latter is Xiaomi's name for network ADB;
  it sets `service.adb.tcp.port=5555`). There is **no Wireless debugging/pairing** on Android 9.
- First connection from this Mac after a revoke shows **"Allow USB debugging?"** on the TV: the user ticks
  *Always allow from this computer* → OK. `tv.py` blocks/waits until then (run it with a long timeout).
- Check: `P tools/tv.py --probe` (prints model/Android/`ro.adb.secure`/`service.adb.tcp.port`).
- Quick port check without auth: `python3 -c "import socket;s=socket.socket();s.settimeout(3);print(s.connect_ex(('<ip>',5555)))"`
  (0 = open).
- The ADB key is `cleanyourtv/tools/adbkey/` (tv.py uses it).

### 5.5 Logs and diagnostics we used

- `P tools/tv.py "logcat -d -v time | grep -E 'AudioService|injectKeyEvent'"` (volume path).
- `logcat -c` before a test, `logcat -d` after. The app has **no permanent log tags**: temporary tags used during
  debugging (`GlassWatchNext`, `GlassVol`) were removed. Rule: never leave logging of the user's viewing data.
- Performance: `dumpsys gfxinfo tv.glasshome.launcher reset` → act → `dumpsys gfxinfo tv.glasshome.launcher`
  (Total frames, Janky frames %, 90/95/99th percentile); `top -n 3 -d 3 -b`; `dumpsys meminfo tv.glasshome.launcher`;
  count GC: `logcat -d | grep -c "<pid>.*GC freed"`. The benchmark script is reproduced in Appendix B.
- Screen recording: `screenrecord --size 1280x720 --bit-rate 12000000 --time-limit N /sdcard/x.mp4`, background it
  with `(screenrecord ... &)`, stop with `pkill -INT screenrecord`, pull with `P tools/tv.py --pull <remote> <local>`,
  **delete it from the TV afterwards**.
- UI tree: `uiautomator dump /sdcard/ui.xml; grep -o 'text="[^"]*"' /sdcard/ui.xml; rm /sdcard/ui.xml`.
- Media sessions: `dumpsys media_session`. Audio/CEC: `dumpsys audio`, `dumpsys hdmi_control`.
- Storage: `df -h /data`; per-app sizes: `dumpsys diskstats` (Package Names / App Sizes / App Data Sizes / Cache Sizes arrays).
- Installer of an app: `pm list packages -i -3`.

### 5.6 Simulating the remote

`input keyevent DPAD_UP|DOWN|LEFT|RIGHT|CENTER|BACK|HOME|MENU|VOLUME_UP|VOLUME_DOWN|VOLUME_MUTE`;
long press: `input keyevent --longpress DPAD_CENTER`; text: `input text Reykjavik`. Each `input keyevent` takes
~0.3–0.5 s on this TV (plan recordings with that). Injected keys are **not proof** for real-remote behaviour: ask
the user to press the real remote for anything important.

### 5.7 Rollback / recovery

- **Glass Home misbehaves:** make cleanyourtv's launcher Home again:
  `P tools/tv.py "cmd package set-home-activity --user 0 com.gathin.tvhome/.MainActivity"` (it is still installed).
  Or reinstall a previous APK built from an older commit (`git checkout <sha> -- launcher` in a scratch worktree).
- **Remove Glass Home:** set another Home first, then `pm uninstall tv.glasshome.launcher`.
- **Undo the debloat:** `TV_HOST=<ip> cleanyourtv/tools/restore.sh my-tv/debloat.txt` (needs the recovery json in
  `~/.cleanyourtv/`, copy in `my-tv/backup/`). Re-enable one app: `pm enable <pkg>`. On the TV without a computer:
  Settings → Apps → See all apps → Show system apps → app → Enable.
- **Stock launcher:** `pm enable com.google.android.tvlauncher` (it will take Home — on Android 9 it hijacks Home and
  `set-home-activity` can't override it while enabled; see §6).
- Private DNS off: `settings put global private_dns_mode opportunistic`. Power-on to Live TV again:
  `settings put global set_auto_play 1`.
- **Remote stopped responding once** (Bluetooth crash loop): a TV reboot fixed it.

### 5.8 Commit and push (only when the user says "push")

```bash
cd "$TVL/glass-repo"
git diff | grep -i -E "<tv ip>|<city>|<work email domain>|Bearer ey|TEMP"   # privacy/leftover scan (real strings: Appendix P), expect nothing
git add -A && git commit -F msg.txt        # message: what changed + "Tested on a Xiaomi Mi TV, Android TV 9."
GH="$TVL/bin-dl/gh_2.104.0_macOS_arm64/bin/gh"
git -c credential.helper= -c "credential.helper=!\"$GH\" auth git-credential" push origin main
```
Commit message style: `Glass Home 0.N: <what>` or `wallpapers: <what>`; body says what changed and that it was
tested on the TV; ends with the `Co-Authored-By` line the harness gives.

### 5.9 Closing ADB (do this at the end of every TV session)

Revoking authorisations immediately refuses **new** connections, and `tv.py` opens a new connection per call, so
everything must run in **one detached script** on the TV. Procedure that worked (2026-11-21, twice):

1. Open Developer options **from the top** (it remembers its scroll position, so force a fresh start if needed) and
   check focus with a screenshot:
   ```bash
   P tools/tv.py "input keyevent HOME; sleep 1; am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS >/dev/null; sleep 4"
   P tools/tv.py --screenshot /tmp/dev.png      # focus should be "Enable developer options" at the top
   P tools/tv.py "for i in 1 2 3 4 5 6 7; do input keyevent DPAD_DOWN; sleep 0.25; done; sleep 1"
   P tools/tv.py --screenshot /tmp/dev2.png     # focus must be "Revoke USB debugging authorizations"
   ```
   Rows from the top: Enable developer options, Take bug report, Stay awake, Bluetooth HCI snoop log, Picture
   color mode, [Debugging header], USB debugging, MiTV Adb debugging, Revoke USB debugging authorizations.
2. With focus on **Revoke**, start the one-shot script (CENTER opens the dialog, CENTER = OK, UP = MiTV Adb
   debugging toggle, UP = USB debugging toggle, then `adb_enabled 0`, delete itself, reboot):
   ```bash
   P tools/tv.py "printf '%s\n' 'sleep 1' 'input keyevent DPAD_CENTER' 'sleep 2' 'input keyevent DPAD_CENTER' 'sleep 2' 'input keyevent DPAD_UP' 'sleep 1' 'input keyevent DPAD_CENTER' 'sleep 3' 'input keyevent DPAD_UP' 'sleep 1' 'input keyevent DPAD_CENTER' 'sleep 3' 'settings put global adb_enabled 0' 'sleep 1' 'rm -f /data/local/tmp/close.sh' 'sleep 1' 'svc power reboot' > /data/local/tmp/close.sh; setsid nohup sh /data/local/tmp/close.sh >/dev/null 2>&1 < /dev/null & echo started"
   ```
3. Wait ~2 min, then `P "$CY/tools/adb-closed.py" <tv ip>` until it prints "is closed: the TV refused the
   connection" (twice). "did not answer in 3 s" proves nothing (TV still rebooting/asleep).
4. If anything looks off, ask the user to check Developer options on the TV.

---

## 6. DEVICE-SPECIFIC KNOWLEDGE (Xiaomi MiTV-AXSO0 / PatchWall / Android TV 9)

- **Low-RAM device** (`ro.config.low_ram=true`): Android **refuses notification listeners**
  (`cmd notification allow_listener` fails), so MediaListener can't run. Workaround: `NowPlaying` reads
  `dumpsys media_session` with the **DUMP** permission (granted with `pm grant`).
- **READ_TV_LISTINGS** is a "dangerous" permission here; granted with `pm grant`. It lets the app read
  `PreviewPrograms` (home-screen rows) and `WatchNextPrograms`. Shell `content query` sees nothing (provider
  filters by caller), so probing must happen inside the app.
- **Watch Next**: empty/stale (old Voot entries) until 2026-11-20, when the user accepted an Android TV prompt to
  let Google sync what they watch. Since then YouTube, Apple TV, Prime Video, JioHotstar and Sony LIV publish
  Watch Next items (title, episode, landscape poster, position, deep link). Netflix does **not** use Watch Next;
  it publishes one PreviewProgram card ("Continue Watching …", type 3, poster with baked-in progress bar,
  `intent_uri` `http://www.netflix.com/title/<id>#Intent…`). Netflix closes its media session when you press Home.
- **Stock Google TV launcher** (`com.google.android.tvlauncher`) and `com.google.android.tvrecommendations`:
  enabling them hijacks Home and on Android 9 `set-home-activity` can't override while they're enabled. Both are
  disabled. `com.google.android.leanbacklauncher` is re-enabled by the firmware at every boot (per cleanyourtv
  notes), so it isn't on the list.
- **Xiaomi updater** (`com.xiaomi.mitv.updateservice`, kept on by user choice for firmware updates) **re-enables
  disabled apps when it updates them**: PatchWall (`com.mitv.tvhome.atv`, updated 2026-11-19) and Mi TV+
  (`com.mitv.tvhome.mitvplus`, updated 2026-11-15) came back and were disabled again on 2026-11-20. Check this in
  every health check (`comm` the debloat list against `pm list packages -d`; §10).
- **Volume bar hidden by HDMI ARC**: the TV sends sound to a soundbar over ARC with CEC **System Audio** active
  (`dumpsys hdmi_control`: `mSystemAudioActivated: true`). AOSP's `updateFlagsForSystemAudio` strips
  `FLAG_SHOW_UI`, so the stock volume UI never shows (Xiaomi's SystemUI has a `VolumeVerticalUIManager`, also
  suppressed). Each press changes the index twice (e.g. 34 → 35 → 37) because the soundbar reports its own level
  back over CEC. `android.media.VOLUME_CHANGED_ACTION` still fires (≈0.3 s after the change, once per aliased
  stream: types 10, 9, 8, 7, 5, 3, 0); mute fires `STREAM_MUTE_CHANGED_ACTION` per stream, first for type 0, with
  `getStreamVolume` returning 0 while muted. On TV all streams alias to STREAM_MUSIC.
- **`com.xiaomi.floatingframe`** (disabled) is not the volume bar (tested by re-enabling + reboot). PatchWall is not
  it either.
- **GPU readback is slow**: `TextureView.getBitmap()` more often than every ~1.5 s causes jank (measured: 30/s →
  100% janky frames; 15/s 43%; 10/s 27%; 5/s 59%). Use glass tracks instead.
- **OpenGL ES 2.0, 32-bit, 1 GB RAM**: keep allocations per frame at zero (GC pauses are visible), prefer tiny
  bitmaps, pause video whenever UI covers it.
- **BlurMaskFilter** works hardware-accelerated on API 28 (we use software layer only below 28).
- **`MediaMetadataRetriever.getFramesAtIndex`** works (API 28) but is slow on this TV (~1–2 frames/s for 720p).
- **Developer options** remembers its scroll position between openings (bit us during ADB close).
- **`svc power reboot`**: cleanyourtv's notes say it "gets killed" on this firmware; in our detached `setsid nohup`
  script it worked reliably (2026-11-21, 3 times). **[DISCREPANCY]** between cleanyourtv notes and our experience.
- **Power-on**: Xiaomi's `settings global set_auto_play` defaulted to 1 (boots into Live TV's empty antenna input);
  set to 0 so the TV boots to Home.
- **Live TV app** is `com.android.tv` (hidden from the tray; reachable via Inputs).
- **Private DNS** = `dns.adguard-dns.com`. The ISP's DNS blocked TMDB (ISP in Private details); AdGuard resolves it. **[DISCREPANCY]**
  the old memory note says "the app should use DoH"; DoH was never implemented — Private DNS solved it.
- **Find with Google / Google Assistant**: Assistant was never set up on this TV; opening search launched
  `com.google.android.katniss` AssistantSetupActivity, which left a YouTube intro video player behind that kept
  resurfacing after inactivity. Fixed by force-stopping YouTube TV + katniss and hiding the button by default.
- **Screensaver**: Google **Backdrop** (`com.google.android.backdrop`), after 5 min idle. Xiaomi's Mi Wallpaper
  screensaver (`com.mitv.dream`) is disabled (it contained Firebase + a "SkyEye" memory-dump service).
- **Boot rush**: Play Services + `dex2oat` + apps with BOOT_COMPLETED receivers (JioHotstar 5, Prime 5, MUBI 2,
  Netflix/YouTube/Prime as system apps) make the first ~5 min slow; free RAM dips below 150 MB.
- **Remote key codes** used: standard Android keycodes (DPAD_*, DPAD_CENTER, BACK, HOME, MENU, VOLUME_*). The Jio
  app listened for `GLOBAL_BUTTON` (dedicated remote buttons) — gone with JioCinema. No custom key mapping in Glass
  Home. The real remote is Bluetooth **[UNVERIFIED model]**.
- **Real hardware vs emulator**: no emulator was used; everything above is real-device behaviour.
- **Screenshot/Recording**: `tv.py --screenshot` returns 1280×720; screenrecord works at ~28 fps; DRM apps
  (Netflix etc.) may record black.

---

## 7. DECISION LOG

| # | Decision | Alternatives considered | Why |
|---|---|---|---|
| 1 | Use cleanyourtv for the debloat; disable, never uninstall system apps; batches + screenshots | Manual `pm uninstall`, root | Safety, fully reversible, tested lists for this model |
| 2 | Build an own native launcher (Glass Home) rather than theme cleanyourtv's | Theme `com.gathin.tvhome`; WebView launcher | cleanyourtv's launcher forbids network/blur/video by design; user wanted Apple-like glass and live wallpaper |
| 3 | No third-party libraries, UI built in code | AndroidX/Leanback/Compose | APK ~64 KB, low memory on a 1 GB TV, full control of focus |
| 4 | Manual D-pad navigation in `dispatchKeyEvent` | Android default focus search | Default focus wandered into hidden layers and lost the first key after Home |
| 5 | Glass = sample a shared tiny blurred bitmap with a BitmapShader mapped to each pane's screen position | Per-pane RenderScript/RenderEffect blur | RenderEffect needs API 31; per-frame blur too slow; this stays correct while panes move |
| 6 | Video wallpaper (12 clips, 720p) instead of drawn art | Static images, generated scenes | User supplied clips; mist and windy reuse cloudy (user choice) |
| 7 | Clock as TextViews updated on TIME_TICK | TextClock | TextClock got cut off |
| 8 | Weather: Open-Meteo (no key), later ECMWF model | OpenWeather (key), Open-Meteo default | Default ran ~1.5–2° warmer than Apple Weather; ECMWF matched Apple better (user's choice) |
| 9 | Per-TV config in `glass.properties` → BuildConfig; city search at runtime | Hard-coded Indian cities | Repo published for others "anywhere" (user choice) |
| 10 | Trending via TMDB discover limited to providers matching installed apps, `watch_region` | TMDB trending endpoint | Shows only what the user can actually watch |
| 11 | Trending as Films row + Series row, landscape backdrops | One mixed poster row; two portrait rows | User wanted rows; two portrait rows didn't fit 1 GB/720p panel height |
| 12 | Continue watching: Watch Next first, then media sessions (DUMP), Netflix preview card, recent apps; ≤7, ≤3/app | Stock launcher; notification listener | Listener refused on low-RAM; user chose "recent apps + now playing", later Watch Next became available |
| 13 | Volume overlay drawn by Glass Home (foreground service + overlay window) | Re-enable Xiaomi apps; turn off CEC System Audio | User refused re-enabling bloat; turning off System Audio would change soundbar control |
| 14 | Volume look: vertical light streak, right edge, spring + trail + flare | Generic bar | User asked for a "streak of light", sophisticated, animated |
| 15 | Glass tracks (pre-blurred 160×90 frames per clip) for ≤30 fps glass | `TextureView.getBitmap` at 30/15/10/5 fps | Readback stalls GPU on this TV (measured); tracks gave 0% jank on Home |
| 16 | Tracks made by `convert.sh` (Mac) and shipped in packs; TV builds missing ones in background | TV-only building | TV builds at ~1–2 frames/s (minutes per clip) |
| 17 | Track file name `<clip>-<clip size>.glass` beside the clip | Separate folder keyed by mtime | Size survives copying (mtime doesn't); replaced clips auto-invalidate; prune orphans |
| 18 | Clearer glass: frost alpha 158 for wallpaper panes, menus solid | Same alpha everywhere | Menus sit over the tray; tiles showing through hurt readability |
| 19 | Glass darkens over bright backdrops (brightness-adaptive tint) | Fixed dark tint | Keeps night look unchanged, fixes unreadable clock on sunrise/sunset |
| 20 | Wallpaper packs as GitHub Release assets | Git LFS, commit to repo | LFS free bandwidth (1 GB/month) too small; releases have no cap |
| 21 | 1080p pack for Full HD/4K TVs, not 4K | 4K pack | Android TV draws its UI at 1080p even on 4K panels; 4K decode costs; 4 sources not 4K |
| 22 | Budget TVs (low_ram, <1.5 GB RAM, or <1 GB free storage) always get 720p pack | Screen size only | User's rule; their TV runs 720p fine |
| 23 | Releases: APK not attached | Prebuilt APK | City/tray/TMDB key are compiled in |
| 24 | No Netflix provisioning for TVs without it | Bundling Netflix APK; Play Store check | Copyright/ToS, certification; user said "work with whatever apps are there" |
| 25 | Find with Google hidden by default | Always shown | Assistant not set up → setup flow loop |
| 26 | Weather/TMDB DNS: Private DNS AdGuard on the TV | DoH in app | Simpler; also blocks ad/tracker domains |
| 27 | Hold OK for app menu with Uninstall (user apps only) | Separate uninstall screen | User asked "wherever I see an app icon" |
| 28 | Package-change receiver refreshes lists | Refresh only on resume | Stale tile after disabling Mi Wallpaper while Home was on screen |
| 29 | Public copy of HANDOVER without private appendix | One file | Repo is public |
| 30 | ffmpeg from PyPI (imageio-ffmpeg) | Homebrew | User's choice ("PyPI package (Recommended)") |
| 31 | Use `gh` from a downloaded release with per-command credential helper | Global git credential config, SSH | Leaves global config untouched; GitHub MCP connector failed |
| 32 | Readiness shown as a cartoon TV ("Rabbit Ears", Morning names) under the clock | Glass pill with bulbs, butter pat, chai cup; Nightcap / Bulb Buddy characters | Owner's choice from mockups |
| 33 | Readiness from load average with high cut-offs (10 / 7.5) | Load 6 / 3.6; own main-thread run-queue wait (schedstat); heartbeat lag | Calibrated on two real restarts; see §8 #22–23 |

---

## 8. WHAT WE TRIED THAT FAILED (don't repeat)

1. **Notification listener for now-playing** — refused on low-RAM Android 9. `enabled_notification_listeners` was
   restored to its original value. Use DUMP + `dumpsys media_session`.
2. **Stock launcher to get Continue Watching rows** — enabling `tvlauncher`/`tvrecommendations` hijacked Home and
   couldn't be overridden; Netflix didn't refresh its card promptly anyway. Re-disabled.
3. **Watch Next before Google's sync prompt** — only stale Voot entries. (Now works.)
4. **30 fps glass via `TextureView.getBitmap`** — 100% janky frames (44 ms/frame). 15/10/5 fps also janky.
   Root cause: GPU readback stalls; redrawing panes alone was cheap (0% jank).
5. **Building glass tracks on the TV as the main path** — ~7 min per clip; started with the wrong clip because
   `prepareAll` grabbed the builder before the on-screen clip. Fixed order; Mac-side generation is the main path.
6. **Glass tracks in `getFilesDir()`** — couldn't inspect (release build isn't debuggable, no `run-as`). Moved
   beside the clips.
7. **Volume overlay first version** — window added fresh per press + software layer + track reveal before moving →
   ~1 s+ latency. Fixed: hardware drawing on API 28+, move immediately, keep window 20 s.
8. **Reading volume extras naively** — numbers looked wrong; actually the soundbar's two-step correction. Mute read
   `isStreamMute` too early (race) and `getStreamVolume` is 0 while muted. Use `EXTRA_STREAM_VOLUME_MUTED`, accept
   mute from any stream, keep last audible level.
9. **Re-enabling `com.xiaomi.floatingframe`** (+reboot) and **PatchWall** to get the volume bar — no effect (System
   Audio suppression is in AudioService). Both re-disabled.
10. **Closing ADB step by step** — after "Revoke", every new `tv.py` call fails; the user had to finish with the
    remote. Use the one-shot detached script (§5.9).
11. **Assuming Developer options opens at the top** — it reopened scrolled; key presses landed on "Standby apps"
    (nothing confirmed). Always screenshot before pressing OK.
12. **`am force-stop com.android.tv.settings` then `am start`** — the activity didn't come up in time; keys went to
    the launcher. Wait ~4 s and verify with `dumpsys activity activities | grep mResumedActivity`.
13. **Two portrait poster rows in Trending** — overlapped title/description at 720p. Use landscape cards.
14. **Live Trending/Continue watching probing via shell `content query`** — returns nothing (permission filter).
15. **zsh word-splitting** — `$VAR` with spaces/args doesn't split; `set -- $t` fails. Use functions, arrays,
    `${=var}` or `for a b in …`.
16. **`rm` with unguarded variables** — Claude Code's safety check blocks `rm -f $d/$n-*`. Use `"${d:?}/${n:?}"`.
17. **Find with Google before Assistant setup** — launched setup and left a looping YouTube intro video.
18. **The "Mi Wallpaper" tile lingering after disable** — launcher didn't refresh when already on screen (fixed 0.9).
19. **Text cards with ffmpeg drawtext alone** — fine but weak typography; Chrome headless screenshots with SF Pro were
    used for the launch video.
20. **Pushing with the GitHub MCP connector** — it failed to connect (auth header error). Use `gh`.
21. **Early ADB/Settings key sequences in recordings** — each `input keyevent` costs ~0.3–0.5 s; a 22 s recording
    ended before the action. Use longer limits and `pkill -INT screenrecord`.
22. **Readiness cut-offs at load 6 / 3.6** — on a 1 GB TV the load stays at 5–6.5 in smooth normal use (tasks
    waiting on swap count), so it said "waking up" while the TV felt smooth. Raised to 10 / 7.5.
23. **Readiness from our own main thread's CPU wait (`/proc/self/schedstat`)** — stayed ~0.18 ms per turn even
    at load 18.8, because Android gives the Home screen's thread top priority. Heartbeat lag has the same flaw.
24. **Rebooting the TV over ADB** — `svc power reboot` is killed (exit 137), the REBOOT intent is refused.

---

## 9. KNOWN BUGS AND TECH DEBT

| # | Issue | Where | Repro / evidence | Suspected cause / fix idea |
|---|---|---|---|---|
| 1 | Tray expand/collapse animation janky (~39–41% janky frames) | `MainActivity.setState()` (~l.739), `GlassFrame.onDraw` | Benchmark Appendix B, "tray animations" | Animating inset/translation + invalidating ~6 glass panes per frame on GLES2; try hardware layers on panes during animation, fewer invalidations, or skip veil gradients while animating |
| 2 | On-TV glass track build is very slow; single builder thread can delay the on-screen clip's track if a build of another clip is running | `GlassTrack.build()`, `VideoWall.loadTrack()/buildAll()` | Add a new clip without `.glass`, watch `.glass.part` grow | Use MediaCodec + ImageReader (YUV, Y-plane downscale) instead of `getFramesAtIndex`; cancel background builds when the on-screen clip changes |
| 3 | `Images` disk cache `cacheDir/posters` is unbounded | `Images.java` l.36 | Grows with Trending/CW posters | Add size cap / LRU trim (Android may clear cache dir under pressure) |
| 4 | Stale comments | `GlassFrame.java` header says "Nothing is blurred per frame… made once per wallpaper" (no longer true since 0.10); `Tmdb.java` header says token from `my-tv/tmdb_key.txt` (actually `../tmdb_key.txt` relative to the Gradle root); `VideoWall` mentions Android 8 fallback (fine) | — | Update comments |
| 5 | PROMPT.md budget paragraph says "takes 49 MB instead of 109 MB" but packs are now 54/114 MB | `glass-repo/PROMPT.md` §6 | — | **[DISCREPANCY]** fix the numbers |
| 6 | `MediaListener` notification-listener service is declared but unusable on low-RAM TVs | `AndroidManifest.xml`, `MediaListener.java` | — | Keep for normal TVs; fine |
| 7 | Volume light: unmute appears ~1 s late; one press can show two steps | `VolumeService` | Press mute twice | Platform/CEC behaviour; acceptable |
| 8 | Continue watching Netflix card's time uses Netflix's last-used time, not card time | `Watching.load()` source 2 | — | Acceptable |
| 9 | `glass.properties.example` default tray includes Disney+ which isn't on most Indian TVs | `glass.properties.example` | — | Harmless (missing apps skipped) |
| 10 | Building from `glass-repo/launcher` yields no TMDB key / default config | `app/build.gradle` | — | By design; document (done here). Could add a check that warns |
| 11 | The `com.gathin.tvhome` fallback launcher has an uncommitted `config.xml` change in the upstream clone | `cleanyourtv/launcher/app/src/main/res/values/config.xml` | `git status` in cleanyourtv | Don't commit/push to upstream; keep as local config |
| 12 | Trending stack card fan reads `trending.get(1/0/2)`; with fewer than 3 titles fan shows blanks | `showTrendingCard()` | Language with 1–2 titles | Minor |
| 13 | Version name format `0.10/0.11` sorts oddly vs `0.9` | `build.gradle` | — | Cosmetic; versionCode is authoritative |
| 14 | No unit tests, no lint run in this project | — | — | Consider `./gradlew lintRelease` |

### 9.1 Bugs already fixed (recognise them if they return)

| Symptom | Fix (where) |
|---|---|
| Clock text cut off | TextClock replaced by TextViews updated on `ACTION_TIME_TICK` (`buildClock`, `showTime`) |
| Menu items / poster rows drawn outside their glass while scrolling | A view is clipped only if its **parent** clips children; scroll views are wrapped in `clipBox()` FrameLayouts with `clipChildren(true)`, plus fading edges |
| First key lost after Home / focus landed on the Inputs pill | `homePressed` flag + `refocusHomeSoon()` (refocus first tile at 150 and 500 ms) from `onNewIntent`/`onCreate`; `navigate()` focuses home then still acts on the key |
| Blank wallpaper after returning from an app while paused | Poster stays up until a new video frame arrives (`VideoWall.fadeOnFrame`) |
| Continue watching opened with focus in the list instead of the cards | `focusExpanded()` prefers cards |
| Wallpaper picker opened but focus jumped back to the Settings pill | Menu row click runs the back-runnable only if no overlay is open |
| Stacked-card outline visible inside panes after 0.11 | Layers clipped to above the pane's top edge (`GlassFrame.onDraw`) |
| Volume light showed "0" on mute / nothing on unmute | Keep last audible level; trust `EXTRA_STREAM_VOLUME_MUTED` (`VolumeService`) |
| Uninstalled/disabled app tile lingering | Package receiver + debounced `loadApps()` (0.9) |
| Assistant intro video kept auto-playing | Force-stopped `com.google.android.youtube.tv` and `com.google.android.katniss`; Find with Google hidden by default |
| Remote stopped responding (Bluetooth crash loop) | TV reboot |

Testing accidents to avoid repeating: simulated OK presses once launched Prime Video, ALT Balaji and Aaj Tak
(force-stopped afterwards). Never press OK on Uninstall confirmations in tests — press Back.

---

## 10. NEXT STEPS (prioritized backlog)

There is **no unfinished task**. Suggested order:

1. **Start-of-session routine** (always): ask the user to enable debugging; `tv.py --probe`; check that the debloat
   list is still disabled (snippet below) — Xiaomi's updater re-enables apps it updates.
   ```bash
   P tools/tv.py "pm list packages -d" | sed 's/package://' | sort > /tmp/dis.txt
   grep -v '^#' my-tv/debloat.txt | awk '{print $1}' | grep -v '^$' | sort -u > /tmp/want.txt
   comm -23 /tmp/want.txt /tmp/dis.txt     # enabled-again or not installed
   ```
2. **Fix PROMPT.md pack-size sentence** (49/109 → 54/114) and the stale code comments (§9 #4–5). Small, safe.
3. **Tray animation jank** (§9 #1): measure with Appendix B, try hardware layers / reduced invalidation, re-measure,
   show numbers.
4. **Faster on-TV glass-track builder** (§9 #2) with MediaCodec→ImageReader; cancel on clip change.
5. **Bound the poster disk cache** (§9 #3).
6. **Optional ideas the user liked or raised** (ask before starting):
   - Glass Home **screensaver** (DreamService) playing the live wallpaper with a soft clock, replacing Backdrop
     (offered 2026-11-21, user didn't decide).
   - Even clearer glass (alpha ~128) — "one-number change" offered.
   - Restrict background for rarely used apps (`cmd appops set <pkg> RUN_IN_BACKGROUND ignore`), e.g. MUBI — user
     chose to leave MUBI alone; don't do without asking.
   - Pin cleanyourtv to a commit in PROMPT.md so upstream changes can't break setup (offered, not decided).
   - Vertical (Reels/Shorts) cut of the launch video (offered).
7. **Close ADB** at the end of every session (§5.9).

---

## 11. CONVENTIONS AND THE USER'S PREFERENCES

How the user likes to work (from corrections and choices across sessions):

- **Explain before big changes**, in plain language; give a recommendation, not a menu. Short explanations when
  asked (they once asked for "three lines"). They read on a big screen; tables and bold labels help.
- **Test on the real TV before calling anything done**; show screenshots/recordings; for visual/perf work show
  before/after numbers (gfxinfo jank %, frame times, CPU, memory). They appreciated measured comparisons.
- **Ask before pushing to GitHub** — they always reply "Yes, push it" explicitly. Ask before changing release assets.
- **Disable, never uninstall system apps.** Uninstall only user-installed apps the user names, after showing size.
  **Ask before disabling anything not on `my-tv/debloat.txt`**, and add approved ones to the list with a dated note.
- **Close ADB at the end** (revoke authorisations, debugging off, reboot, confirm port closed).
- **Work with the apps already on the TV**; no Netflix (or other app) provisioning or Play Store checks.
- **English-only UI.** Tray order fixed: Netflix, Prime Video, YouTube, JioHotstar, Apple TV, Sony LIV, then All
  apps; expanded tray: the same six + 7 most-used, All apps as 14th. (They corrected an early version that showed
  Play Store instead of Sony LIV and lacked All apps when expanded.)
- **Privacy:** never print the TMDB token; keep the user's work email out of everything (commits use the GitHub
  noreply email); no IPs/city/viewing history in public files; don't leave logging of viewing data; delete temp
  files from the TV (recordings, scripts) after use.
- **Don't circumvent the work-managed browser policy** on their Mac.
- **No Homebrew**; PyPI-packaged tools were preferred for ffmpeg.
- **Mist → cloudy clip**; city-specific settings live only in private config (`my-tv/glass.properties`).
- **"Budget TV"** = 1 GB RAM / limited memory; they accepted the 1.5 GB RAM line and asked for <1 GB free storage → 720p.
- Code style: Java, 4-space indent, ≤120 columns, explanatory Javadoc on classes and non-obvious methods, comments
  explain *why*; constants in UPPER_SNAKE; UI strings in sentence case with "·" separators and real ellipsis "…".
- Commit style: `Glass Home 0.N: <change>` / `wallpapers: <change>`; body explains what and why, notes the TV tested.
- Bump `versionCode`/`versionName` for each change installed on the TV.
- Keep the two launcher copies in sync (edit `glass-repo`, rsync to `my-tv/glass-launcher`, never the reverse except
  for temporary debug code, which must be removed by re-syncing).

---

## 12. SECRETS AND EXTERNAL DEPENDENCIES (locations only, never values)

| Secret / config | Location | Notes |
|---|---|---|
| TMDB API Read Access Token | `cleanyourtv/my-tv/tmdb_key.txt` (241 bytes) | Compiled into BuildConfig; never print/log/commit. In other setups: `<repo>/tmdb_key.txt` (git-ignored) |
| Launcher config (city, coords, region, language, tray) | `cleanyourtv/my-tv/glass.properties` | Private; template `glass-repo/glass.properties.example` |
| APK signing key | `~/.android/debug.keystore` (Android debug key) | Needed to `pm install -r` over the installed app |
| ADB key pair | `cleanyourtv/tools/adbkey/` | Trusted by the TV only after the user accepts "Allow USB debugging?" |
| GitHub auth | gh login stored by gh (`~/.config/gh/hosts.yml` + macOS keychain) **[UNVERIFIED storage detail]** | Account `diganta-svnit` |
| cleanyourtv recovery records | `~/.cleanyourtv/recovery-<tv ip>-*.json` (7 files), copy in `my-tv/backup/` | Needed by `tools/restore.sh` |
| Android SDK licences | `~/Library/Android/sdk/licenses` | — |

External services: **TMDB** (api.themoviedb.org/3 + image.tmdb.org, token required; the user's TMDB account;
its email is in the owner's private handover), **Open-Meteo** forecast + geocoding (no key; CC BY 4.0 attribution in README),
**GitHub** repo + Release v0.5 assets, **AdGuard DNS** (Private DNS on the TV), YouTube (trailers: `https://www.youtube.com/watch?v=<TMDB video key>` opened
with package `com.google.android.youtube.tv`), Pexels/Pixabay (wallpaper sources, their licences), **cleanyourtv** upstream
(github.com/Gathin23/cleanyourtv, MIT), latent-spaces/brag (video skill).

URLs:
- Repo: https://github.com/diganta-svnit/Clean-TV---Glass-Launcher
- Release: https://github.com/diganta-svnit/Clean-TV---Glass-Launcher/releases/tag/v0.5
  - `glass-home-wallpapers.zip` 54.2 MB, sha256 `ceaa8e9e9d657c482ef534bb309771b4174bb0c4ae118902f9053332c2e98a0d`
  - `glass-home-wallpapers-1080p.zip` 114.3 MB, sha256 `f9e68aa0e485c722ca903f946dba2a3c6a3ba5271ccafc0724c54b52b769544c`
  - (Checksums are public integrity values, not secrets.)
- Latest-download links used by PROMPT.md: `…/releases/latest/download/<pack>.zip`

---

## 13. GLOSSARY

| Term | Meaning |
|---|---|
| **Glass Home** | The user's launcher, package `tv.glasshome.launcher`, Gradle root project `glasshome` |
| **cleanyourtv / CYTV** | Upstream debloat project (Gathin23/cleanyourtv) with tools and a reference launcher |
| **com.gathin.tvhome** | cleanyourtv's reference launcher, installed first; now fallback Home, hidden in Glass Home |
| **my-tv** | `cleanyourtv/my-tv/`, the user's private workspace for this TV |
| **build copy** | `my-tv/glass-launcher`, rsync'd from `glass-repo/launcher` for device builds |
| **dock** | The first six tray apps (BuildConfig `DOCK` from `tray=` in glass.properties) |
| **tray** | Bottom glass bar of app tiles (state 0: 6+All apps; expanded: 14 slots) |
| **stacks** | Trending and Continue watching cards shown in state 2 |
| **wide / narrow** | The opened-stack panels in state 3 (cards panel / list panel) |
| **pills** | Inputs and Settings buttons top-left |
| **pane / GlassFrame** | A frosted-glass panel |
| **frost / veil / sheen / rim** | Layers of a pane: blurred backdrop, white gradient, top highlight, edge line |
| **CLEAR / SOLID** | Frost alpha 158 (wallpaper panes) / 255 (menus) |
| **glass track / `.glass`** | Per-clip file of 160×90 blurred JPEG frames, `<clip>-<bytes>.glass` |
| **poster / `-blur.jpg`** | First frame of a clip / blurred version used before the video starts |
| **wallpaper key / slot** | `<timeofday>-<weather>`, e.g. `night-rain`; pinned key = pref `wall` |
| **Automatic** | Wallpaper chosen by time of day + weather (no pin) |
| **volume light** | The streak-of-light volume overlay (VolumeService + VolumeLight) |
| **ember** | The muted state of the volume light |
| **Watch Next** | Android TV's `WatchNextPrograms` list |
| **preview card / PreviewPrograms** | Apps' home-screen rows; Netflix's "Continue Watching" card lives there |
| **PatchWall** | Xiaomi's TV home/UI (`com.mitv.tvhome.atv`), disabled |
| **MiTV Adb debugging** | Xiaomi's toggle for network ADB on port 5555 |
| **one-shot close** | The detached script that revokes + disables debugging + reboots (§5.9) |
| **budget TV** | low_ram flag, <1.5 GB RAM, or <1 GB free storage → 720p pack |
| **pack** | A wallpaper zip on the GitHub release (720p or 1080p) |
| **tv.py / b64push.py / adb-closed.py** | cleanyourtv's ADB client, file pusher, port checker |
| **brag / brag-slim** | Claude skill that made the launch video (`glass-repo/brag-output/brag.mp4`) |
| **System Audio** | HDMI-CEC mode where the soundbar owns volume (hides Android's volume UI) |
| **jank** | Frames that missed their deadline (`dumpsys gfxinfo` "Janky frames") |

---

## Appendix A. Version history (glass-repo)

| Commit | Date | Version / change |
|---|---|---|
| a92160b | 2026-11-15 | Initial commit (GitHub README) |
| b0bb984 | 2026-11-15 | Glass Home 0.5 code, PROMPT.md, README, wallpaper guide (first public version) |
| 32834f0 | 2026-11-20 | 0.6 Watch Next in Continue watching; Trending Films/Series rows |
| 0ba5697 | 2026-11-20 | 0.7 glass darkens over bright wallpapers; stronger text shadow; .gitignore for brag |
| 00275bb | 2026-11-20 | wallpapers: 1080p pack; setup picks pack by `wm size` |
| cf9e81f | 2026-11-21 | wallpapers: budget TVs keep 720p |
| 24e4790 | 2026-11-21 | 0.8 volume light |
| 05db6a0 | 2026-11-21 | 0.9 app list refreshes on package changes |
| 3edbfe0 | 2026-11-21 | 0.10 glass tracks (frame-by-frame glass); packs updated |
| a6eb149 | 2026-11-21 | 0.11 clearer glass |
| (next) | 2026-12-03 | 0.12 Rabbit Ears readiness buddy under the clock |

Pre-git history (2026-11-15, in `my-tv/glass-launcher` before publishing): phases 1–4 (glass + clock/weather +
tray + inputs + all apps → video wallpaper → TMDB Trending + Settings → Continue watching), Find with Google
switch, wallpaper picker, hold-OK uninstall menu, ECMWF weather, city search, `glass.properties`.

Measured performance (Appendix B script, TV at Home, 720p clips):

| Version | Home idle jank | 90th pct | Frames/15 s | Tray anim jank | CPU launcher | Memory |
|---|---|---|---|---|---|---|
| 0.9 (1.5 s glass) | 0% | 7 ms | 377 | 40.6% | 33% | 38 MB |
| 0.10 test: getBitmap 30/s | 100% | 44 ms | 311 | 72.6% | 41% | 41 MB |
| 0.10 glass tracks | 0% | 10 ms | 751 | 38.6% | 43% | 52 MB |

## Appendix B. Benchmark script (was in a temp folder; recreate if needed)

```bash
#!/bin/bash
# Usage: measure.sh <label>   (TV_HOST set, debugging on, Glass Home installed)
cd "$TVL/cleanyourtv"   # TVL = path to the TV Launcher folder
tools/venv/bin/python -I tools/tv.py "
P=\$(pidof tv.glasshome.launcher)
input keyevent HOME; sleep 4
dumpsys gfxinfo tv.glasshome.launcher reset >/dev/null; logcat -c
top -n 5 -d 3 -b | grep -E 'glasshome|surfaceflinger|media.codec' | awk '{s[\$NF]+=\$9; n[\$NF]++} END {for (k in s) printf \"cpu %-40s avg %.1f%%\\n\", k, s[k]/n[k]}'
echo '--- idle 15 s with video:'
dumpsys gfxinfo tv.glasshome.launcher | grep -E 'Total frames rendered|Janky frames|90th percentile|95th percentile|99th percentile'
echo gc-pauses-idle: \$(logcat -d | grep -c \"\$P.*GC freed\")
dumpsys gfxinfo tv.glasshome.launcher reset >/dev/null; logcat -c
for c in 1 2; do input keyevent DPAD_DOWN; sleep 1.2; input keyevent DPAD_DOWN; sleep 1.2; input keyevent DPAD_UP; sleep 1.2; input keyevent DPAD_UP; sleep 1.5; done
echo '--- tray animations (2 cycles):'
dumpsys gfxinfo tv.glasshome.launcher | grep -E 'Total frames rendered|Janky frames|90th percentile|95th percentile|99th percentile'
echo gc-pauses-anim: \$(logcat -d | grep -c \"\$P.*GC freed\")
dumpsys meminfo tv.glasshome.launcher | grep -E 'TOTAL:' | head -1
input keyevent HOME
" 2>&1 | sed "s/^/[$1] /"
```

## Appendix C. Wallpaper pipeline

1. Originals: `my-tv/wallpapers/<slot>.mp4` (slots: morning/day/evening/night × clear/cloudy/rain; sources mixed
   4K/1080p/720p; morning-clear is 720p). Checklist `my-tv/wallpapers/VIDEO-LIST.md`.
2. Convert: `FFMPEG=<ffmpeg path> bash glass-repo/wallpapers/convert.sh cleanyourtv/my-tv/wallpapers` (720p → `tv/`),
   `RES=1080 …` (→ `tv1080/`). Per clip: seamless loop (≤24 s, crossfade 1.5–2 s, fps capped 30, H.264 high,
   crf 22/21), poster `.jpg`, `-blur.jpg`, and glass track `-<size>.glass` (`scale=160:90:flags=area,gblur=sigma=4.5`,
   `-q:v 5 -f mjpeg`). Frame counts must match the clip (verified: day-clear 578/578).
3. Package: `cd tv && zip -q -X -0 <pack>.zip *.mp4 *.jpg *.glass` (48 files). Upload with
   `gh release upload v0.5 <zip> --repo diganta-svnit/Clean-TV---Glass-Launcher --clobber`, update notes/checksums,
   update sizes in README/PROMPT. **Ask the user first.**
4. Push to TV: §5.3. Glass Home prunes `.glass` files that don't match a clip's size.

## Appendix D. Launch video

Made with `brag-slim` on 2026-11-20: `glass-repo/brag-output/brag.mp4` (23 s, 1920×1080, 30 fps, original
synthesized D-minor 120 BPM soundtrack), `brag.jpg` poster, `share-copy.txt`, `brag-plan.md`, build scripts in
`brag-output/work/` (`build.sh`, `audio.py`, Chrome-rendered cards). Material: `glass-repo/brag-assets/`
(5 recordings, stills, wallpapers, README shot list). Both folders are git-ignored. The user approved showing their
viewing history and city in it; the video was **not** published by me.

## Appendix P. Private details

Not in this public copy. The complete handover, with the TV's IP address, the user's city and similar private
details, is `TV Launcher/HANDOVER.md` on the user's Mac (the folder that contains this repo).
