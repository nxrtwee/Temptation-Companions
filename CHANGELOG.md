# Changelog

All notable changes to **Temptation Companions** are documented in this file.

---

## [1.4] - 2026-12-26 - Temptation Companions 1.4

### Frosted-Glass 2D Renderer & Full UI Redesign
* **Custom SDF / Dual-Kawase Frosted-Glass 2D Renderer** with **Inter** TTF/SDF typography, soft ambient glows, and head-centered live 3D portraits:
  * Unified visual design across **all 11 builds** (`26.4.1`–`1.21.1` Fabric and `1.21.1` NeoForge), including RenderPearl/Vulkan (`26.4.1`–`26.3`), OpenGL/RenderPipeline (`26.2`–`1.21.7`), and a standalone **OpenGL 3.3 Core** backend (`UiGlBackend`, `UiBackdropBlur`, `UiSdfFont`, `UiPortraitRenderer`) on `1.21.4`, `1.21.1` Fabric, and `1.21.1` NeoForge.
* **All Screens Migrated**: Welcome onboarding, Variant C right-anchored Interaction Sidebar, Status & live orbit-camera preview (`V`, no distance limit), 27-slot Backpack, Mod Settings (`Z`), Scene Tuning (`N`), Home Settings (including Inter-rendered names/coordinates), Hybrid Resource Pack Importer, `HornyMeter` + `SHIFT`/`SPACE` key prompts, dialogue bubbles above hotbar, and compact toast notifications.

### Hybrid Resource Pack Importer
* **In-Game `.zip` Pack Importer** (folder scan in `packs/` + OS file picker, accessible from Settings `Z` and the Interaction header button):
  * Supports importing legacy `1.12.2` and modern `.zip` packs as either a **profile override** or a **standalone entity** (`CustomCompanionEntity`), with protected ZIP handling, palette-PNG-to-RGBA conversion, custom display names, base rig/voice selection, scene mapping, and animation duration synchronization.

### Onboarding, Ownership & Multiplayer
* **Removed Legacy WorldGen & Items**: removed mod structure generation, chaotic world spawns, `Dragon Staff`, `Galath Coin`, and `Tribe Egg`.
* **3-Step Welcome Screen**: pauses singleplayer time and guides players through choosing their permanent starter companion (**1 companion per player**).
* **Immortality & Multiplayer Safety**: companions stay bound after "Stop following", enter a wounded/downed state instead of dying permanently, display owner tags in multiplayer, and restrict commands/inventory/scenes from non-owners.

### Dialogue System, AI Refactor & Bug Fixes
* **13 Personal Dialogue Banks (RU + EN)** replacing chat spam with contextual HUD bubbles reacting to time of day, weather, biomes, surroundings, and commands.
* **Natural Movement & Head Rotation**: eliminated robotic left/right sprint stepping, aggressive head snapping, and extreme pitch angles during jumping or sky gazing.
* **Enhanced Gathering Orders**: `Wood`, `Stone`, `Ore`, `Food`, and `Plants` (`Flowers` / `Crops` with automatic replanting), ~2–3 minute timer with graceful last-target completion, and natural look-around pauses.
* **Fixed State Bugs**: `dressed → nude` paid / `nude → dressed` free with "Dress" label & persistence across reloads; follow state sync across reloads; Windows `InvalidPathException` in `SexmodHomeData` (`sexmod:homes` → `sexmod_homes`); `ui_kawase_blur.vsh` self-contained vertex shader on `26.2`; `1.21.8` Kawase dummy VBO & portrait yaw tickets; `1.21.4`–`1.21.1` FBO redirect and screen-space portrait matrix.
* **Rebrand & Commands**: UI branding updated to **Temptation Companions**, root command renamed `/sexmod` → **`/tc`** (added `/tc custom list|spawn`).
* **Documentation & Showcase**: main `README.md` switched to Russian (with English `README.en.md`), old `README.ru.md` removed, and 7 showcase banners added in `docs/images/`.

### Full 11-Version Lineup
* Added **Minecraft `26.4.1` (Fabric)** (`GeckoLib 5.6`, Fabric API `0.170.0+26.4.1`, Java `25`).
* Verified `Universal14TestRunner` (`11/11 PASSED`) and visual parity screenshots across all **11 branches** (`26.4.1`, `26.4`, `26.3`, `26.2`, `26.1.2`, `1.21.11`, `1.21.8`, `1.21.7`, `1.21.4`, `1.21.1` Fabric, and `1.21.1` NeoForge).

---

## [1.3] - 2026-12-13 - Temptation Companions 1.3

### New Companions
* **Added Hikari & Sora** (bringing the full roster to **13** companions):
  * Complete 3D GeckoLib rigs (`nude` & `dressed` variants), animations, custom voice packs (`hikari` and `sora`), spawn eggs, creative tab entries, and English/Russian localization across all 10 release branches.
  * Resolved dressed chest z-fighting / missing shading on `1.21.11` and polygon/shading alignment on older builds.

### Modular Smart Companion AI & Survival
* **Replaced Legacy Goal Scripts with Modular `GirlAiBrain`**:
  * **Smart A\* Pathfinding & Locomotion**: Added `SmartPathfinder`, `RouteExecutor`, `WorldQueryCache`, `BlockActionExecutor`, and `BunnyHopPolicy` for obstacle navigation, step/gap jumping, bridging, swimming, and human-like gaze/head tracking (`GirlHumanLookControl`, `GirlGazeDirector`).
  * **Autonomous Survival & Utility Tasks**: Added `GirlSurvivalTask`, `EatAndCareTask`, `CraftUtilityTask` (`CraftingPlanner`), `FurnaceCookingTask`, `ChestDepositTask`, `GatherCheapBlocksTask`, `GirlPickupItemTask`, and `GirlHomeKeepTask` (including home bed break protection).
  * **Expanded Companion Inventory & Combat**: Added a `27`-slot backpack alongside the `6` equipment slots (`GirlInventoryMenu`, `GirlInventoryScreen`, `GirlInventoryManager`) with auto-equipping, shield blocking, Totem of Undying lethal saves, jump-crit melee hits, and creeper hit-and-backoff logic (`GirlCombatTask`, `ThreatAssessor`).
  * **Companion Stats HUD (`V`)**: Added `GirlCompanionStatsHud` to display nearby companion HP and hunger bars on demand.

### Scene, Camera & Art Overhauls
* **Simplified Scene & Camera Architecture**:
  * Consolidated scene/camera metadata into `GirlSceneStateSpec`, `GirlSceneClientHooks`, and clean `default-camera.json` defaults, removing legacy `GirlSceneFreeLook`, `GirlSceneFreecam`, `EntityTurnMixin`, `OptionsMixin`, and old client hooks.
  * Fixed thrust animation stuttering / timer jitter during active scenes, restored natural native camera perspective & first-person anchoring (`CameraMixin`, `EntityRenderDispatcherMixin`), and cleanly separated custom interactions from scripted sex scenes.
* **Unified `32x32` Pixel-Art Spawn Egg Icons**:
  * Replaced all 13 `*_spawn_egg.png` icons (including Hikari & Sora placeholders and old mismatched `64x64` icons) with a unified, crisp `32x32` RGBA true pixel-art chibi egg set (strict binary `[0, 255]` alpha, zero mixels).

### Full 10-Version Release Lineup & Cross-Version Fixes
* **Added Minecraft `26.4` (Fabric)** (`GeckoLib 5.6-alpha-1`, Fabric Loader `>= 0.20.1`, Java `25`).
* **Completed Clean Feature-Complete Fabric Ports**: **Minecraft `1.21.8`**, **`1.21.7`**, **`1.21.4`**, and **`1.21.1`** (alongside **`26.3`**, **`26.2`**, **`26.1.2`**, **`1.21.11`**, and **`1.21.1` NeoForge**).
* **1.21.11 Shading Port**: Added flat-lit/shader-safe polygon shading parity on Minecraft `1.21.11`.
* **1.21.8 / 1.21.7 GeckoLib 5.2 Fixes**: Fixed `MathParser` compatibility (`booby` / `booty` idle wobble, inverted `boobjob` physics, clockwise body spin on thrust, `cock`/`ball` hiding, crooked held items, persistent payment items, thrust timer stutter, and global detail scaling).
* **1.21.4 / 1.21.1 GeckoLib 4.8.5 & 4.9.3 Fixes**:
  * Added `applyRenderLayers` `modelRenderTranslations` restoration so scene partners, held items (`mainHandFor`, `offhand`/`customHandL`), and payment items align with the rotated entity pose.
  * Fixed `applyHeadRotation` to use relative `netHeadYaw` (`yHeadRot` vs `yBodyRot`) instead of world yaw, added `BoneColorVertexConsumer.unwrap(...)` + `setColor(int)` + 11-arg `addVertex(...)` to stop Kobold/Goblin palette bleeding into eyes, fixed `1.21.4` `WidgetSprites` buttons and `TooltipRenderUtil` tooltip `z`-depth, elevated `GirlSceneHud` transition fade above chat (`z = 4000.0F` + `flush()`), and ensured `LegacyGeckoLibResourceCompat` + `MathParserMixin` load all legacy rigs/animations cleanly.

---

## [1.2] - 2026-12-05 - Temptation Companions 1.2

### New Platform & Version Support
* **Minecraft 1.21.1 (NeoForge) Port**:
  * Full NeoForge `21.1.215` / GeckoLib `4.9.3` (Java 21) port with complete feature parity across all companions, scenes, AI/navigation, items, commands, world generation, config persistence, localization, and Iris/Oculus shader compatibility.
  * Resolved GeckoLib 4.9.3 runtime animation and rendering differences: `AnimationProcessorMixin` initial bone snapshot resets, relative head yaw tracking, settled yaw snapping, bone-level color unwrapping for Kobold/Goblin eye/accessory atlases, flat-lit normal shading, layer pivot alignment (`GirlSteveGeoLayer`, `GirlPaymentGeoLayer`, `GirlWeaponGeoLayer`, `DragonStaffCrystalLayer`), and recursive `setGenitalsHidden` / `setMeshOnly` visibility.
  * Adapted all NeoForge registries, networking (`PayloadHandler`), GUI layers (`RegisterGuiLayersEvent` fade above chat), button sprite rendering, and `ServerLevel` entity spawn checks.
* **Expanded Fabric Version Lineup**:
  * Officially added **Minecraft 26.1.2** (Fabric, GeckoLib `5.5.2`) and **Minecraft 1.21.11** (Fabric, GeckoLib `5.4.5`) alongside **Minecraft 26.3** (GeckoLib `5.5.7`) and **Minecraft 26.2** (GeckoLib `5.5.3`).
  * *(Note: Minecraft `1.21.8`, `1.21.7`, `1.21.4`, and `1.21.1` Fabric builds remain in progress and are targeted for Release `1.3`.)*

### Rig, Rendering & Worldgen Fixes
* **Removed Custom Companion / TC-Editor Support**:
  * Removed the experimental TC-Editor / custom companion framework across all Release 1.2 branches for stability.
* **Jenny Nude Rig Visibility Fix**:
  * Fixed accidental hiding of `BoobR` and `BallL` bones on `jennynude.geo.json` across `26.3`, `26.2`, `26.1.2`, `1.21.11`, and `1.21.1-neoforge`.
* **Rendering & UI Polish (26.1.2 / 1.21.11 / 1.21.1-neoforge)**:
  * Fixed Dragon Staff Ender Crystal vertical offset and duplicate untextured render pass on `26.1.2`, `1.21.11`, and `1.21.1-neoforge`.
  * Fixed invisible/transparent interaction menu text, button textures, tooltip backgrounds, screen blur overrides, and broken polygon shading across `1.21.11` and `1.21.1-neoforge`.
* **Structure Generation Fix (1.21.1-neoforge)**:
  * Migrated legacy `1.12.2` (`DataVersion = 1343`) `minecraft:flower_pot` and `minecraft:skull` entries in `jenny.nbt`, `bia.nbt`, and `ellie.nbt` to `DataVersion = 3955` (`1.21.1`), resolving `RemoveNoteBlockFlowerPotFix` and `%%FILTER_ME%%` `StructureTemplateManager` load failures.
  * Updated `SexmodWorldGen` so failed structure placements are no longer recorded in `sexmod_generation.dat`.

---

## [1.1] - 2026-10-18 - Temptation Companions 1.1

### Graphics & Shaders Compatibility (Iris)
* **Iris Shaders Vertex Explosion & Mesh Disappearance Fix**:
  * Fixed an issue where enabling Iris shader packs caused companion meshes to distort, explode into screen-filling polygons, or become completely invisible due to software flat-lit shader state conflicts.
  * Added automatic runtime shader detection that dynamically switches model rendering to a dedicated shader-safe cutout pipeline supporting dynamic lighting, entity shadows, and PBR.
  * Added an in-game rendering mode toggle in the settings menu (**Z**) to manually switch between Flat-Lit and Shader-Safe rendering pipelines.

### Camera, AI & Animation Polish
* **Baked Default Camera & Scene Tuning**:
  * Baked tuned scene camera angles, distance offsets, and phase layouts into default mod values.
  * The in-game tuning panel (**N**) remains fully operational for players to adjust perspectives to their custom FOV and setups.
* **Smooth Head Rotation & Gaze Tracking**:
  * Fixed an issue where companions only rotated their entire body when tracking the player or looking around.
  * Implemented natural head pitch and yaw bone tracking during idle, walking, and waiting phases across all companions.

### Audio & Sound Fixes
* **Ellie Lipsounds Polish**:
  * Replaced defective Ellie oral sound takes containing distorted voice line artifacts with clean Allie audio takes.

### Custom Companion Framework
* **TC-Editor Compatibility & Dual-Rig Architecture**:
  * Added companion loading support from TC-Editor via `/sexmod spawn <character_name>`.
  * Implemented unified dual-rig geometry preventing model collisions between custom skins and scene partners.
  * Fully integrated Jenny's detailed Boobs and Booty geometry seamlessly onto custom companion skins.

---

## [1.0-fabric-26.3] - 2026-10-11 - Port to Minecraft 26.3

### Minecraft 26.3 & Platform Support
* **Full Compatibility with Minecraft 26.3**:
  * Adapted to Mojang's migration to SDL3 input handling and modern key/mouse button mapping.
  * Migrated rendering pipelines to the Minecraft 26.3 architecture and Mojang mappings.
* **GeckoLib 5.5.7 Compatibility & Animation Fixes**:
  * **Strict GeckoLib requirement**: Requires GeckoLib 5.5.7 for Minecraft 26.3 (and GeckoLib 5.5.3 for Minecraft 26.2).
  * **Asset Sanitization**: Completely sanitized all 15 animation files, removing legacy/corrupted Blockbench easing strings, stray tokens (`.`, `NaN-2*2`), and unresolved Molang variables (`size`, `pitch`, `yaw`).
  * **Molang Parser Safety Net (`MathParserMixin`)**: Restored lenient Molang identifier fallback from 5.5.3 to prevent `CompoundException` bake failures on custom expressions.
  * **Keyframe Extrapolation Fix (`AnimationPointMixin`)**: Fixed GeckoLib 5.5.7's keyframe clamping bug before the first keyframe, eliminating negative time progress and preventing character bone stretching or massive scaling.
  * Resolved all scene T-posing and emotion/facial overlay stacking issues across all 12 companions.

---

## [1.0] - 2026-10-11 - Temptation Companions 1.0

### Complete Roster (12 Companions)
* **Jenny, Ellie, Bia, Luna** — fully ported, polished animations, audio, and camera tracking.
* **Slime Girl** — bouncy physics, unique slime sounds, special encounter logic.
* **Allie (The Genie)** — magical companion summoned exclusively from **Allie's Lamp**. Includes custom arrival/dismissal smoke animations, unique dialogue, and scene sets.
* **Bee Girl** — custom pollinator companion with hovering idle cycles and playful scenes.
* **Goblin Girl** — gold-obsessed cave dweller with custom voice lines and greedy payment animations.
* **Kobold Girl** — tribal dragonkin with complete sound sets and animations.
* **Galath** — majestic dragon princess featuring royal attire, Dragon Staff, and Galath Coin payments.
* **Manglelie** — enigmatic companion with full animations, voice acting, and distinct interactions.

### Items & World Generation
* **Unique Spawn Eggs**: Handcrafted custom pixel-art icons for all 12 companion spawn eggs (Jenny, Ellie, Bia, Luna, Slime, Allie, Bee, Goblin, Kobold, Galath, Manglelie, Tribe Egg).
* **Allie's Lamp**:
  * Nether dungeon loot: naturally generates with a rare chance in Nether Fortresses and Bastion Remnant chests.
  * Dual-mode rendering: 2D pixel-art icon in inventories/hotbar, 2D sprite when dropped or held in third-person (preventing glitchy phantom Steve arms), and a high-detail 3D GeckoLib model in first-person view.
  * Dynamic player skin applied to the holding hand in first-person view.
  * Fixed an issue where the inspection animation would continuously loop while holding the lamp.
  * Magic summon & dismiss lifecycle: Allie appears upon lamp use; exiting or climaxing plays Allie's custom vanishing animation and consumes the lamp.
* **Dragon Staff**: Features a functional 3D Ender Crystal model crowned with an authentic animated crystal texture atop the staff.
* **Galath Coin**: Replaced awkward 3D models with the classic 2D coin texture for payments.
* **Lasso**:
  * Allows capturing, taming, and leading companions.
  * Blacklisted one-time scene characters (Allie, Bee, Slime) from being tamed.
  * Automatically deactivates "Stay at Home" mode upon leashing/lassoing.
* **Horny Potions**: Added the complete Horny Potion suite (Normal, Splash, Lingering, and Tipped Arrow) with full Creative Tab integration under the mod's tab.

### AI, Navigation & Bed Approach Overhauls
* **Direct Bed Pathfinding**:
  * Eliminated redundant player approaches: companions now walk directly to the target bed when no payment is required or when scenes are launched via "All scenes for all girls".
  * Fixed bed boundary stalling: widened bed arrival threshold (1.6 blocks base + 1.8 blocks path leeway) so companions no longer get stuck at 1.2 blocks waiting for the player to nudge them.
  * Removed disruptive distance timeouts that previously caused immersion-breaking teleportation through walls.
* **Home System & Teleportation Polish**:
  * Re-architected "Go Home" / "Return Home" behavior: companion halts movement, turns toward home, plays the Ender Pearl throwing animation, holds the pose for 1–2 seconds, and executes a clean instant `SnapTo` teleport.
  * Resolved bugs causing the pearl throw animation to play twice or the companion to slide along the ground.
* **Villager-like Conversation Focus**: Companions now stop wandering and lock their gaze onto the player while interaction dialog menus are open.

### Rendering & Shading Fixes
* **Player Body Skin Shading**: Fixed a critical visual glitch where the player's torso rendered pitch-black on Galath and Manglelie by filtering out extraneous bone masks in `GirlSteveGeoLayer`.
* **Soft Shading Compatibility**: Removed legacy software shading overrides to ensure full compatibility with modern Minecraft 26.2 pipeline and shader packs (Iris/Oculus).

### Audio, Quality of Life & Polish
* Comprehensive sound sets integrated: girl voice sets, moans, chuckles, eating, jumping, footsteps, screaming, and custom misc effects.
* Cleaned up duplicate items (removed extraneous Kobold Egg item in favor of the official Tribe Egg and spawn egg).
* Full English (`en_us.json`) and Russian (`ru_ru.json`) localization across all entities, items, categories, commands, and subtitles.
