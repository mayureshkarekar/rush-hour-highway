# Progress

_Last updated: 2026-12-25_

## Current state
- Mobile app (`Mobile/`): all screens and navigation from `APP_FLOW.md` done; pixel theme and font bundled.
- Clean architecture in place (see CLAUDE.md layout): engine in `domain/engine`, app rules in `presentation/AppViewModel`, run logic in `presentation/GameViewModel`, renderer in `ui/game`. 280 unit tests.
- Gameplay additions: 3-2-1 countdown before traffic, cars overtake trucks, reposition after 3 crashes in 5 s (APP_FLOW §6).
- UI: exit confirmation (Back on Home + Exit button), new control layout (◀ BRK … NOS ▶), drawn pause icon.
- Android: sound + vibration via `AndroidFeedback.kt`. Engine tone reworked to a soft hum; user to confirm it sounds right.
- Repo cleaned on 2026-12-21: web version, build output and caches removed. Root now holds only `Mobile/` + these docs.
- Build, tests and iOS compile pass; app verified on a Motorola Edge 40 (new game, pause, home, resume).
- Branch: `feature/android/foundation` (plan: Android v1.0.0 first, then iOS, then Web).

## Next steps
1. Restore `GAME_SPEC.md` (deleted with the web files) and put it at the root (optional; the docs no longer link to it).
2. Add GitHub Actions CI (tests + Android build).
3. Open review items: Play Store signing, size, version, listing and privacy policy. iOS: sound and music (`TunePlayer` is shared code, it only needs an audio output).
4. iOS sound (AVAudioEngine) and hiding the status bar — `MainViewController.kt`.
5. Play Store prep: release signing, R8, versionCode/versionName, store assets, privacy policy.

## Open issues / decisions
- `GAME_SPEC.md` missing → engine rules can only be read from `GameConfig.kt` / `GameEngine.kt` until restored.

## Session log
- 2026-12-25: three new modes: Time Attack, Fuel Run, Rival Race (rules in APP_FLOW §6, numbers in `ModeConfig`, balance checked by a bot in `ModeBalanceTest`). Saved-run format is now 6; older saves still load.
- 2026-12-25: architecture and standards check: layers and packages fine; sound and vibration are now handed to a run by `AppViewModel`. For after v1.0.0: split `GameRenderer` and `GameEngine`, make `domain/model` independent of `domain/engine`, add UI tests.
- 2026-12-25: every screen checked and fixed on emulators at 320x533, 360x640 (large text), 432x960, 800x1280 and 1280x800 dp, on Android 7 and 16.
- 2026-12-25: music only in the menus; music while driving was tried and rejected by the user.
- 2026-12-25: screen stays on while driving; 3-2-1 on resume; Hard pays double coins; Easy reaches Normal's traffic and damage by 4 km (median of a careful bot, `RunLengthTest`: Easy 12.6 km, was 17.8; Normal 7.9; Hard 5.0); guided first run; music (`domain/music`).
- 2026-12-25: back to one best score for all levels (per-level bests were tried and rejected); stored `best.<level>` values are merged into it, keeping the highest.
- 2026-12-25: rejected by the user: the warm headlight, snow and tyre tracks on the road. Snow stays on the road edges only. Mission banner has the title "MISSION COMPLETED" with the mission below.
- 2026-12-25: looks (all in `GameRenderer`): bright car at night, winter snow banks, orange evening with long shadows, worn village road, rutted dirt track in the hills.
- 2026-12-25: best score per level (the old shared one went to the level in use), best-distance line, scene banners (+5 coins), missions and daily challenge. `App` now needs a `Calendar` from each platform. Never rename a `Goal` (names are stored).
- 2026-12-25: shop prices raised: cars 500-1,500, colours 200-1,000, scenes 1,500-4,500; everything costs 15,750 (about 13 hours at the bot's 20 coins a minute).
- 2026-12-25: coins go into the wallet as they are earned. A saved run remembers how many (`SavedRun.coinsBanked`, format version 5; 3 and 4 still load).
- 2026-12-25: one round coin drawing (`PixelIcon.Coin`) for the road, counters, prices and Shop button.
- 2026-12-25: icons only on Shop (coin) and Exit (`ui/components/PixelIcons.kt`); buildings, cars and a traffic signal at the bottom of the main menu (`presentation/MenuStreet`, `ui/components/MenuStreetArt.kt`). A full road behind the menu was tried and rejected.
- 2026-12-25: near miss = close cut only (swerve out late, or cut in after passing); coins in groups of 1/3/5, mostly 1; wallet and Exit at the top right of Home. A bot now earns about 20 coins a minute (was 35); shop prices unchanged.
- 2026-12-25: shop: 5 cars, 6 colours, 3 extra scenes (Desert, Beach, Blossom), bought with wallet coins. A bot earns about 35 coins a minute without chasing them; everything costs 4,060. To add an item: `Shop.kt` + price in `ShopConfig` + drawing in `GameRenderer`; never rename an item (names are stored). Saved-run format is version 4; version 3 still loads.
- 2026-12-25: coins + wallet, near-miss coins with combo, difficulty that keeps rising, crash scene, "only x from your best". Tests: `CoinTest`, `RisingDifficultyTest`. Saved-run format is now version 3.
- 2026-12-25: 3-2-1 countdown; must-fix items from the review: full run saved and resumed, steering survives thumb slips, one hit per vehicle, HUD panel + hidden status bar, edge-only crash glow + Less flashing setting.
- 2026-12-25: obstacles three times rarer (150-300 m); road-edge slowdown, damage and warning removed, tractors are the hazard there. Tests: `RoadEdgeTest` replaces `EdgeRidingTest`.
- 2026-12-24: dividers have obstacles (cones, barrels, barriers) instead of the warning; the edge keeps its slowdown and damage. Tests: `ObstacleTest`, `EdgeRidingTest` (was `LaneRidingTest`).
- 2026-12-24: driving on the road edge or a divider is no longer safe: slowdown, then damage, with banner, sound, vibration and sparks. Tests: `LaneRidingTest`.
- 2026-12-23: architecture check. Zone, season/time, scenery and view numbers moved into `GameConfig.kt` (`ZoneConfig`, `EnvConfig`, `SceneryType`, `SCENERY_MIX`), gameplay unchanged; 3 missing tests added. Idea for after v1.0.0: split traffic and scenery out of `GameEngine.kt`. New features: write the failing test first.
- 2026-12-22: tractors are red.
- 2026-12-22: emergency vehicles and siren removed at the user's request (added in 5f69af8, tuned in 7198418). New runs start on a summer day about 65% of the time, otherwise random season and time; device clock port removed.
- 2026-12-22: only one tractor on the road at a time.
- 2026-12-22: ambulance and fire truck slowed to just above the player's speed; tractors have an amber blinking light.
- 2026-12-22: tractors (road edge), buses, taxis, ambulance and fire truck (siren, lights, overtake everyone). Vehicle sizes, speeds and frequency are one table: `TrafficType` in `GameConfig.kt`.
- 2026-12-22: speed range per vehicle type and car colour; vehicles keep a safe gap.
- 2026-12-22: scenes change every 3.5 km (was 250-700 m); lane closures come every 1.75 km in any scene.
- 2026-12-22: lane closures alternate right/left. Scrolling zone borders and continuous city building rows were tried and reverted at the user's request (40b171d, 73aabd9).
- 2026-12-22: Automatic changes season every 10 km and time of day every 5 km (replaces the 1.8 km cycle).
- 2026-12-22: Automatic season no longer stuck on snow (season length 13.5 km → 1.8 km; each run starts in a random season).
- 2026-12-22: balanced truck spawning (spaced out, never back to back).
- 2026-12-22: fixed truck-only traffic late in runs and after crashes (car speed grew past the player's; now limited). Tests: `TrafficMixTest`.
- 2026-12-21: exit confirmation, engine sound fixed (was stuck muted after refactor) and softened, 4 s clear start, overtaking, reposition after crash streak, new controls + pause icon; docs updated.
- 2026-12-21: clean-architecture refactor on feature/android/foundation (domain/data/presentation/ui layers, AppViewModel, GameViewModel, use cases); tests 19 → 92; idle auto-pause dropped.
- 2026-12-21: cleanup of root and Mobile folders; added CLAUDE.md, PROGRESS.md, .claude/settings.json, git.
