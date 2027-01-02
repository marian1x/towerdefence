# Roadmap & status

[Handover pentru lansare](HANDOVER.md) — stadiul buildului, verificări și priorități.

Living plan for Ages of Siege. Update the status column whenever something ships so work can continue on another day.
Approved by the user on 2026-11-28 (see "Decisions" below). The Raspberry Pi game server is the next multiplayer milestone on the way to **Evolution mode**.

## Decisions (2026-11-28)
- **Campaign stars:** ★★★ = no raider reached the Keep, ★★ = up to the level's leak limit, ★ = won with more leaks.
  The next level unlocks after a win with at least one star; chapter 2 needs 12★, chapter 3 needs 27★.
- **Economy in levels:** gold only, from kills, wave rewards and calling waves early. There are no production buildings.
  Tower prices in levels are the realm price converted to gold (gold + wood + stone).
- **Maps:** a mix of road levels (raiders stay on the road) and open-field levels (mazing with walls).
- **No hero unit.**
- **Scope:** all five steps below.
- **Server:** the friends' Raspberry Pi 5 (reached via Tailscale, `server/`) also stores the leaderboards.

## Step status
| Step | Content | Status |
|---|---|---|
| 1 Campaign core | `LevelDef`/`MapSpec` maps (`core/Levels.kt`), win/lose, stars, gold-only economy, 18 levels in 3 chapters, `PlayerProfile` progress (`core/Profile.kt`), level-select map, briefing, results | ✅ |
| 2 Juice + audio | Kenney CC0 SFX + synthesized sounds, procedural music with battle drums, vibration, tower rise animation, upgrade rings, projectile trails, coins flying to the HUD, hit-stop and slow motion, burning Keep, opening camera flight, per-chapter lighting/fog/weather, star-stamp results | ✅ |
| 3 Depth | Targeting priority (First/Strongest/Fastest/Closest), new raiders (Shieldbearer, War Shaman, Sky Raider, Battering Ram), War Banner support tower, Shatter combo (fire on chilled raiders), Tar Pit + Militia abilities, Warlord boss (enrage, summons, smashes walls), illustrated campaign map on the 3D realm | ✅ |
| 4 Meta | Glory from stars/achievements/quests, War Council perks, Heroic/Iron modes, Endless mode, 14 achievements, 3 daily quests, gilded trims for veteran tower types | ✅ |
| 5 Competitive | Daily Challenge (same seeded level and modifiers for everyone), friends leaderboards on the Pi (`server/scores.mjs`, `AOS1 SCORES <lobby key>`), Race mode (same level on two phones, kills earn raider squads sent to the opponent) | ✅ Deployed to the Pi on 2026-11-28 and checked from the app. Race still needs a two-phone test |

### Deploying the server (Pi 5, `pi5@192.168.50.101`, SSH key login, passwordless sudo)
There is no git checkout on the Pi: the files are copied over.
1. `scp server/*.mjs server/install-pi.sh server/ages-of-siege-relay.service pi5@192.168.50.101:ages-of-siege-server/`
2. On the Pi: `cd ~/ages-of-siege-server && sed -i 's/\r$//' *.sh *.service *.mjs && node --test relay.test.mjs && sudo sh install-pi.sh`

`install-pi.sh` installs the files into `/opt/ages-of-siege`, keeps the keys in `/etc/ages-of-siege/relay.env`, and stores
scores in `/var/lib/ages-of-siege/scores.json`. For a live check, run
`node selftest.mjs <lobby key>` on the Pi. It writes a `selftest-0` board, so delete `scores.json` afterwards if needed.
The backup of the pre-leaderboard install is in `~/ages-of-siege-backup-20261128` on the Pi.
Public endpoint: Tailscale Funnel `ages-of-siege-pi5.tail20b2a.ts.net:443` → `127.0.0.1:47822`.
The game itself needs no key there (`AOS1 PLAY`, at most 150 connections); hosting, the friends' lobby and the leaderboards still do.
nginx has to take port 443 before Tailscale does: `/etc/systemd/system/tailscaled.service.d/10-after-nginx.conf` sees to it at
boot. Use `systemctl reload nginx`, not `restart`, while Tailscale runs.

### Known gaps / next polish
- The Kenney ground model has the realm's dirt entrances baked in. Campaign maps with other gates show leftover dirt
  patches. Rebuild `ground.glb` without them (tools/blender/build_assets.py) and draw entrances procedurally instead.
- Balance: `LevelsTest.aSimpleBotCanBeatTheFirstLevels` prints a report. A non-mazing bot wins 11/18 levels and loses
  the boss and multi-gate open fields. Tune with real play feedback.
- Leaderboards accept scores as reported (friends only). Later: send the command log and re-simulate on the server
  (the simulation is deterministic) to verify scores.
- Race mode: test on two phones; consider sending mixed squads and a "first to finish" bonus.
- Snow/marsh ground tint (today only lighting, fog and weather change per chapter).
- More levels and chapters (Gunpowder era levels once eras exist).

## Raspberry Pi game server

- **M2 · Party Co-op:** the Kotlin game server (`gameserver/`) runs behind the Node relay (`AOS1 GAME`) on the Pi.
  Open **Play with a friend → Party 2–4**, create a party, and share the four-character code. Players defend one
  campaign map and have separate gold. For two players the server pauses on disconnect. With three or four,
  the connected players can keep fighting, and a returning player replays the server's turn log.
  A Pixel 7 Pro and the Pi bot completed a live test covering tower placement, pause, rejoin and team results.
- Build the server distribution and test it with `./gradlew :core:test :gameserver:test :gameserver:installDist`.
  The installer is `server/install-game-pi.sh`. The game service listens on loopback port 47823.
- **M1 · Realm matches:** choose **Realm FFA** (2–4 players) or **Realm 2v2** (four players) in the Party lobby.
  The Pi runs the shared map and marches. The phone runs its own tower-defense base during play. Two-player matches
  pause on disconnect. With three or four, the Pi resolves attacks on offline players using their last reported defense.
  A teammate can receive supplies and reinforcements. Players can rejoin with their base during the same app session.
- **M3 · Verified scores and polish:** verify scores by replaying the command log on the server.

## 3-Pillar Product Vision — "Something for Every Player"
Ages of Siege aims to serve all playstyles — from a 5-minute offline tram ride to a multi-month competitive online season:

### Pillar 1 — Quick Play & Mini-Games (100% Offline, Bite-Sized Time-Killers)
Designed for commutes (train/tram), flights (no internet), or relaxing 1–3 minute breaks:
- **Campaign Battles** (5–10 min tactical TD levels across biomes & chapters)
- **Daily Challenge & Endless Mode**

### Pillar 2 — Offline Evolution Mode (vs AI, Pauses When Closed)
Full multi-era empire & city evolution against smart AI lords and NPC realms, **100% playable offline**:
- **Zero FOMO:** Time completely **pauses while the app is closed** — nothing decays or gets raided overnight. Ideal for advancing little by little on a flight or commute.
- Same multi-city expansion, 5-era visual & tech evolution (Medieval → Cyberpunk), and Endgame Wonder victory as Online mode, balanced for solo play with adjustable pace.

### Pillar 3 — Online Evolution Mode (Travian-Style Persistent Seasons)
Long-term competitive multiplayer mode combining **Travian-style persistent world strategy** with **Ages of Siege's 3D Tower Defense**:
- **Season Structure (multi-month):** Persistent online servers running from **Server Start** to **Endgame Victory** over weeks/months. Slow, rewarding progression where players accumulate resources continuously (server-authoritative timers).
- **Multi-City Empire:** Start with a humble medieval fortress and expand into **multiple cities/outposts** across the shared world map, upgrading resource fields (wood, stone, iron, food/energy), warehouses, research, and defenses.
- **Historical → Futuristic Eras (Slow Multi-Month Evolution):**
  - **Medieval Age** (stone keep, archers, ballistas, catapults, swordsmen, knights)
  - **Gunpowder Age** (star forts, muskets, cannons, mortars, dragoons)
  - **Industrial Age** (steel bunkers, Gatling guns, artillery, armored trains/tanks)
  - **Modern Age** (reinforced bases, SAM batteries, radar, mechanized infantry)
  - **Cyberpunk / Future Age** (neon megacity citadel, plasma/laser turrets, missile silos, drone swarms & cyber troops)
  - Every era transforms the 3D visual look of the city, towers (keeping veterancy), and armies.
- **Competitive PvP & PvE Conquest:** Train armies across cities and march in real time to **raid or conquer NPC cities and other online players' cities**. Defenders fight off incoming assaults via the 3D Tower Defense base layout (live or via saved defensive layouts when offline), with alliances, trade, and seasonal leaderboards.
- **Endgame Climax — The Orbital Ark (Locked Decision, 2026-12-01):** Instead of destructive weapons, the ultimate win condition is constructing and defending a monumental 5-stage **Orbital Ark** megastructure in the Cyberpunk Age (`Orbital Launchpad` → `Quantum Core & Hull` → `Biosphere Megadome` → `Hyperdrive Array` → `Ignition & Galaxy Launch`). Completing Stage 5 launches the Ark to a **new Galaxy**, crowning the Season Winner and beginning the next Season with fresh galactic challenges (new season themes & mechanics can be defined over the following months while the current server runs).
- **Technical Foundation:** Built on the deterministic `:core` simulation + authoritative Kotlin `:gameserver` (first tested on Pi, later scaled to cloud).

### Evolution Mode & Engineering Implementation Plan
| Phase | Content | Status |
|---|---|---|
| **Fix Pass (build-17)** | Fix `build-16` 3D map glitches (revert 2-cascade shadow seams, clean single-tile gate approaches without interior overlap, flat non-z-fighting build grid & raised ground overlays, stable 4-slot dynamic point lights); compact Battle HUD (`WaveBanner`, `BuildBar`, `AbilityBar`, `SelectionPanel`, collapsible placement bar while confirming a tile, subtler path lines) | ✅ |
| **Evo Phase 1 — Multi-Era Core, Offline Evolution & Orbital Ark** | `core/Evolution.kt` (`Era`: Medieval → Gunpowder → Industrial → Modern → Cyberpunk, era damage/range/troop/production multipliers, era-themed tower & troop names, 5-stage `OrbitalArkStage`, Galaxy Prestige loop, frontier outpost tribute); Offline Evolution vs AI (pauses completely when app closes) wired into `Campaign`, `BaseGame`, `GameController`, `EvolutionDialog`, `WorldMap`, `ArmyPanel` & era-reactive 3D lighting/biome atmospheres + `EvolutionTest` | ✅ |
| **Fix Pass & Evo Phase 2 (build-18)** | Fix `build-17` Volley map-freeze bug (always-in-frustum `anchorPointLight` + `prewarmMaterials()` in `Renderer3D.kt` eliminating 2–3s mid-battle `VARIANT_DYNAMIC_LIGHTING` shader stalls -> 0 skipped frames; guard `volleyEntity`/`tarEntities` with `volleyShown`/`tarShown`); Multi-City Expansion (`Colony` & `ColonyFocus` Resource/Military/Research up to Lv.5, Era-scaled city cap 1→5, 3D Colonies on `RealmView`, founding/upgrading in `WorldMap` & `EvolutionDialog`); distinct 3D Era architecture details (`TowerArt.eraDetail`) & visible 3D **Orbital Ark** megastructure (`TowerArt.orbitalArkBody`/`orbitalArkGlow`) rising Stages 0→5 behind the Keep + `EvolutionTest`; independent review handoff in `docs/CLAUDE_HANDOFF.md` | ✅ |
| **Audit Pass 1 — Economy Rebalance & Rival Scaling (build-19)** | Fix per-second vs per-minute unit mismatch on colonies & outposts (`Campaign.step`), switch empire income bonuses from multiplicative snowball to additive (`EvolutionState.totalIncomeMult`), exponential colony founding/upgrade costs, Rival AI era rubber-banding on player Era advance, and automated economy balance test in `EvolutionTest` | ✅ |
| **Audit Pass 2 — 60fps Mid-Range Performance (build-19)** | Filament `dynamicResolutionOptions`, stop redundant MSAA 4x + FXAA (High = MSAA 2x only, Low = FXAA only), disable shadows on particles & keep pooled particles/shockwaves permanently attached to `Scene` (scale-0 hide instead of add/remove churn in `Fx.kt`), eliminate per-frame array allocations in `Renderer3D` (`eye`/`basis`/`screenRay`/`screenToGround`) | ✅ |
| **Audit Pass 3 — Era 3D Projectiles, VFX & Enemies (build-19)** | Era-specific 3D projectiles & glowing trails (arrows → cannonballs/musket balls → shells → guided rockets → neon lasers/plasma), era-tinted raiders & drones in Evolution Mode, Cyberpunk night-neon atmosphere polish, and Era-advance camera/FX celebration | ✅ |
| **Audit Pass 4 — Incremental `GameController` Refactor (build-19)** | Extract focused subsystems (`LightingController`, `CameraController`) out of `GameController.kt` (~3,100 lines) to reduce complexity without breaking gameplay | ✅ |
| **Evo Phase 3 — Time-Killer Offline Mini-Games** | Three Filament games with chain blasts, swipe streaks, boost cores, pause/resume, Fever, ruleset-scoped local bests and one Glory on the first scored finish each UTC day | 🟡 Implemented, playtest balancing pending |
| **Campaign stories and Royal Armory** | A victory chapter after each mission with a lead into the next. Campaign stars fund skins and capped Offline Evolution upgrades for towers, troops and the Keep. | 🟡 Implemented, playtest pending |
| **Offline Evolution rival strategy** | The rival earns research independently, sends scouting parties, claims camps, builds forward bases and marches from them to raid. The Keep manages local upgrades, eras and the Ark. | 🟡 Implemented, balance playtest pending |
| **Offline Evolution setup** | The player picks 1 to 5 AI lords, the difficulty and one of five paces (about 1, 3, 6, 20 or 70 hours of play; time only runs while playing). Every lord has a capital and a temper, and lords fight each other. Long games build each age and Ark stage in great works, and raiders grow more slowly (`RealmPace`, `RivalStrategy`, `OfflineSetupTest`). | Implemented, balance playtest pending |
| **The last age and the end of a season** | Cyberpunk is a bright megacity now: own buildings, card icons, skyline, flying cars and ground (`engine/CyberArt.kt`). The Ark launch is a 27-second show with countdown, lift-off, space and jump, followed by a chronicle about the player, the rival and the best tower (`game/ArkLaunch.kt`, `core/SeasonStory.kt`). It can be watched again from the Keep. | ✅ Checked on an emulator |
| **Evo Phase 4 — Online Evolution Persistent Server** | See "Online City" below. The first workshop alpha (one capped income and one timer) is replaced by it. | 🟡 In progress |

### Online City — plan agreed 2026-12-30
| Step | Content | Status |
|---|---|---|
| 1 Online base | One city per player, kept on the server (`gameserver/WorldStore.kt`: sealed journal and snapshots, orders are never carried out twice). Shared rules in `core/OnlineCity.kt`: income per hour while away, two builders, build times from a minute to three days, storage by Keep level. Raids are played on the phone and fought again on the server from the command log before anything is paid. | ✅ Checked on an emulator against a local server |
| 2a Several worlds and the keeper's page | Worlds with own rules and start dates, a list in the app, a head start for late joiners (`core/OnlineWorld.kt`, `gameserver/WorldService.kt`). A page for the server's keeper with statistics, players, letters, gifts, penalties, bans, leaderboards and a log whose city changes can be taken back (`gameserver/AdminServer.kt`, `resources/admin/`). A season ends with the Ark launch from the winner's city and stories about the best three | ✅ Checked on an emulator against a local server |
| 2b Raids between players | A ruler attacks the city as it stands on the server: gates, soldiers and free levies, smoke against towers; half of the Keep is a victory. The phone sends every move and the server fights the same battle again before anything is paid (`core/Siege.kt`). 7-day shield for newcomers, 12 hours after a defeat, strength limits, one revenge per attack, a chronicle. The small chance to steal an unused jewel comes with step 3 | ✅ Checked on an emulator against a local server |
| 2c AI rulers and an open door | The keeper adds rulers played by the server until enough people play (`gameserver/AiRuler.kt`): number, level, head start, whether they attack and whether one leaves for every real player. They follow the same rules, are marked "AI" and can't win a season while a real player takes part. The app knows the address of the server (`BuildConfig.GAME_SERVER`), so Online City lists the servers without a lobby code | ✅ Checked on an emulator against a local server |
| 3 Jewels | Six types, very rare drops to collect from the map; improve armour, towers, buildings and the Keep. A failed upgrade costs the jewel, never the item | Next |
| 4 Keep prestige | Skins from coins and events, archers and cannons on the Keep towers, crafted from artifacts | Planned |
| 5 Player market | Own price, counter-offers, item + coins swaps, small fee, waiting time for new accounts | Planned |
| 6 Season pace | About 4 months to the last age and 5–6 to finish the Ark; weekly events | Planned |

Items are only found, won or traded for now. No paid random chests, energy timers or penalties for missed days.
Offline Evolution stays separate and faster; its difficulty decides how cleverly the rival plays.

The server hosts worlds only when `AOS_WORLD_ID` is set (`server/ages-of-siege-game.service`); it names the first one.
More worlds are made on the keeper's page. Each lives in `world-<id>` in the service's state folder, archived ones in
`archive/`. Raise `CityRules.VERSION` whenever a rule changes: phones with other rules are asked to update instead of
being corrected, so the app and the Pi are updated together. Until the online eras and the Ark exist (step 6), the keeper ends a season by hand.

#### The keeper's page
https://salavat.home.ro/towerdefense/ → nginx → `127.0.0.1:47824` (part of the game server, `AOS_ADMIN_PORT`).
- The first password is random: `sudo cat /var/lib/private/ages-of-siege-game/admin-password.txt`. Change it on the page
  under Account; the file disappears then. Forgotten: delete `admin.json` there and restart the game service.
- `server/install-admin-nginx.sh <site file>` adds the page to the site and puts everything back if nginx refuses it.
- The relay lets the page manage the leaderboards with `AOS_ADMIN_KEY` (`/etc/ages-of-siege/admin.env`, made by `install-pi.sh`).

## Commercial polish & visual overhaul (approved 2026-12-01)
Goal: elevate UI, 3D graphics/VFX, and gameplay depth to Google Play commercial quality before starting Evolution Mode.
Etapa 4 (Play Store packaging & monetization) is intentionally deferred until development and testing via GitHub releases are finished.

### Etapa 1 — UI Redesign & Medieval Design System
| Task | Details | Status |
|---|---|---|
| 1.1 Design System & Icons | `ui/UiTheme.kt`: warm medieval palette, beveled panels, gold/bronze trims, tactile 3D press buttons, crisp vector icons (`GameIcon`) replacing raw Unicode/emojis (`🔒`, `🏆`, `★`, `⚔`, etc.) | ✅ |
| 1.2 Main Menu Overhaul | Styled title emblem/crest, clean visual hierarchy (big primary Campaign CTA, secondary action dock, remove "Prototype" footer clutter, better scrim framing the live 3D Keep) | ✅ |
| 1.3 Battle HUD & Selection Panel | Polished resource chips, wave banner, build cards, ability buttons; `SelectionPanel` with live upgrade stat preview (`DMG 12 → 18`, `RNG 3.3 → 3.6`, next-level range ring); off-screen/gate spawn indicators & status badges on enemy health bars | ✅ |
| 1.4 Campaign Map & Dialogs | Styled `GameDialog`, `BriefingDialog`, `ResultsDialog`, `PerksDialog`, `QuestsDialog`, `DailyDialog`, `CampaignMapScreen` banners & chapter progress badges | ✅ |

### Etapa 2 — 3D Graphics, Biomes & VFX Upgrade
| Task | Details | Status |
|---|---|---|
| 2.1 Live Build Preview & Path Preview | Tap-to-preview / two-tap or drag build placement with 3D ghost + green/red validity + live range ring, plus animated enemy path preview from active gates to the Keep (crucial for mazing) | ✅ |
| 2.2 PBR Materials & Water | Separate Filament materials for metallic/gold trim, glossy frost crystal, emissive fire/glow; upgraded `waterMaterial` with shoreline foam, depth tint & Fresnel shimmer | ✅ |
| 2.3 Biome Terrain & Clean Ground | Remove baked dirt entrances from `ground.glb` (or procedural clean ground/tint); biome-tinted terrain & foliage per chapter (snowy Frostpeak, golden Autumn, marshy green, volcanic Ashen Marches) | ✅ |
| 2.4 Unified 3D Tower Art & Rich VFX | Upgrade procedural towers (`frost`, `brazier`, `repeater`, `banner`) & icons for visual cohesion with Kenney GLBs; shockwave impact rings, War Banner aura ring, Shaman heal ring, chilled/burning visual feedback on raiders | ✅ |

### Etapa 2.5 — Advanced Visual Polish, Menus & 3D Asset Pipeline
| Task | Details | Status |
|---|---|---|
| 2.5.1 Dynamic Point Lights, Biome Water & Shadows | Pooled Filament `POINT` lights on Braziers, Frost Spires, burning Keep & explosions; biome-tinted water/lava/marsh shader; 2-cascade stable sun shadows; procedural micro-noise on `litMaterial`; ground shadow under flying raiders | ✅ |
| 2.5.2 Blender Clean Ground & 3D Enemy Portraits | Rebuild `ground.glb` without baked dirt entrances + procedural biome gate entrances; render 3D enemy portraits (`ic_enemy_*.png`) for Bestiary & Briefings | ✅ |
| 2.5.3 Ornate UI, Wave Banner, Map Badges & MVP | Ornate corner rivets/filigree on `Panel`; cinematic animated Wave Start / Boss announcement banner; floating 3D upgrade/specialize crown badges above towers; BuildCard live stat strip; MVP Tower + 3-star sparks in `ResultsDialog` | ✅ |
| 2.5.4 Menu Overhaul & Smooth Transitions | Campaign preview with a raider portrait, clearer home shortcuts, compact Realm resources and map key, and fixed briefing actions | ✅ |
| 2.5.5 Realm terrain & fog | Soft drifting clouds driven by an exploration mask, with animated reveals and blended coastal, forest and mountain colors | ✅ |

### Etapa 2.6 — Living Battlefield (approved 2026-12-05, pushed per package)
| Task | Details | Status |
|---|---|---|
| 2.6.8 Even light | Sun and sky light turn with the camera, so no building has a dark side; no cast shadows, soft contact shade under buildings and units instead (`Renderer3D.turnLight`, `GroundMarks.footprint`) | ✅ |
| 2.6.1 Living battlefield | `engine/TerrainArt.kt`: transparent ground detail shader (patches, dry spots, worn road edges, flower/leaf/ember speckles), one merged mesh of wind-swept grass tufts, flowers, reeds and fallen leaves (`foliage` material), pebbles, snowdrifts, glowing embers and glossy cracked ice per chapter. Low quality halves the density | ✅ build-24 |
| 2.6.2 Readable units | `game/GroundMarks.kt`: soft contact shadows under raiders and soldiers (`decal` material), white hit flash, marching dust (snow on frozen maps), fading scorch marks after explosions and volleys; rippling banners at the Keep (`cloth` material) | ✅ build-25 |
| 2.6.4 Painted mainland | Battles drop the island: `engine/PaintedGround.kt` paints the whole floor in one shader (grass sweeps and clumps, organic dirt roads from a blurred road mask with dark rims, lighter centers and pebbles, wet mud around ponds, a trodden Keep courtyard, darker forest floor, cloud shadows, glowing road rims in the Ashen Marches). Roads leave every gate and run off the map. `TerrainArt.forest` frames the field with stylized forest per chapter (round canopies, autumn colors, snowy pines, burnt trees) and props at its edge (haystacks, log piles, barrels, rocks). Offline Evolution keeps its island | ✅ |
| 2.6.5 Cartoon outlines | Inverted-hull outlines: every GLB gets a welded, outward-oriented dark shell in the Blender pipeline (`common.add_outline`, material `Outline`, never tinted); procedural trees, rocks and fences get one via `MeshBuilder.outlineInto` + the unlit `ink` material (color per chapter). In-field obstacles are drawn in the forest's style (`TerrainArt.fieldObstacle`), ponds are painted with round shores, foam, ripples, ice or lava (`PaintedGround`), split-rail fences and a signpost line the roads leaving the gates (`TerrainArt.roadside`) | ✅ |
| 2.6.3 Atmosphere | Clearer chapter color grading (vibrance, contrast, less fog), cloud shadows drifting over the field (terrain shader), gull flocks crossing the sky with moving shadows (`game/Birds.kt`) | ✅ |
| 2.6.6 Professional art pass | All towers, buildings, the Keep and every character are rebuilt as original low-poly models with bevels, vertex colours and baked shading (`tools/blender/kit.py`, `stronghold.py`, `figures.py`); blue-and-gold defenders against green-skinned raiders. The ground uses a hand-painted texture with distance-field roads and ponds (`tools/art/ground_texture.py`, `PaintedGround`), and leafy trees, rocks and undergrowth come from `engine/Scenery.kt`. Neutral tone mapping replaces the old grading. The Evolution base moves from its island to the same mainland, coloured per era. Replaces the outlines of 2.6.5 | ✅ |
| 2.6.7 Interface and framed battlefields | New interface kit in `ui/UiTheme.kt` (ink outlines, glossy raised buttons and cards, outlined lettering, resource pills), used by every menu and the battle HUD; outlined health bars and damage numbers. Cliffs, lakes (ice, lava), tusks and crystals frame the battlefields (`engine/Scenery.kt`, `PaintedGround`), with new colours for the autumn, frozen and ashen lands. The campaign map is smooth painted land instead of facets (`game/RealmView.kt`) | ✅ |
| 2.6.9 Natural look | Buildings are laid stone by stone, slate by slate and board by board, with shutters, ivy, barrels and weathering (`tools/blender/kit.py`, `stronghold.py`). Troops and raiders keep their shape and weight but get real faces, hands, boots and folded cloth. The realm has craggy snow-topped peaks, layered pines, leafy trees, goblin tents, supply wagons and overgrown ruins (`game/RealmView.kt`) | ✅ |
| 2.6.10 Transitions | Castle gates or clouds cover every change of scene and open only when the new one is really drawn (`ui/SceneTransitions.kt`); dialogs, menus and notices animate in and out; a loading screen instead of a black start | ✅ |
| 2.6.11 Online world map | Every world has a map of provinces with 16 cities each, camps and ruins (`core/RealmMap.kt`, `ui/OnlineMapUi.kt`). Armies really march between places and everybody sees them on the road; the defender is warned. Camps and ruins are as strong as their level and fill again after a while. The admin page shows armies on the road and camps, and sets march speed and camp loot | ✅ |
| 2.6.12 Live sieges | Everybody can watch a siege while it is fought, from the map or, if it is their own city, from the alarm (`core/SiegeWatch.kt`). The attacker's phone tells its moves once a second and every watcher's phone fights the same battle from them. AI rulers now fight at the real pace and look at the walls for 40 seconds first. The admin page counts watched sieges and can switch watching off | ✅ |
| 2.6.13 Alliances and chat | Online rulers found alliances (a name, a short tag, a motto, open or on request), with a leader, officers and members; allies never attack each other, see each other in green on the map and hear at once when one of them is attacked; AI rulers join when they are invited. Chat for everybody, for the alliance and in private, with a promise to be kind, a word filter, blocking and reports. Admin page: reports, the latest lines, own words, silence a player, speak as the server, rename or dissolve an alliance, chat and alliance size per world | ✅ |
| 2.6.14 Great beasts | A Troll King, a Stone Colossus or an Elder Dragon settles in every province of an online world, too strong for one army (150, 400 or 1000 points of life, one army takes at most 100). The first blow makes it rage for 15 minutes; all blows in that time add up, and if it falls everybody who struck it gets a share of the hoard (`core/Boss.kt`, `gameserver/Lairs.kt`). Armies wait at the lair for their allies, "Call your allies" writes to the alliance chat, and allied AI rulers march along. Admin page: life and blows of every beast, send one, take one away, and how often they come | ✅ |
| 2.6.15 Soldiers of every age, steady markers, easier picking | Each later age has its own soldiers, marksmen and heavy troops, from musketeers to landships, battle tanks and hover craft, in the base, on towers, in sieges and on the map (`tools/blender/ages.py`). Life bars, badges, paths and gates belong to the 3D picture and can no longer drift when the camera moves (`engine/MarkerLayer.kt`, `ui/BattleMarkers.kt`). A tap takes the building whose middle is closest to the finger, a second tap the one behind it, and the panel shows the neighbours to choose from. No more coloured lights at the edge of the screen when the phone is busy | ✅ |
| 2.6.16 A city of its own for every age | Keep (three sizes), towers, weapons, walls, houses and workshops are modelled for each later age: brick and bronze for gunpowder, steel, chimneys and glass domes for the industrial age, concrete, radar and missiles for the modern one, skyscrapers, neon signs, landing pads and sky cars for the last one (`tools/blender/era_*.py`). The cyberpunk city stands between lit towers on a paved plaza with streets and light channels (`engine/Skyscrapers.kt`, `engine/PaintedGround.kt`). Townspeople dress for their age; build and troop pictures show the real models (`assets/icons`) | ✅ |
| 2.6.17 A living world map | The realm grows from its seed into a real land: a winding coast with islands, rivers, roads and bridges, snow in the north, a desert, a swamp, autumn woods, fields, villages and windmills (`game/RealmLand.kt`, `game/RealmScenery.kt`). Every ruler has coloured borders and a town that grows with the Keep and wears its age (`engine/RealmGround.kt`). Wagons, ships, birds and cloud shadows move over it (`game/RealmLife.kt`). Name plates with a level badge never cover each other, and the side panel is a small card that opens only when something is chosen (`ui/MapPlates.kt`) | ✅ |
| 2.6.18 A clear screen and heavy battles | The build bar folds away behind one button, the city status is a row of small chips and everything else sits in one row of tiles, so most of the screen belongs to the city (`ui/GameScreen.kt`, `ui/CityUi.kt`). The meadow is calmer, raiders stand on a red shadow and the own soldiers on a blue one (`engine/PaintedGround.kt`, `game/GroundMarks.kt`). Smoke, dust and fire are soft clouds that face the camera; explosions have a flash, fire balls, rubble that bounces, smoke trails and a wall of dust, and throw those who stand in them; guns of the later ages flash and smoke (`game/Fx.kt`, `vapor` in `engine/Renderer3D.kt`). Smashed walls fall over, and the Keep of a lost battle or a beaten ruler blows up and sinks into its rubble before the results are shown | ✅ |
| 2.6.19 Jewels that are burned | A jewel is no longer only kept (`core/Burning.kt`). Burned, it blesses the whole city for hours (towers, march speed, soldiers, income or the Keep, by its colour), loads the Keep with charges, fuels the Ark or lures a great beast to the lair of the province. The weapons of the Keep use one charge in every battle; three charges call knights, or raise the fallen walls and mend the Keep in the middle of a raid. Three small jewels always fuse into the same great one, which counts as four and never fails; a Diamond counts as fourteen. The five stages of the Ark burn 26 jewels. Raiders drop twice as many as before. Hours, charges and fuel are rules of each world on the admin page, with statistics of everything burned. `CityRules.VERSION` is 8: app and server must be updated together | ✅ |
| 2.6.20 The Goblin King | New launcher icon: a goblin that has just stolen the crown, sculpted for the icon only. The start screen shows the same goblin and a different funny line at every start (`ui/StartQuotes.kt`), for at least two seconds so that it can be read | ✅ |
| 2.6.21 No more freezes | The shaders are compiled when the app is built, not on the phone at every start (`engine/Shaders.kt`, `tools/shaders.py`); the game is put together in steps with the start screen moving, graphics programs are prepared in the background and used for the first time one after the other, saves are written on a thread of their own, and closing the app no longer ends in a crash | ✅ |

### Etapa 3 — Gameplay Polish & Retention
| Task | Details | Status |
|---|---|---|
| 3.1 Interactive FTUE Tutorial | Guided interactive onboarding on Level 1-1 (highlight build card → tile → build Archer → call wave → Volley → upgrade), skippable and saved in `PlayerProfile` (`tutorialDone`) | ✅ |
| 3.2 Distinct Tower Specializations | Upgraded `TowerSpecialization` in `:core` with per-tower `SpecProfile` branches (18 doctrines: Bodkin Arrows / Twin Volley / Siege Bolt / Greek Pot / Brittle Ice / Blizzard / Permafrost / Greek Fire / Inferno / Wildfire / Armor Shredder / Twin Crank, etc.) + unit tests | ✅ |
| 3.3 Quick Bestiary / Enemy Info | Tappable enemy chips in wave preview (`WaveBanner`), tappable raider rows in `BriefingDialog`, and `FOES` button on Campaign Map opening `BestiaryDialog` with stats, armor/trait badges & recommended counters | ✅ |
| 3.4 Solo Campaign tuning | Closer wave spacing, overlapping flank groups, tighter late-chapter income and stronger bosses. The tutorial, Daily, Race and Co-op keep their rules | ✅ |
| 3.5 Endless Spoils of War | Every 5 cleared Endless waves (solo), pick 1 of 3 seeded boons for the rest of the run: tower damage/speed/range, plunder, taxes, treasury, war chest, masons, Keep health, ability cooldowns. The countdown waits for the choice; boons show under the wave banner and on the results screen (`core/Spoils.kt`, `ui/SpoilsUi.kt`, `SpoilsTest`) | 🟡 Implemented and checked on the emulator, balance playtest pending |
| 3.6 Weekly Gauntlet | Endless run with the same level, one rule and the same battle seed for everyone from Monday to Sunday (UTC), so the waves, Treasure Wagons and Spoils offers match. No perks. Best score per week in the profile, board `weekly-<week>` on the Pi. Opened from the Daily & Weekly dialog (`WeeklyGauntlet` in `core/Levels.kt`) | 🟡 Implemented, friends test pending |
| 3.7 Undo a build | A tower or wall built during the break between waves sells for its full price until the wave starts (3 s during a wave). The sell button reads UNDO; an undo does not count toward “build towers” quests | 🟡 Implemented |
| 3.8 Treasure Wagon | From wave 3 of a level, 30% of non-boss, non-final waves bring a fast wagon of stolen gold (seeded per battle and wave). It never hurts the Keep and does not count as a leak; it slips away at the Keep unless destroyed (32 base bounty) | 🟡 Implemented, balance playtest pending |
| 3.9 Multi-kill announcer | 3+ kills within one second of battle time shout TRIPLE / QUAD / PENTA KILL, RAMPAGE, MASSACRE, UNSTOPPABLE with sound and haptics; the best multi-kill appears on the results screen | 🟡 Implemented |
| 3.10 Scene and campaign animations | Castle gates close over the screen with the battle name while the scene changes (battle start, retry, continue, back to the map, menu to campaign). After a win the campaign map stamps the new stars, draws the road to the newly opened battle, drops its banner in, glides the camera there and announces a new chapter, then opens the next briefing (`ui/SceneTransitions.kt`, `CampaignMapScreen`) | 🟡 Implemented |
| 3.11 Campaign cards | Every first win opens a card for good, also for levels won earlier. New weapons: Spike Trap (lies on the road, ignores armor), Storm Obelisk (chain lightning), Bombard, Dragon Tower (one per battle). New skills: Frost Nova, Meteor, Rally Horn. Troops: Swordsmen, Bowmen, Knights and Pikemen fight as squads posted on the road, replaced when they fall, moved for free and trained with gold. The map and the briefing show the next reward and a reveal plays on the map. Daily, Weekly, Race and Co-op keep equal gear (`core/Cards.kt`, `game/ArsenalFx.kt`, `ui/CardsUi.kt`, `ui/SquadUi.kt`, `CardsTest`) | 🟡 Implemented and checked on the emulator, balance playtest pending |
| 3.12 Choose your army | Before a campaign battle the player picks 6 weapons, 3 skills and 2 troops from the collection (`Loadout`, `PlayerProfile.gear`). The army picker opens from the map and from every briefing, fills itself in for players who never chose, adds newly won cards while there is room, and warns when nothing in the army can hit flyers or heavy armor (`ui/LoadoutUi.kt`). Shared-gear modes are unchanged | 🟡 Implemented |
| 3.13 Mastery and commander rank | Weapons, skills and troops level up to 10 by being used (+2% per level, special effects at 5 and 10), the commander gains ranks even from lost battles (+1% starting gold per rank, Glory every third), and campaign battles offer one Spoils of War boon halfway. `Mastery.kt`, `ui/MasteryUi.kt`; none of it applies to Daily, Weekly, Race or Co-op battles | 🟡 Implemented |
| 3.14 Secret battles | Two hidden battles per chapter open with stars (10, 15, 22, 29, 37, 46), each with its own rule and equipment: troops only, archers and walls, frost and fire, six towers, flyers only, two warlords. Each gives a relic, and one relic can be carried into campaign battles. Secret battles have Normal, Heroic and Iron modes but do not count towards the campaign stars. Later road battles got tougher for battles with the player's own army (`core/Secrets.kt`, `CardBalance`, `ui/SecretsUi.kt`, `SecretsTest`) | 🟡 Implemented and checked on the emulator, balance playtest pending |
| 3.15 New sound | Orchestral soundtrack written for the game: a menu overture and six battlefield themes, each with a calm, a battle and a warlord version that play in step and cross-fade with the fight, plus a nature loop per landscape. 160 new effect recordings with variants, stereo position, fanfares that lower the music, and musical effects in the key of the current theme. Rendered offline by `tools/audio` from CC0 samples (`game/Music.kt`, `game/Audio.kt`) | 🟡 Implemented; mixer output checked on the emulator, listening test on the phone pending |

### Etapa 4 — Google Play & Commercial Launch (deferred until after development & GitHub testing)
| Task | Details | Status |
|---|---|---|
| 4.1 Play Build Flavor | Split `play` vs `direct` flavors; strip `AppUpdater` & `REQUEST_INSTALL_PACKAGES` from `play` flavor | ⬜ |
| 4.2 R8 & AAB Release | Fix Filament/Kotlin keep rules so R8 optimization works cleanly; configure AAB & Play App Signing | ⬜ |
| 4.3 Localization & Telemetry | Extract hardcoded strings to `strings.xml`; add Firebase Crashlytics + Analytics + Privacy Policy / Data Safety | ⬜ |
| 4.4 Cloud Services & Monetization | Google Play Games Services (Cloud Save, Leaderboards, Achievements), cloud-hosted multiplayer server with verified replays, Google Play Billing / optional Rewarded Ads | ⬜ |

