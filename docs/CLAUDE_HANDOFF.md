# Ages of Siege — Architecture, Progress & Independent Review Handoff

> **Purpose:** This document is a technical handoff for an independent second-pair-of-eyes review (e.g., Claude). It summarizes the product vision, codebase architecture, recent milestones (`build-15` → `build-18`), known technical debt, and concrete questions where fresh critique and ideas are most valuable.

---

## 1. Product Vision — "Something for Every Player"

**Ages of Siege** is an Android 3D Tower Defense + Empire Strategy game built in Kotlin with **Google Filament** (3D PBR rendering) and **Jetpack Compose** (UI overlay).

The product targets three complementary player profiles in one unified app:

1. **Pillar 1 — Quick Play & Offline Mini-Games** (commutes, flights, zero internet):
   - 18-level Campaign across 3 chapters/biomes with 1–3★ ratings, Heroic/Iron/Endless modes, War Council Perks, Daily Challenge, Bestiary, and FTUE tutorial.
   - *Next up (Evo Phase 3):* 2–4 minute offline skill mini-games (*Last Stand*, *Maze Master*, *Boss Rush*, *Volley Sniper*).
2. **Pillar 2 — Offline Evolution Mode (vs AI, Pauses When Closed)** ✅ *Phase 1 & 2 implemented*:
   - Full multi-era empire builder + 3D TD base + 3D Realm conquest map against an evolving AI rival.
   - **Zero FOMO:** Time completely pauses when the app is closed — ideal for playing gradually offline on a plane/train.
   - **5 Eras:** `Medieval` → `Gunpowder` → `Industrial` → `Modern` → `Cyberpunk` (each transforms base lighting/water/biome, tower/Keep 3D details, tower/troop names & stats, and unlocks more satellite cities).
   - **Multi-City Expansion:** Found up to 5 specialized Satellite Cities on the Realm map (`Resource Hub`, `War Garrison`, `Tech Citadel`), upgradeable to Lv.5.
   - **Endgame Climax — The Orbital Ark:** A non-nuclear, 5-stage megastructure built visibly in 3D behind the Keep (`Orbital Launchpad` → `Quantum Core & Hull` → `Biosphere Megadome` → `Hyperdrive Array` → `Ignition & Galaxy Launch`). Completing Stage 5 launches the Ark to **Galaxy II+** with a permanent `+10%` prestige income bonus (future seasons can add new galactic modifiers/themes).
3. **Pillar 3 — Online Evolution Mode (Travian-Style Persistent Seasons)** ⬜ *Planned (Evo Phase 4)*:
   - Multi-month competitive online servers running from Server Start to Orbital Ark Launch.
   - Slow, strategic resource accumulation, multi-city empires, alliances, real-time army marches, PvP/NPC city conquest (defenders fight via 3D TD layouts, with offline defense replay), and seasonal Galaxy transitions.

*Commercial packaging (Play flavors, R8/AAB, Play Billing/GPGS) is intentionally deferred to Etapa 4 until development & GitHub APK testing are complete.*

---

## 2. Repository & Module Architecture

```
TowerDefence/
├── core/                         # Pure Kotlin, deterministic 30 Hz simulation (JVM-testable, zero Android deps)
│   ├── BaseGame.kt               # Tower defense sim, flow-field pathing, abilities, troops, deterministic commands
│   ├── Campaign.kt               # Realm simulation, expeditions, rival AI, multi-era & colony progression, JSON saves
│   ├── Evolution.kt              # Era enum (5 eras), Colony/ColonyFocus, OrbitalArkStage (5 stages), EvolutionContent
│   ├── Content.kt                # Towers, buildings, enemies, 18 tower specializations, balance constants
│   ├── Levels.kt                 # 18 campaign levels, biomes, wave scripts, Daily Challenge generator
│   ├── World.kt                  # Procedural 40×26 continent, fog of war, POIs, A* march pathing
│   ├── Multiplayer.kt / Party.kt # Lockstep co-op & realm multiplayer protocol/state
│   └── Profile.kt                # Stars, Glory, War Council perks, achievements, daily quests, tutorial flag
├── app/                          # Android client (Filament 3D + Jetpack Compose)
│   ├── engine/
│   │   ├── Renderer3D.kt         # Filament Engine/Scene/Camera, custom PBR materials (lit/metal/crystal/glow/ghost/water), 4 pooled point lights
│   │   ├── MeshBuilder.kt        # Procedural flat-shaded vertex-color mesh builder
│   │   ├── ModelLibrary.kt       # Pooled glTF (Kenney + Blender) asset loader & animation controller
│   │   ├── TowerArt.kt           # Procedural towers, Era 3D trims (eraDetail), 5-stage 3D Orbital Ark megastructure
│   │   ├── BattleArt.kt          # Roads, gate entrances, ponds, War Banner, enemy accessories
│   │   └── Models.kt             # Procedural overlays (rings, discs, tile markers) & fallback meshes
│   ├── game/
│   │   ├── GameController.kt     # Choreographer frame loop, sim stepping, 3D sync, camera/input, HUD state bridge (~3,100 lines — refactor candidate!)
│   │   ├── Battle.kt             # Biome/Era lighting Looks & color grading palettes
│   │   ├── RealmView.kt          # 3D Realm terrain, fog clouds, POIs, 3D Colonies & marching armies
│   │   ├── Fx.kt                 # Pooled lit/glow particles & ground shockwaves
│   │   └── Audio.kt              # SoundPool SFX + procedural music + haptics
│   └── ui/
│       ├── UiTheme.kt            # Medieval design system, ornate Panel, buttons, GameIcon vectors
│       ├── GameScreen.kt         # Battle HUD, WorldOverlay Canvas (HP bars, paths, badges, coins), gesture handling
│       ├── EvolutionUi.kt        # Evolution Mode dialog (5-era timeline, Satellite Cities, Orbital Ark progress)
│       ├── WorldMap.kt           # 3D Realm HUD, floating tags, colony founding/upgrading, expedition planner
│       ├── CampaignUi.kt         # Campaign map, Briefing, Results (with MVP), Bestiary, Perks, Quests, AbilityBar
│       ├── Menus.kt              # Main Menu, Pause, Settings, New Game
│       └── ArmyPanel.kt          # Era-themed unit training & garrison management
├── gameserver/                   # Authoritative Kotlin multiplayer server (Party Co-op & Realm FFA/2v2)
├── server/                       # Node.js relay & leaderboard server (deployed on Raspberry Pi 5 via Tailscale)
├── tools/blender/                # Python Blender script generating clean `ground.glb` & 3D portraits
└── docs/ROADMAP.md               # Living roadmap & deployment notes
```

---

## 3. Recent Changes (`build-16` → `build-18`)

- **UI & Visual Overhaul (`build-16`):**
  - Replaced raw emoji/flat panels with medieval beveled `UiTheme.kt` & vector `GameIcon`s.
  - Added PBR Filament materials (`metalMaterial`, `crystalMaterial`, upgraded coastal-foam `waterMaterial`), biome terrain/foliage/water tinting, Blender-rebuilt clean `ground.glb`, 3D enemy portraits, live build ghost + range preview, animated wave banners, Bestiary, 18 tower specializations, and Level 1-1 interactive FTUE tutorial.
- **Glitch Fixes + Compact HUD + Evo Phase 1 (`build-17`):**
  - Reverted 2-cascade sun shadows to clean 1-cascade 2048px shadows (removed mobile cascade seams), fixed gate entrance & flat build-grid z-fighting, compacted HUD widgets so the map stays unobstructed.
  - Shipped **Evolution Mode Phase 1** (5 Eras, Orbital Ark 5-stage endgame + Galaxy Prestige loop, Offline pause-when-closed mode).
- **Volley Freeze Fix + Evo Phase 2 (`build-18`):**
  - **Root cause & fix of `build-17` Volley map freeze:** In `build-17`, Filament's `FView::prepareLighting` culled zero-intensity / detached point lights until `flashLight()` ran on `VolleyImpact`, transitioning `VARIANT_DYNAMIC_LIGHTING` from `OFF → ON` mid-battle and triggering synchronous OpenGL ES GLSL shader compilation across all scene materials (`Skipped 186 frames! Davey! duration=3135ms`). While Filament's GL thread was blocked compiling shaders, `renderer.beginFrame()` skipped 3D map frames even as `doFrame()` continued advancing the simulation and Compose `WorldOverlay` (making the 3D map freeze while troop markers kept moving). Fixed in `Renderer3D.kt` with an imperceptible always-in-frustum `anchorPointLight` (`0.01f` lm at camera target) + `prewarmMaterials()` (pre-compiling `ghostMaterial`, `crystalMaterial`, `metalMaterial`, `glowMaterial`, and `litMaterial` on Frame 1), plus guarding `volleyEntity` & `tarEntities` with `volleyShown`/`tarShown` booleans in `GameController.kt`. Verified on `emulator-5554`: **0 `Davey!` / 0 skipped frames** on cold-launch Volley + pan.
  - **Evo Phase 2:** Multi-City Expansion (`Colony`, `ColonyFocus`: Resource/Military/Research, max Lv.5, Era-scaled city cap 1→5, 3D Colonies on `RealmView`, founding & upgrading in `WorldMap` & `EvolutionDialog`), 3D Era architectural trims (`TowerArt.eraDetail`), and the visible 3D **Orbital Ark** megastructure (`TowerArt.orbitalArkBody`/`orbitalArkGlow`) rising Stages 0→5 behind the Keep with rising plasma particles.

---

## 4. Areas Where Independent Review & Suggestions Are Most Valuable

Please review the codebase and provide concrete, prioritized suggestions across these 5 lenses:

### A. Architecture & Maintainability
1. **`GameController.kt` (~3,100 lines):** It currently owns Filament scene syncing, input/camera physics, save/load, campaign/battle lifecycle, tutorial logic, audio/FX dispatch, and HUD state. What is the cleanest incremental split (e.g., `CameraController`, `BattleSceneSync`, `SaveRepository`, `HudMapper`) that won't disrupt velocity?
2. **Garbage Collection / Frame Allocations:** Notice periodic young-GC logs (~9 MB every ~40s in Compose + Filament loop). Are there hot per-frame allocations in `WorldOverlay`, `GameController.doFrame`, or `Renderer3D.basis()` we should eliminate for rock-solid 60/120 FPS on mid-range Android devices?

### B. Filament 3D Rendering & Visual Polish
1. **Material & Shader Strategy:** Review `Renderer3D.kt` (`litMaterial`, `metalMaterial`, `crystalMaterial`, `waterMaterial`, `ghostMaterial`), shadow settings, MSAA/AO/Bloom cost on mid-range phones, and whether `GameController` should dynamically tune quality or pre-warm shaders on a loading frame.
2. **Era Visual Transformation:** Currently Eras change lighting/fog/water/ground tint + procedural `TowerArt.eraDetail` overlays + the 3D Orbital Ark. What highest-ROI 3D visual upgrades would make Medieval → Gunpowder → Industrial → Modern → Cyberpunk feel unmistakably transformative without bloating APK size?

### C. Evolution Mode Balance & Long-Term Retention
1. **Pacing & Economy (`Evolution.kt`, `Campaign.kt`):** Review the Era unlock costs/wave gates, Multi-City Colony costs/ROI (`Resource` vs `Military` vs `Research`), and Orbital Ark Stage 1–5 costs. Are there runaway exponential snowballs or boring mid-game walls?
2. **Multi-City Gameplay Depth:** Right now Colonies are strategic Realm map hubs with passive bonuses and 3D models. Should future phases allow defending individual colonies (or rotating raid targets across cities), trade caravans between cities, or colony-specific tech trees?
3. **Offline vs. Online Symmetry:** How should pacing multipliers differ between Offline Evolution (pauses when closed, playable in 10–30 min sessions) and Online Evolution (24/7 real-time Travian-style server over 1–3 months)?

### D. Online Evolution Server Architecture (Upcoming Evo Phase 4)
1. **`gameserver/` & `:core` Determinism:** Since `:core` is already pure deterministic Kotlin, what is the best architecture for a multi-month persistent world (50–500+ players per galaxy):
   - Tick/lazy-evaluation resource model (computing resources from timestamps on action rather than 30 Hz server ticks for idle cities)?
   - How to handle **offline PvP defense** cleanly (replaying an attacker's squad deterministically against the defender's saved 3D TD base layout on the server, and letting the defender watch the 3D replay later)?
   - Anti-cheat, alliance mechanics, and seasonal Galaxy II migration without resetting player cosmetics/prestige.

### E. UX, Onboarding & Commercial Readiness (Google Play)
1. **Battle HUD & One-Handed Ergonomics:** Any remaining friction in tap-to-preview building, Volley/ability casting, or managing Realm + Evolution dialogs on smaller 6" phones?
2. **Mini-Games (Evo Phase 3):** Which 2–3 offline mini-games would give the highest replayability and funnel players naturally into Campaign & Evolution Mode?
3. **Fair Monetization (No Pay-to-Win in Online Evolution):** Ideas for cosmetic/QoL monetization (commander skins, era visual themes, colony crests, battle pass, optional rewarded ads in offline modes) that keep Online Evolution competitive and fair.

---

## 5. Quick Verification Commands
```bash
# Run all deterministic core unit tests (including EvolutionTest & LevelsTest)
./gradlew :core:test

# Build debug & release APKs
./gradlew :app:assembleDebug :app:assembleRelease
```
