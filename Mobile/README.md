# Rush Hour Highway — Mobile (Compose Multiplatform)

Android + iOS app. Screen flow: [APP_FLOW.md](APP_FLOW.md). Game rules: [../GAME_SPEC.md](../GAME_SPEC.md).

## Versions

Kotlin 2.2.20 · Compose Multiplatform 1.9.1 · AGP 8.12.3 · Gradle 8.14.3 · JDK 17 · minSdk 24 · iOS 15+

## Run

**Android** (Android Studio: open `Mobile/`, run `composeApp`), or:

```bash
./gradlew :composeApp:installDebug
```

**iOS:** open `iosApp/iosApp.xcodeproj` in Xcode, pick a simulator, Run.
For a real device set `TEAM_ID` in `iosApp/Configuration/Config.xcconfig`.

## Layout

```
composeApp/src/
  commonMain/  shared code (≈ everything)
    App.kt                 navigation between screens
    data/                  settings, best score, saved run, formatting
    ui/theme/PixelTheme.kt retro palette + font
    ui/components/         pixel buttons, panels, progress & status bars, dialog
    ui/screens/            Splash, Home, HowToPlay, Settings, Game, Pause, GameOver
  androidMain/ MainActivity + SharedPreferences store
  iosMain/     MainViewController + NSUserDefaults store
iosApp/        Xcode wrapper project (SwiftUI)
```

## Status

| Done | To do |
|---|---|
| All screens & navigation from APP_FLOW | Port game engine (GAME_SPEC §7) into `commonMain/game/` |
| Pixel theme, segmented progress/status bars | Real renderer: traffic, scenery, packs, effects (§8) |
| Settings saved (sound, vibration, season, time, unit) | Season/time progression & visuals (§16) |
| Best score saved; Resume shown only for unfinished runs | Full saved-run snapshot (Resume currently restarts at 0) |
| Auto-pause on background; Restart confirmation | Sound (§10) & haptics (§11) per platform |
| Placeholder game: scrolling road, gas/brake, HUD | Bundle pixel font (Press Start 2P) + logo; remove `[END RUN]` debug button |
