# GlassOS 26 — iOS 26 Liquid Glass Launcher for Google Pixel

Native Android Home Launcher written in **Kotlin + Jetpack Compose**, inspired by **iOS 26 Liquid Glass** and tuned for **120 Hz Google Pixel displays** with **zero idle battery drain**.

## Features
- **iOS 26 Liquid Glass UI**: Continuous squircle icons, specular glass rim lighting, and 4 icon modes (*Cristal 26*, *Clásico*, *Oscuro*, *Tintado*).
- **120 Hz Spring Physics**: Tuned iOS spring transitions, clip-reveal app launches, floating Liquid Glass Dock, and morphing Search/Page-Dots pill.
- **Spotlight Search**: Pull down anywhere on Home Screen for instant app search, recent suggestions, built-in real-time math calculator, and quick web/Play/Maps actions.
- **Folders, Jiggle Mode & Haptic Touch**: Drag-to-reorder, drop-to-folder, inline folder renaming, and native Android dynamic app shortcuts.
- **App Library**: Auto-categorized Liquid Glass pods on the rightmost page + instant A–Z alphabetical index.
- **Low-Power Widgets & Badges**: Smart Stack, Clock, Calendar, Pixel Battery ring, Quick Notes, and optional event-driven red notification badges.
- **1-Tap Updates**: Built-in **Cristal 26 → Buscar actualización** updater (and full **Obtainium** compatibility via GitHub Releases).

## Zero-Idle-Battery Architecture
- Time & battery widgets subscribe to `ACTION_TIME_TICK` and `ACTION_BATTERY_CHANGED` **only** while visible (`ON_START` → `ON_STOP`).
- System wallpaper rendered natively via `windowShowWallpaper=true` (zero RAM duplication).
- Hardware `Modifier.blur` and Jiggle Mode animations shut off completely when idle.
- Release APKs compiled with **R8 minification**, resource shrinking, and **ART baseline profiles**.

## Automatic Updates on Google Pixel
1. Install the latest `GlassOS26-Launcher-Pixel.apk` from [Releases](https://github.com/marriohndz-creator/glassos-26-launcher/releases/latest).
2. For future updates with 1 tap:
   - **Inside GlassOS 26:** Long-press empty space → **Cristal 26** → **Buscar actualización**.
   - **Or via Obtainium:** Add `https://github.com/marriohndz-creator/glassos-26-launcher`.
