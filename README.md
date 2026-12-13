# Moon Phase widget (mphase)

An Android home-screen app widget that shows the **current moon phase** as an
image, with **black made transparent** so the moon blends seamlessly into
whatever background sits behind the widget.

No network access, no API keys, no third-party libraries — everything is
computed on-device. (A network connection is only needed to *regenerate* the
images; the app ships ready-made PNGs.) Uses Material 3 / AndroidX; otherwise
pure Android framework.

## Screenshots

<p align="center">
  <img src="docs/screenshots/app.png" width="30%" alt="Moon Phase app settings" />
  <img src="docs/screenshots/configure.png" width="30%" alt="Widget configuration screen" />
  <img src="docs/screenshots/widget.png" width="30%" alt="Moon Phase home-screen widget" />
</p>

<p align="center">
  <img src="docs/screenshots/app-advanced.png" width="30%" alt="Glow strength and black cutoff controls" />
</p>

<p align="center">
  <img src="docs/screenshots/phases.png" width="80%" alt="The eight principal moon phases" />
</p>

## Death Star preview

<p align="center">
  <img src="docs/images/death-star.png" width="18%" alt="Real Death Star source asset" />
  <img src="docs/images/death-star-phases.png" width="78%" alt="Death Star shaded by the eight moon phases" />
</p>

The phase sheet is rendered by the app’s current Android renderer from the real
source asset and the existing moon-phase masks. The source, modifications, and
CC BY-SA attribution are documented in `docs/DEATH_STAR_ASSET.md`.

## Features

- **Current phase, computed accurately.** The widget picks one of the eight
  principal phases and keeps it current:
  New Moon, Waxing Crescent, First Quarter, Waxing Gibbous,
  Full Moon, Waning Gibbous, Last Quarter, Waning Crescent.
- **Actual image of the Moon, per phase.** Eight 256×256 PNGs in
  `app/src/main/res/drawable/`
  (`moon_new`, `moon_waxing_crescent`, `moon_first_quarter`, `moon_waxing_gibbous`,
  `moon_full`, `moon_waning_gibbous`, `moon_last_quarter`, `moon_waning_crescent`),
  rendered from a **real lunar-surface photograph** (NASA LROC map, public
  domain) with correct phase shading, not a synthetic white disc. The
  **shadowed moon is still real, opaque dark moon** (darkened texture +
  faint earthshine), not pure black; only empty space is black.
- **Death Star option.** A persisted **Death Star** checkbox in both
  configuration screens replaces the moon source image with a real, greyscale
  256×256 `moon_death_star` asset derived from a CC BY-SA photograph of the
  Death Star filming model; it is **off by default**. Eight
  `death_star_*.png` phase assets are generated from that real source with the
  **same pre-rendered terminator, shadow, and earthshine shading model as the
  moon images**. The
  renderer then applies the same current-phase `darkMask`/`litMask`,
  dark-side transparency/color, black cutoff, glow, black→transparent,
  hemisphere orientation, caching, and scheduled refreshes. The phase name and
  calculation remain unchanged; **South** rotates the shaded Death Star 180°.
  Attribution and share-alike details are in
  `docs/DEATH_STAR_ASSET.md`, and the packaged notice is
  `app/src/main/assets/DEATH_STAR_ATTRIBUTION.txt`.
- **Hemisphere (North / South).** The southern-hemisphere sky view of the Moon
  is rotated 180° relative to the north (waxing/waning lit side swaps and
  surface features invert). A **Hemisphere** selector (`North` default /
  `South`) in both the configure screen and the app frontend flips the rendered
  image at render time via `MoonWidgetRenderer` — no duplicate assets needed.
- **Black → transparent.** Images ship on a pure black background; at runtime
  every black pixel (`#000000`) is converted to full transparency
  (`Color.TRANSPARENT`). The widget background is transparent too, so the moon
  blends with any wallpaper/theme. See `BlackTransparency`.
- **Slight glow on the light side.** The lighter (lit) region has a subtle
  outer glow: a soft halo of white with partial alpha fading past its edge.
  **Adjustable at runtime** (`glowStrength` 0–1, default `0.45`, `0` = off;
  `glowRadius`, `glowPasses`; frontend slider "Glow strength"). NOT baked into
  images: shipped images have no glow; `MoonImageProcessor.applyGlow` adds it
  underneath around the lit region using `*_litmask.png`.
- **Gradient at the terminator.** Light→dark isn't a hard cut: a smooth
  terminator (`smoothstep` over `n·s`, `TERMINATOR_WIDTH=0.18`) bridges lit
  and dark, the dark-side mask carries `1-shade` as gradient alpha, and the
  app blends lit→dark + opaque→(user transparency) across it.
- **Frontend: dark-side controls.** A **configuration screen** lets you set the
  **hemisphere** (North/South), **Death Star**, and the dark (shadowed) side's
  **transparency** (0–100%, default **70%**) and **color** (RGB sliders +
  presets + live preview + hex). Android launches it when you add the widget;
  **tapping the widget re-opens it** to edit. Saved in `SharedPreferences`
  (`MoonWidgetPrefs`) and applied at render time; all widgets refresh on save.
- **Modern Material 3 UI.** `androidx.appcompat` + `com.google.android.material`
  (Material 3), `Theme.Material3.DayNight.NoActionBar`, `MaterialButton`,
  `Slider`, Material color tokens, dark surfaces; `android.useAndroidX=true`.
  (The home-screen widget itself stays `RemoteViews`.)
- **App frontend.** A **launchable app** (`MoonWidgetAppActivity`, `MAIN` +
  `LAUNCHER`) controls **all options** in one screen: hemisphere, **Death
  Star**, dark-side transparency + color, **black→transparent cutoff**
  (0–255, `0`=exact `#000000`), and **Reset**; **Done** saves + refreshes
  every widget. Shares the same
  `MoonWidgetPrefs` as the widget-configure screen.
- **Midnight refresh.** A one-shot `AlarmManager.RTC_WAKEUP` alarm targets the
  next local **00:00**, is re-scheduled after each midnight firing, and renders
  every placed widget. The rendered cache is cleared at midnight. Android’s
  local timezone determines which midnight is meant. With
  `SCHEDULE_EXACT_ALARM` granted, `setExactAndAllowWhileIdle` is used; otherwise
  the app falls back to `setAndAllowWhileIdle`. **Android/OS scheduling rules
  (Doze, battery restrictions, exact-alarm permission, device idle quotas) can
  delay delivery; 00:00 is the requested trigger, not a hard real-time
  guarantee.** Scheduling is restored on widget add/update, boot, clock changes,
  and timezone changes; it is cancelled when the last widget is removed.
- **Minimal battery.** No background services, app wakelocks, network, or
  polling; no `ACTION_TIME_TICK`. An inexact **daily periodic check**
  (`updatePeriodMillis=86400000`, additionally throttled by Android in
  Doze/idle) remains as a fallback, plus event-driven refresh (clock/timezone
  change, boot, resize, settings change). The expensive rendered bitmap is
  **cached** and recomputed only when the moon phase, hemisphere, **Death
  Star**, dark-side settings, black cutoff, or glow change—or when a render
  explicitly clears the cache, including local midnight. `RemoteViews` are
  re-sent even when cached pixels are reused. `updatePeriodMillis=0` would rely
  only on explicit triggers.
- **Stays up to date.** Refreshes at local midnight, daily, on widget
  add/enable/resize, when the clock or timezone changes, when settings change,
  and after boot.
- **Tap to configure.** Tapping the widget opens the configuration screen
  (hemisphere, dark-side transparency/color); saving refreshes every widget.
- **Works offline.** Moon-phase calculation uses UTC instants; midnight
  scheduling uses the device’s local timezone.
- **App icon.** Adaptive icon (`res/mipmap-anydpi-v26/ic_launcher*.xml`,
  `res/drawable/ic_launcher_foreground.xml`, black background, **monochrome**
  variant for Android 13 themed icons, `ic_launcher_round`): a white crescent
  moon with a faint glow, matching the widget.

## GitHub

Source lives in `ashrufr/mphase`. Create + push with `scripts/setup_github.sh`
(requires `gh auth login`, or `GH_TOKEN=...`; `gh repo create` +
`git@github.com:ashrufr/mphase.git`). In-app **About** screen
(`MoonWidgetAboutActivity`) mirrors the `about_text`.

## Building

Requirements: JDK 17+, Android SDK (platform 34, build-tools 34; `ANDROID_HOME`
or `local.properties` with `sdk.dir=...`).

```bash
./gradlew assembleDebug            # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # run unit tests
```

## Installing

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

Then on the launcher: **long-press home screen → Widgets → Moon Phase**, drag
onto the home screen, resize as desired. Tap the widget to open its settings.

## How it works

### Moon phase calculation — `MoonPhaseCalculator.kt`

A pure-Kotlin implementation of **Jean Meeus, *Astronomical Algorithms***:

1. **New Moon times** (ch. 49, "Phases of the Moon") are computed to bracket
   `now`. Lunation `k=0` is 2000-01-06; the base
   `JDE0 = 2451550.09766 + 29.530588861·k + …` is corrected with Meeus' periodic
   terms (Sun/Moon mean anomalies, argument of latitude, node, eccentricity `E`
   factors) plus the small planetary `A1…A14` term. Event times are accurate to
   well under a minute. These give the **lunation age/length**.
2. **Phase selection** uses the true geocentric **elongation** of the Moon from
   the Sun — the quantity almanacs use — rather than an equal-time split of the
   lunation. The Sun's ecliptic longitude comes from ch. 25; the Moon's from
   ch. 47 (table 47.A, 60 periodic terms plus the A1/A2/A3 corrections). This
   follows the Moon's non-uniform motion, so boundaries are exact (the naive
   equal-slice method can be off by hours and pick the wrong phase/image).
   With elongation `e` (0 = New, 90 = First Quarter, 180 = Full,
   270 = Last Quarter): `index = floor((e/360 + 1/16) · 8) mod 8`, boundaries
   halfway between principal phases; illuminated fraction
   `= (1 − cos e) / 2`.
3. Also exposes the lunation fraction, illuminated fraction and age in days.

Verified by `MoonPhaseCalculatorTest` against known events
(e.g. New Moon 2000-01-06, New Moon 2024-04-08 total solar eclipse,
First Quarter 2024-04-15, Full Moon 2024-04-23, a full-cycle walk, and a
regression for 2026-12-03, which is a Waning Crescent and not Last Quarter).

### Moon images — `tools/generate_moon_images.py`

**Actual image of the Moon.** Phases are rendered from a real lunar-surface
texture, not a synthetic white disc. `tools/moon_texture.jpg` is the NASA
**CGI Moon Kit** lunar colour map *Lroc color poles 1k* (Lunar Reconnaissance
Orbiter, public domain; source: NASA / Wikimedia Commons). For each output
pixel inside the lunar disc the 3D normal is computed, the real texture is
sampled at the matching longitude/latitude, and sphere geometry + a
directional sun (`s=(sin λ,0,-cos λ)`, `n·s>0` = lit, λ=phase angle) decides
lit vs shadowed.

Regenerate the drawables (requires Pillow + numpy for image I/O):

```bash
python3 tools/generate_moon_images.py app/src/main/res/drawable [texture.jpg]
```

**Output** (RGBA PNG, 256×256): opaque real Moon inside the disc — lit =
real texture lifted by a soft camera-style exposure curve
(`1 - exp(-LIT_EXPOSURE·x)`, `LIT_EXPOSURE=2.5`) so the night-sky Moon is
bright without clipping highlight detail, shadowed = darkened real texture +
faint **earthshine** (`SHADOW=0.16`, `EARTHSHINE=0.02`), no channel pure black
so dark moon is never mistaken for empty space; **empty space = pure black**;
**slight glow** = soft white-with-partial-alpha outer halo (`glow=blur(lit)`,
`GLOW_STRENGTH=0.45`, `GLOW_RADIUS=8`, `GLOW_PASSES=2`). Pure-black space is
later removed; everything else is preserved.

### Black → transparent — `BlackTransparency.kt`

`makeBlackTransparent(bitmap, threshold)` decodes a software `ARGB_8888` copy,
scans pixels, and replaces every pixel whose red, green **and** blue channels
are all ≤ `threshold` (default 0; `0` = exact `#000000` only) with
`Color.TRANSPARENT` (alpha 0), preserving everything else. The pure pixel
transform `transparentBlackPixels` is unit-tested. The image is then passed to
`RemoteViews.setImageViewBitmap`, and the layout background is transparent, so
black areas reveal whatever is behind the widget.

### Widget wiring

- `MoonWidgetProvider` — `AppWidgetProvider`; `onUpdate`, `onReceive`,
  refresh-all; local-midnight scheduling. Tapping the widget opens
  `MoonWidgetConfigActivity`.
- `MoonWidgetRenderer` — builds `RemoteViews`: loads the phase drawable
  (`inScaled=false`), converts black→transparent, sets image + label.
- `app/src/main/res/xml/moon_widget_info.xml` — `appwidget-provider` metadata
  (`updatePeriodMillis=86400000`, resize, `home_screen`, transparent initial
  layout).
- `app/src/main/res/layout/widget_moon.xml` — transparent container,
  `fitCenter` `ImageView` + phase-name label.
- `app/src/main/AndroidManifest.xml` — exported=false `APPWIDGET_UPDATE`
  receiver (+ `TIME_SET`, `TIMEZONE_CHANGED`, `BOOT_COMPLETED`,
  `MIDNIGHT_REFRESH`), `RECEIVE_BOOT_COMPLETED`, and `SCHEDULE_EXACT_ALARM`
  permissions. No launcher activity required.

## Project layout

```
app/src/main/java/com/mphase/
    MoonWidgetProvider.kt       AppWidgetProvider
    MoonWidgetRenderer.kt       RemoteViews construction
    MidnightRefreshScheduler.kt Local-midnight AlarmManager scheduling
    MoonPhaseCalculator.kt      Meeus ch.49 phase engine
    MoonPhase.kt                8-phase enum -> drawable + label
    BlackTransparency.kt        black -> transparent pixel conversion
app/src/main/res/...            layout, widget info, strings, 8 moon PNGs,
                                8 phase-shaded Death Star PNGs
app/src/test/java/com/mphase/   JVM unit tests
tools/generate_moon_images.py   moon image generator
tools/generate_death_star_images.py
                                Death Star phase image generator
```
