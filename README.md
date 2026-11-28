# Moon Phase widget (mphase)

An Android home-screen app widget that shows the **current moon phase** as an
image, with **black made transparent** so the moon blends seamlessly into
whatever background sits behind the widget.

No network access, no API keys, no third-party libraries — everything is
computed on-device. (A network connection is only needed to *regenerate* the
images; the app ships ready-made PNGs.) Uses Material 3 / AndroidX; otherwise
pure Android framework.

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
  dark (shadowed) side's **transparency** (0–100%, default **70%**) and **color**
  (RGB sliders + presets + live preview + hex). Android launches it when you
  add the widget; re-open it to edit. Saved in `SharedPreferences`
  (`MoonWidgetPrefs`) and applied at render time; all widgets refresh on save.
- **Modern Material 3 UI.** `androidx.appcompat` + `com.google.android.material`
  (Material 3), `Theme.Material3.DayNight.NoActionBar`, `MaterialButton`,
  `Slider`, Material color tokens, dark surfaces; `android.useAndroidX=true`.
  (The home-screen widget itself stays `RemoteViews`.)
- **App frontend.** A **launchable app** (`MoonWidgetAppActivity`, `MAIN` +
  `LAUNCHER`) controls **all options** in one screen: dark-side transparency +
  color, **black→transparent cutoff** (0–255, `0`=exact `#000000`), and
  **Reset**; **Done** saves + refreshes every widget. Shares the same
  `MoonWidgetPrefs` as the widget-configure screen.
- **Minimal battery.** No background services, wakelocks, network, or polling;
  no `ACTION_TIME_TICK`. A **daily** periodic check (`updatePeriodMillis=86400000`,
  Android also throttles in Doze/idle), plus event-driven refresh (clock/
  timezone change, boot, tap, resize, settings change). The expensive rendered
  bitmap is **cached** and only recomputed when the moon phase or dark-side
  settings change; `RemoteViews` reuses it. `updatePeriodMillis=0` would go
  fully event-driven at the cost of possibly missing a phase-boundary flip.
- **Stays up to date.** Refreshes daily, on widget
  add/enable/resize, when the clock or timezone changes, after boot, and when
  the user taps the widget.
- **Works offline** and is timezone-independent (the phase is a UTC instant).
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
onto the home screen, resize as desired. Tap the widget to force a refresh.

## How it works

### Moon phase calculation — `MoonPhaseCalculator.kt`

A pure-Kotlin implementation of **Jean Meeus, *Astronomical Algorithms*,
Chapter 49 ("Phases of the Moon")**:

1. Find accurate **New Moon** times bracketing `now`. Lunation `k=0` is
   2000-01-06; the base `JDE0 = 2451550.09766 + 29.530588861·k + …` is corrected
   with Meeus' periodic terms (Sun/Moon mean anomalies, argument of latitude,
   node, eccentricity `E` factors) plus the small planetary `A1…A14` term.
   Resulting event times are accurate to well under a minute.
2. Compute the fractional position `p` inside the current lunation
   (0 at last New Moon → 1 at next New Moon), using the **actual** length of
   this lunation (no drift from a fixed average period).
3. Classify into 8 equal regions: `index = floor((p + 1/16) · 8) mod 8`
   (0 = New Moon, 2 = First Quarter, 4 = Full Moon, 6 = Last Quarter).
   Boundaries sit halfway between events. Also exposes illuminated fraction
   and age in days.

Verified by `MoonPhaseCalculatorTest` against known events
(e.g. New Moon 2000-01-06, New Moon 2024-04-08 total solar eclipse,
First Quarter 2024-04-15, Full Moon 2024-04-23, Last Quarter 2024-04-30,
and a full-cycle walk).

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
real texture, shadowed = darkened real texture + faint **earthshine**
(`SHADOW=0.16`, `EARTHSHINE=0.02`), no channel pure black so dark moon is
never mistaken for empty space; **empty space = pure black**; **slight glow**
= soft white-with-partial-alpha outer halo (`glow=blur(lit)`,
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
  tap-to-refresh (`ACTION_REFRESH` `PendingIntent`), refresh-all.
- `MoonWidgetRenderer` — builds `RemoteViews`: loads the phase drawable
  (`inScaled=false`), converts black→transparent, sets image + label.
- `app/src/main/res/xml/moon_widget_info.xml` — `appwidget-provider` metadata
  (`updatePeriodMillis=86400000`, resize, `home_screen`, transparent initial
  layout).
- `app/src/main/res/layout/widget_moon.xml` — transparent container,
  `fitCenter` `ImageView` + phase-name label.
- `app/src/main/AndroidManifest.xml` — exported=false `APPWIDGET_UPDATE`
  receiver (+ `TIME_SET`, `TIMEZONE_CHANGED`, `BOOT_COMPLETED`, `REFRESH`)
  and `RECEIVE_BOOT_COMPLETED` permission. No launcher activity required.

## Project layout

```
app/src/main/java/com/mphase/
    MoonWidgetProvider.kt       AppWidgetProvider
    MoonWidgetRenderer.kt       RemoteViews construction
    MoonPhaseCalculator.kt      Meeus ch.49 phase engine
    MoonPhase.kt                8-phase enum -> drawable + label
    BlackTransparency.kt        black -> transparent pixel conversion
app/src/main/res/...            layout, widget info, strings, 8 moon PNGs
app/src/test/java/com/mphase/   JVM unit tests
tools/generate_moon_images.py   image generator
```
