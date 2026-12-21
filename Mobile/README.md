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

## Test

```bash
./gradlew :composeApp:testDebugUnitTest
```

## Layout

Clean architecture; dependencies point inward (ui → presentation → domain ← data). Full map in [../CLAUDE.md](../CLAUDE.md).

```
composeApp/src/
  commonMain/  shared code (≈ everything)
    App.kt          composition root
    domain/         engine, model, ports (audio/haptics/clock), repository interface, use cases
    data/           KeyValueGameRepository
    presentation/   AppViewModel (navigation, APP_FLOW rules), GameViewModel (one run)
    ui/             screens, components, theme, renderer, formatting
  commonTest/  unit tests (mirrors commonMain)
  androidMain/ MainActivity (back button, exit), AndroidSynth + haptics, SharedPreferences store
  iosMain/     MainViewController + NSUserDefaults store
iosApp/        Xcode wrapper project (SwiftUI)
```

## Status

| Done | To do |
|---|---|
| All screens & navigation from APP_FLOW, incl. exit confirmation | Full saved-run snapshot (Resume after app restart starts a fresh run) |
| Game engine, renderer, zones, season/time visuals | iOS sound (synth) |
| Settings, best score, Resume for unfinished runs | CI (GitHub Actions) |
| Android sound and haptics | Play Store release setup (signing, store assets) |
| Mobile gameplay rules (see APP_FLOW §6) | Restore `GAME_SPEC.md` |
