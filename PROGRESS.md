# Progress

_Last updated: 2026-12-21_

## Current state
- Mobile app (`Mobile/`): all screens and navigation from `APP_FLOW.md` done; pixel theme and font bundled.
- Game engine (`game/GameEngine.kt`), Canvas renderer (`game/GameRenderer.kt`), zones and season/time environment exist, with unit tests.
- Android: sound + vibration via `AndroidFeedback.kt`.
- Repo cleaned on 2026-12-21: web version, build output and caches removed. Root now holds only `Mobile/` + these docs.
- Not verified since cleanup: Gradle build and tests have not been re-run.

## Next steps
1. Restore `GAME_SPEC.md` (deleted with the web files) and put it at the root; `Mobile/README.md` and `Mobile/APP_FLOW.md` link to `../GAME_SPEC.md`.
2. Run tests + Android build to confirm the project still builds after cleanup.
3. Full saved-run snapshot (Resume currently only records that a run exists — `App.kt:57`, `GameRepository.kt`).
4. iOS sound (AVAudioEngine) — `MainViewController.kt:23`.
5. Update the stale status table in `Mobile/README.md`.

## Open issues / decisions
- Auto-pause after 10 s without touching controls (APP_FLOW) is not implemented: `idleFrames` is reset but never counted.
- `GAME_SPEC.md` missing → engine rules can only be read from `GameConfig.kt` / `GameEngine.kt` until restored.

## Session log
- 2026-12-21: cleanup of root and Mobile folders; added CLAUDE.md, PROGRESS.md, .claude/settings.json, git.
