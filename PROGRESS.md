# Progress

_Last updated: 2026-12-21_

## Current state
- Mobile app (`Mobile/`): all screens and navigation from `APP_FLOW.md` done; pixel theme and font bundled.
- Clean architecture in place (see CLAUDE.md layout): engine in `domain/engine`, app rules in `presentation/AppViewModel`, run logic in `presentation/GameViewModel`, renderer in `ui/game`. 92 unit tests.
- Android: sound + vibration via `AndroidFeedback.kt`.
- Repo cleaned on 2026-12-21: web version, build output and caches removed. Root now holds only `Mobile/` + these docs.
- Build, tests and iOS compile pass; app verified on a Motorola Edge 40 (new game, pause, home, resume).
- Branch: `feature/android/foundation` (plan: Android v1.0.0 first, then iOS, then Web).

## Next steps
1. Restore `GAME_SPEC.md` (deleted with the web files) and put it at the root; `Mobile/README.md` and `Mobile/APP_FLOW.md` link to `../GAME_SPEC.md`.
2. Add GitHub Actions CI (tests + Android build).
3. Full saved-run snapshot, test-first (Resume currently only records that a run exists — `domain/usecase/StartRun.kt`). Today Resume after an app restart starts a fresh run.
4. iOS sound (AVAudioEngine) — `MainViewController.kt:23`.
5. Update the stale status table in `Mobile/README.md`.

## Open issues / decisions
- `GAME_SPEC.md` missing → engine rules can only be read from `GameConfig.kt` / `GameEngine.kt` until restored.

## Session log
- 2026-12-21: clean-architecture refactor on feature/android/foundation (domain/data/presentation/ui layers, AppViewModel, GameViewModel, use cases); tests 19 → 92; idle auto-pause dropped.
- 2026-12-21: cleanup of root and Mobile folders; added CLAUDE.md, PROGRESS.md, .claude/settings.json, git.
