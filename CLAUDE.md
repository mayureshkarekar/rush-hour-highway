# Rush Hour Highway

Endless top-down traffic-dodger game. **Mobile first** (Compose Multiplatform, Android + iOS); a `Web/` folder will be added after Mobile is finished.

**Start every session by reading `PROGRESS.md`. End every session by updating it.**

## Layout
```
Mobile/                     Gradle + Xcode project (keep these files together)
  APP_FLOW.md               screens, navigation, resume rules, theme
  composeApp/src/
    commonMain/kotlin/com/rushhour/highway/
      App.kt                composition root: wires platform services into AppViewModel, shows screens
      domain/               pure Kotlin, no Compose; depends on nothing outside domain
        model/              GameSettings + setting enums, Difficulty
        engine/             GameConfig (all tuning), GameEngine (sim step), Model (entities/state),
                            Zones (City/Village/Jungle/Bridge/Hills), Environment (season/time, visual only)
        music/              RetroTune (the tune) and TunePlayer (its synth); platforms only output the samples
        port/               platform interfaces: GameAudio, Haptics (+ No-op versions)
        repository/         GameRepository interface (settings, best score, saved run)
        usecase/            StartRun, FinishRun
      data/                 KeyValueGameRepository, KeyValueStore (platform storage)
      presentation/         AppViewModel (navigation + APP_FLOW rules), GameViewModel (one run: frame loop,
                            effects, feedback, HUD + environment state); plain Kotlin, unit-tested
      ui/                   Compose only: screens/, components/, theme/, game/GameRenderer, format/
    commonTest/             mirrors main: domain/, data/, presentation/, ui/format/
    androidMain/            MainActivity, AndroidFeedback (synth + vibration)
    iosMain/                MainViewController (iOS feedback; sound TODO)
  iosApp/                   SwiftUI wrapper (Xcode)
  tools/                    app-icon generator scripts (Python)
```

## Commands (run from `Mobile/`)
- Tests: `./gradlew :composeApp:allTests` (fast check: `./gradlew :composeApp:testDebugUnitTest`)
- Android build/install: `./gradlew :composeApp:installDebug`
- iOS: open `iosApp/iosApp.xcodeproj` in Xcode and Run

## Rules
- Never read `build/`, `.gradle/`, `.kotlin/`, images or fonts — they are generated or binary.
- All gameplay numbers go in `domain/engine/GameConfig.kt`; mobile-only rules are listed in `Mobile/APP_FLOW.md` §6; season/time is visual only and never touches physics.
- Shared code goes in `commonMain`; platform code only for audio, haptics and storage.
- Dependencies point inward: ui → presentation → domain ← data. Logic goes in presentation/domain with tests, never in composables.
- Keep game logic pure and covered by `commonTest`.
- Game rules spec: `GAME_SPEC.md` (currently missing — see PROGRESS.md). Read only the section you need.
- Short answers; don't re-explain the project; edit files rather than reprinting them.
