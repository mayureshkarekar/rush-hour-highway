# Rush Hour Highway — Mobile App Flow (Final)

Target: Compose Multiplatform (Android + iOS).
Gameplay rules live in [`../GAME_SPEC.md`](../GAME_SPEC.md); season, time and unit rules are in §16 there.

---

## 1. Screen map

```
Splash ──► Home ──► Game ──► Pause ──► (Resume → Game | Restart → confirm → Game | Home)
            │ ▲        │
            │ │        └──► Game Over ──► (Play Again → Game | Home)
            │ └─────────────────────────────────────┘
            ├──► How to Play ──► Home
            └──► Settings    ──► Home
```

## 2. Screens

| # | Screen | Contents | Behaviour / navigation |
|---|---|---|---|
| 1 | **Splash** | • Game logo<br>• Small vintage progress bar: segmented 8-bit blocks filling one at a time | Loads settings, best score and saved run → **Home** automatically |
| 2 | **Home** | • **Resume** (only if an unfinished run exists)<br>• **New Game**<br>• **How to Play**<br>• **Settings** | Resume → Game (continue saved run)<br>New Game → Game (fresh run; saved run discarded) |
| 2a | **How to Play** | Goal, touch controls (Gas, Brake, Left, Right, Nitro), health packs, nitro, near misses, traffic types, changing seasons/time | Back → Home |
| 2b | **Settings** | • Sound: On / Off (default On)<br>• Vibration: On / Off (default On)<br>• Season: **Automatic** (default) / Summer / Winter / Autumn / Rainy<br>• Time: **Automatic** (default) / Morning / Evening / Night<br>• Distance Unit: Kilometers / Meters (default Meters) | Saved instantly. Back → Home |
| 3 | **Game** | Road, traffic, health & nitro bars, distance (chosen unit), pause button, touch controls | Pause button, app backgrounded, or **10 s without touching any control** → **Pause**<br>Health 0 → **Game Over**<br>Run state saved continuously for Resume |
| 4 | **Pause** | • Resume<br>• Restart<br>• Home | Resume → Game<br>Restart → **confirm dialog** ("Restart? Current run will be lost." Yes / No) → new run<br>Home → Home (run kept → Resume shown) |
| 5 | **Game Over** | • Distance<br>• Time<br>• Near misses<br>• All-time best (+ "NEW BEST!" badge) | Play Again → new run<br>Home → Home (no Resume; saved run cleared) |

## 3. Resume rules

| Situation | Resume on Home? |
|---|---|
| Never played | No |
| Run in progress, app closed / backgrounded / Home from Pause | **Yes** |
| Run ended in Game Over | No |
| New Game started | Previous saved run discarded |

Saved run = full simulation state (player, traffic, packs, distance, stats, season/time progress). Resuming continues driving immediately (no pause dialog).

## 4. Theme

| Area | Decision |
|---|---|
| Font | Pixel font, e.g. *Press Start 2P* (OFL), everywhere |
| Style | Retro 8-bit: blocky buttons, hard pixel borders, no rounded corners, limited palette |
| Game art | Pixel-art cars, road, scenery and weather |
| Sound | Chiptune-style beeps (synth tones, as in the web version) |
| Dialogs | Same pixel style (e.g. Restart confirmation) |

## 5. Season & time (summary — details in GAME_SPEC §16)

- **Visual only** — no effect on grip, speed, spawns or visibility.
- **Automatic (default):** starts from the phone's date/clock, then changes **gradually during the run**.
- **Manual:** the chosen season/time is fixed for the whole run.
