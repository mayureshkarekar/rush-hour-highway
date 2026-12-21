# Rush Hour Highway

Endless top-down traffic-dodger game. **Mobile first** (Compose Multiplatform, Android + iOS); a `Web/` folder will be added after Mobile is finished.

**Start every session by reading `PROGRESS.md`. End every session by updating it.**

## Layout
```
Mobile/                     Gradle + Xcode project (keep these files together)
  APP_FLOW.md               screens, navigation, resume rules, theme
  composeApp/src/
    commonMain/kotlin/com/rushhour/highway/
      App.kt                navigation + saved-run hook
      domain/model/         GameSettings + setting enums, Difficulty (pure Kotlin, depends on nothing)
      data/                 GameRepository (best score, saved run), KeyValueStore
      game/                 pure Kotlin, no Compose: GameConfig (all tuning), GameEngine (sim step),
                            Model (entities/state), Zones (City/Village/Jungle/Bridge/Hills),
                            Environment (season/time, visual only), Feedback (sound/haptics API)
      presentation/         GameViewModel (one run: engine, frame loop, effects, feedback; plain Kotlin)
      ui/format/            formatDistance, formatRunTime (display text)
      ui/game/              GameRenderer (Compose Canvas drawing of the engine state)
      ui/screens/           Splash, Home, HowToPlay, Settings, Game, Pause, GameOver
      ui/components/        PixelComponents (buttons, panels, bars, dialog)
      ui/theme/             PixelTheme (palette + Press Start 2P font)
    commonTest/             game/ (engine, zones, environment), data/ (repository), ui/format/, presentation/ (GameViewModel)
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
- All gameplay numbers go in `game/GameConfig.kt`; season/time is visual only and never touches physics.
- Shared code goes in `commonMain`; platform code only for audio, haptics and storage.
- Keep game logic pure and covered by `commonTest`.
- Game rules spec: `GAME_SPEC.md` (currently missing — see PROGRESS.md). Read only the section you need.
- Short answers; don't re-explain the project; edit files rather than reprinting them.
