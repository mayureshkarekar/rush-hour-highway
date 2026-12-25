# Rush Hour Highway — Mobile App Flow (Final)

Target: Compose Multiplatform (Android + iOS).
Gameplay rules: §6 below, with all numbers in `GameConfig.kt`. (The original web spec, `GAME_SPEC.md`, is missing; code comments still name its sections.)

---

## 1. Screen map

```
Splash ──► Home ──► (New Game → Choose Mode) ──► Game ──► Pause ──► (Resume → Game | Restart → confirm → Game | Home)
            │ ▲        │
            │ │        └──► Game Over ──► (Play Again → Game | Home)
            │ └─────────────────────────────────────┘
            ├──► Shop ──► (tap item → confirm → bought) ──► Home      (also from Game Over)
            ├──► How to Play ──► Home
            ├──► Settings    ──► Home
            └──► Exit (Android) ──► confirm ──► app closes
```

## 2. Screens

| # | Screen | Contents | Behaviour / navigation |
|---|---|---|---|
| 1 | **Splash** | • Game logo<br>• Small vintage progress bar: segmented 8-bit blocks filling one at a time | Loads settings, best score and saved run → **Home** automatically |
| 2 | **Home** | • **Resume** (only if an unfinished run exists)<br>• **New Game**<br>• **Shop**<br>• **How to Play**<br>• **Settings**<br>• **Exit** (Android only), last in the list<br>• Top left: **Missions**; top right: wallet coins<br>• Best score of Classic (one for all levels)<br>• Shop has a coin icon and Exit a door icon; no other menu button has one<br>• Dark background with pixel buildings, a traffic signal and passing cars along the bottom; the cars stop at red (`MenuStreet`, `MenuStreetArt`) | Resume → Game (continue saved run)<br>New Game → **Choose Mode**<br>Exit or system Back → **confirm dialog** ("Exit the game?" Yes / No); Yes closes the app |
| 2e | **Choose Mode** | Classic, Time Attack, Fuel Run, Rival Race, each with a short description and its own best | Tap a mode → Game (fresh run; saved run discarded)<br>Back → Home |
| 2d | **Missions** | Daily challenge and three missions, each with progress and reward | Back → Home |
| 2c | **Shop** | Wallet, and tabs **Cars**, **Colours**, **Scenes**. Each item shows a picture and its price, "In use" / "Tap to use", or On / Off for scenes. Too expensive: price greyed out | Tap a price → **confirm dialog** ("Buy X for N coins?"); a bought item is used at once<br>Tap an owned item → use it (scenes switch on or off)<br>Back → Home |
| 2a | **How to Play** | Short list with pictures of what is on the road, and **Guided run** (a new run that explains the controls again) | Guided run → Game<br>Back → Home |
| 2b | **Settings** | • Sound: On / Off (default On)<br>• Music: On / Off (default On, or Off for players who had the sound off); separate from Sound<br>• Vibration: On / Off (default On)<br>• Less flashing: On / Off (default Off): no crash glow, and the protected car fades instead of blinking<br>• Season: **Automatic** (default) / Summer / Winter / Autumn / Rainy<br>• Time: **Automatic** (default) / Morning / Evening / Night<br>• Distance Unit: Kilometers / Meters (default Meters) | Saved instantly. Back → Home |
| 3 | **Game** | Road, traffic, health & nitro bars, distance (chosen unit), pause button (two bars, top right), touch controls: ◀ and BRK bottom-left, NOS and ▶ bottom-right, 20dp apart. A button stays held until the finger lifts, even off the button; sliding from one arrow to the other changes direction. Status bar hidden (Android). The screen stays on while driving, not while paused | Pause button or app backgrounded → **Pause** (no idle auto-pause)<br>Run over (wrecked, time up, out of fuel, race won or lost) → short scene → **Game Over**<br>Run state saved continuously for Resume |
| 4 | **Pause** | • Resume<br>• Restart<br>• Home | Resume → Game<br>Restart → **confirm dialog** ("Restart? Current run will be lost." Yes / No) → new run<br>Home → Home (run kept → Resume shown) |
| 5 | **Game Over** | • Distance<br>• Time<br>• Near misses<br>• Coins earned, mission coins and total<br>• All-time best (+ "NEW BEST!" badge, or "ONLY x FROM YOUR BEST!" within 20%) | Title says how the run ended; the best is that of the mode played. Play Again → new run in the same mode<br>Shop → Shop<br>Home → Home (no Resume; saved run cleared) |

## 3. Resume rules

| Situation | Resume on Home? |
|---|---|
| Never played | No |
| Run in progress, app closed / backgrounded / Home from Pause | **Yes** |
| Run ended in Game Over | No |
| New Game started | Previous saved run discarded |

Saved run = full simulation state (player, traffic, packs, distance, stats, season/time progress). Resuming shows a 3-2-1 countdown, then continues (no pause dialog). Saved on every pause and every 5 s while driving (`AUTOSAVE_EVERY_S`, format in `data/SavedRunCodec.kt`); unreadable saves are ignored.

### Back button (Android)

| Screen | Back does |
|---|---|
| Home | Asks "Exit the game?" (Back again dismisses) |
| How to Play, Settings, Game Over | → Home |
| Shop | Dismisses the "Buy?" question, otherwise → Home |
| Game | Pause; Back again resumes |

## 4. Theme

| Area | Decision |
|---|---|
| Font | Pixel font, e.g. *Press Start 2P* (OFL), everywhere |
| Style | Retro 8-bit: blocky buttons, hard pixel borders, no rounded corners, limited palette |
| Game art | Pixel-art cars, road, scenery and weather |
| Sound | Chiptune-style beeps (synth tones, as in the web version) |
| Dialogs | Same pixel style (e.g. Restart confirmation) |

### Screen sizes

- Designed for phones from 360x720 dp; those are drawn as designed. Smaller phones shrink by up to 15% (`uiScale`), then the long part of a screen scrolls while its buttons stay visible.
- Tablets are enlarged up to 1.6x. Phones are portrait only; Android 16 lets tablets turn, and a run survives turning and folding.
- On low screens the car sits higher, just above the controls. Large system text is followed up to 1.2x.

## 5. Season & time (details in `Environment.kt`)

- **Visual only** — no effect on grip, speed, spawns or visibility.
- **Automatic (default):** about 65% of runs start on a summer day, the rest in any other random season and time of day (`SUMMER_DAY_CHANCE`), then changes **gradually during the run**.
- **Automatic pace:** time of day changes every 5 km (Morning → Evening → Night), season every 10 km (Summer → Rainy → Autumn → Winter), measured on the distance shown in the HUD; each fades in over the last 500 m; values in `EnvConfig` (`GameConfig.kt`).
- **Manual:** the chosen season/time is fixed for the whole run.
- **Looks:** night keeps the player's car bright; winter has snow along the road edges only; evening lights the roadside orange with long shadows, but the road and vehicles are only lightly tinted because a car's colour tells its speed.

## 6. Gameplay rules added on mobile (not in the web GAME_SPEC)

| Rule | Value (in `GameConfig.kt`) |
|---|---|
| A 3-2-1-GO! countdown starts every new run (the car already drives); traffic and obstacles start on GO. Resume has the same countdown, but everything stands still until GO | 3 s (`TRAFFIC_START_DELAY_S`, `RESUME_COUNTDOWN_S`) |
| After a crash the car blinks and is unhurt for 2 s, driving through what it hit; one vehicle never hits twice in a row | `INVULN_FRAMES`, `TrafficCar.ghost` |
| Crashes glow red at the screen edges only | `FLASH_*` |
| Coins: groups in the middle of an open lane every 80-200 m: 1 coin (70%), 3 (22%) or 5 (8%). They go into the wallet the moment they are earned. Spent in the shop | `COIN*`, `GameRepository.coins()` |
| Modes: Classic, Time Attack, Fuel Run, Rival Race. Same road, traffic, health, coins and missions; each keeps its own best. Restart, Play Again and Resume keep the mode. Only Classic has the guided first run | `GameMode`, `ModeConfig` |
| Time Attack: 45 s on the clock, which starts with the traffic. A checkpoint every 750 m adds 16 s, each one 1 s less, at least 8 s; a near miss adds 1 s instead of meters; a crash costs 3 s, besides health. Best = distance | `TimeAttackClock` |
| Fuel Run: a full tank lasts 40 s, half as long on NOS. Cans every 200-320 m refill 45% and get rarer with distance; a beep warns at 25%. A crash costs 10% fuel, besides health. Best = distance | `FuelTank` |
| Rival Race: first to 5 km against a computer driver, who avoids traffic and is a little faster when far behind, slower when far ahead. Bumping costs speed, not health. A near miss refills 20% NOS instead of adding meters. Winning pays 50 coins (100 on Hard). Best = fastest win | `Rival`, `GameEngine.updateRival` |
| Guided first run: on an empty road the player tries the arrows, BRK and NOS (each step ends once the button was held, or after 6 s), then the 3-2-1 countdown starts the traffic. Shown until finished once; not to players who already have a best distance | `GUIDE_*`, `DrivingGuide` |
| Music plays in the menus only, not during a run (Android; iOS has no sound yet) | `RetroTune`, `TunePlayer` |
| Hard pays double: every coin, near miss and new scene. Missions pay the same on every level | `Difficulty.coinMult` |
| Easy starts with less traffic and damage, which grow to Normal's by 4 km; only its lower top speed stays | `KINDNESS_FADES_M` |
| Shop: looks only, every car is the same size and speed. Scenes that are on come first in a new run, in random order, then the standard route; a saved run keeps its route | `ShopConfig`, `Shop.kt`, `Garage` |
| One best distance for all levels; a checkered line on the road marks it, with "YOUR BEST" and the distance centred above it, and passing it shows "NEW BEST!" | `BEST_LINE_H`, `GameViewModel.bestLineY` |
| Every new scene shows a banner and pays 5 coins | `SCENE_COINS`, `BANNER_S` |
| Missions: three at a time plus a daily challenge that changes at midnight. Paid the moment they are done; done ones stay ticked until the run is over, then new ones take their place. Every 4 done missions the next ones get harder and pay more (20, 35, 50 coins; daily 100). Also listed on Pause | `MissionConfig`, `RefreshMissions`, `AdvanceMissions` |
| Near miss: only a close cut counts, once per vehicle: swerve out from right behind it and pass, or cut in right in front of it after passing. Driving beside vehicles, early lane changes and vehicles that move away by themselves earn nothing. Pays +15 m and as many coins as the combo, which grows with each near miss within 8 s, up to x5; a crash ends it | `NM_*`, `COMBO_*` |
| Difficulty keeps rising with distance (half strength at 6 km, never quite full): up to +45% top speed, 2.2x weavers, 3 more vehicles at once. Obstacles don't increase | `RAMP_*` |
| Fatal crash: the result is recorded at once, then a 2 s scene (zoom, spinning wreck, fire, "WRECKED!"); a tap skips it after 0.5 s; Back or leaving the app goes to Game Over | `CRASH_SCENE_*` |
| Cars, taxis and weavers overtake slower trucks, buses and tractors via a free neighbouring lane (left first), never alongside the player | `OVERTAKE_LOOKAHEAD`, `OVERTAKE_CLEARANCE` |
| 3 crashes within 5 s move the car to the clearest lane, clear nearby traffic, 2 s invulnerability, "CLEAR LANE!" message | `CRASH_STREAK_COUNT`, `CRASH_STREAK_WINDOW_S`, `REPOSITION_*` |
| Speed by vehicle, slowest first: tractor 1-1.5, truck 1.8-2.8, bus 2-2.9, blue car 3-3.8, green 4-4.8, taxi 4.2-5.6, yellow 5-5.8, purple 6-7; orange weaver 5.5-8. All grow together with distance, up to 70% of the player's top speed, so the order holds and every type keeps appearing | `TrafficType`, `CarModel`, `TRAFFIC_GROWTH`, `TRAFFIC_MAX_SPEED_RATIO` |
| Vehicles keep a 70 px gap to the one ahead in their lane (slowing down, then speeding up again when it's clear) and spawn at least 150 px apart along the road, 220 px in the same lane | `FOLLOW_GAP`, `SPAWN_GAP_*` |
| Trucks and buses come one at a time: at least 2 other vehicles between them, and none within 500 px of another in any lane | `TRUCK_MIN_VEHICLES_BETWEEN`, `TRUCK_SPACING` |
| Cones, barrels and barriers stand on the lane dividers, one every 150-300 m on a random divider with an open lane on both sides (none during the countdown). Hitting one is a crash: 12, 18 or 24 health (times the difficulty's damage) and half the speed. They are wide enough to leave no safe gap beside the traffic; vehicles don't change lanes into them | `ObstacleType`, `OBSTACLE_*` |
| One tractor at a time. Tractors keep to the left or right road edge, merge in at a lane closure and return to the edge after it; amber blinking light | `TRACTOR_EDGE_GAP` |
| Scene changes every 3.5 km: City → Village → Jungle → Bridge → Hills, then repeats | `ZoneConfig.ZONE_M` |
| Lane closures come in every scene: the first at 1.3 km, then every 1.75 km, each 350 m long, closing the right and left lane in turn; the warning names the lane that ends | `ZoneConfig.FIRST_NARROW_M`, `NARROW_*` |
| Car always drives forward unless braking; holding NOS also accelerates | — |
| Normal max speed 17 (web spec: 25); per difficulty in `Difficulty.kt` | — |
