<p align="center">
  <img src="docs/images/00_hero_banner.png" alt="Temptation Companions 1.4" width="100%" />
</p>

<h1 align="center">Temptation Companions</h1>

<p align="center">
  <b>Adult NPC Companions for Minecraft 1.21.1 — 26.4.1 (Fabric & NeoForge)</b><br/>
  Completely redesigned frosted-glass 2D UI, living dialogue system, hybrid resource pack importer, and smart companion AI.
</p>

<p align="center">
  <b>Русская документация (основная):</b> <a href="README.md">README.md</a>
</p>

> [!CAUTION]
> **18+ only.** This mod adds explicit adult content. Do not install it if you are a minor, and do not put it on a server where minors play.

---

## What's New in 1.4

**Release 1.4** is the largest visual and architectural overhaul yet, backported with unified visual parity across all **11 builds** (`26.4.1`–`1.21.1` Fabric and `1.21.1` NeoForge):

- **Custom Frosted-Glass 2D Renderer** — Dual-Kawase backdrop blur, SDF rounded shapes with soft glows, crisp **Inter** TTF/SDF typography, and head-centered live 3D portraits. Older builds (`1.21.4`, `1.21.1` Fabric, and `1.21.1` NeoForge) use a standalone OpenGL 3.3 Core backend matching `26.4.1` visually.
- **Unified Glass UI Across Every Screen** — Welcome onboarding, Variant C interaction sidebar, Status & live world-camera preview, 27-slot backpack, Mod Settings (`Z`), Scene Tuning (`N`), Home Settings, Hybrid RP Importer, `HornyMeter` with `SHIFT`/`SPACE` prompts, floating dialogue bubbles, and compact toast notifications.
- **In-Game Hybrid Resource Pack Importer** — import legacy `1.12.2` and modern `.zip` packs either as a **profile override** for an existing companion or as a **standalone custom entity** (`CustomCompanionEntity`), with protected ZIP support, palette-PNG-to-RGBA conversion, and automatic animation duration sync.
- **Onboarding Flow Replacing Legacy WorldGen** — removed legacy structure generation, random world spawning, and deprecated items (`Dragon Staff`, `Galath Coin`, `Tribe Egg`). New worlds pause singleplayer time and guide players to select their permanent starter companion.
- **Strict Ownership, Immortality & Multiplayer Safety** — **1 companion per player**. Companions stay bound after "Stop following", never permanently die (entering a wounded/downed state instead), and other players cannot open their inventory, issue commands, or start scenes.
- **Living Dialogue Instead of Chat Spam** — 13 character-specific dialogue banks (RU + EN) reacting to time of day, weather, biomes, surroundings, and commands.
- **Movement, Head Rotation & Gathering Overhaul** — eliminated robotic stepping and aggressive head snapping; gathering orders (`Wood`, `Stone`, `Ore`, `Food`, `Plants` with `Flowers` / `Crops` auto-replanting) run on a ~2–3 minute timer with graceful last-target completion and natural look-around pauses.
- **Rebrand & Command Rename** — renamed UI branding to **Temptation Companions** and root command from `/sexmod` to **`/tc`**.

---

## Screen & Character Showcase

### Onboarding & Starter Companion Selection
![Onboarding Welcome Flow](docs/images/01_welcome_flow.png)

### Redesigned Interaction Sidebar (Variant C)
![Interaction Menu](docs/images/02_interaction_menu.png)

### Hybrid Resource Pack Importer
![Resource Pack Importer](docs/images/05_rp_importer.png)

### Settings, Scene Tuning & Home Regions
![Settings, Scene Tuning and Homes](docs/images/03_settings_and_homes.png)

### Backpack, `HornyMeter` & Dialogue HUD
![HUD and Inventory](docs/images/04_hud_and_inventory.png)

### Full Roster — 13 Companions
**Jenny**, **Ellie**, **Bia**, **Luna**, **Slime**, **Allie**, **Bee**, **Kobold**, **Goblin**, **Galath**, **Manglelie**, **Hikari**, and **Sora**.

![Full Roster — 13 Companions](docs/images/06_companions_roster.png)

---

## Compatibility & Requirements

> [!IMPORTANT]
> **Strict GeckoLib Version Requirements:**
> Due to internal parser and renderer changes across GeckoLib releases, use the exact GeckoLib build listed for your Minecraft version.

| Minecraft | Loader | API | GeckoLib | Java | Release Jar |
|---|---|---|---|---|---|
| `26.4.1` | Fabric `>= 0.20.0` | Fabric API (`0.170.0+26.4.1`) | **`5.6`** | `25` | `temptation-companions-1.4-fabric-26.4.1.jar` |
| `26.4` | Fabric `>= 0.20.1` | Fabric API (`0.169.4+26.4`) | **`5.6-alpha-1`** | `25` | `temptation-companions-1.4-fabric-26.4.jar` |
| `26.3` | Fabric `>= 0.19.5` | Fabric API (`0.170.0+26.3`) | **`5.5.7`** | `25` | `temptation-companions-1.4-fabric-26.3.jar` |
| `26.2` | Fabric `>= 0.19.3` | Fabric API (`0.161.2+26.2`) | **`5.5.3`** | `25` | `temptation-companions-1.4-fabric-26.2.jar` |
| `26.1.2` | Fabric `>= 0.19.3` | Fabric API (`0.155.5+26.1.2`) | **`5.5.2`** | `25` | `temptation-companions-1.4-fabric-26.1.2.jar` |
| `1.21.11` | Fabric `>= 0.19.3` | Fabric API (`0.141.7+1.21.11`) | **`5.4.5`** | `21` | `temptation-companions-1.4-fabric-1.21.11.jar` |
| `1.21.8` | Fabric `>= 0.19.3` | Fabric API (`0.136.1+1.21.8`) | **`5.2.2`** | `21` | `temptation-companions-1.4-fabric-1.21.8.jar` |
| `1.21.7` | Fabric `>= 0.19.3` | Fabric API (`0.129.0+1.21.7`) | **`5.2.1`** | `21` | `temptation-companions-1.4-fabric-1.21.7.jar` |
| `1.21.4` | Fabric `>= 0.19.3` | Fabric API (`0.119.4+1.21.4`) | **`4.8.5`** | `21` | `temptation-companions-1.4-fabric-1.21.4.jar` |
| `1.21.1` | Fabric `>= 0.19.3` | Fabric API (`0.116.19+1.21.1`) | **`4.9.3`** | `21` | `temptation-companions-1.4-fabric-1.21.1.jar` |
| `1.21.1` | NeoForge `>= 21.1` | — | **`4.9.3+`** | `21` | `temptation-companions-1.4-neoforge-1.21.1.jar` |

---

## Installation

1. Install **Fabric Loader** (Fabric builds) or **NeoForge** (`1.21.1` NeoForge).
2. Download the matching `.jar` from [Releases](https://github.com/nxrtwee/Temptation-Companions/releases).
3. Place `temptation-companions-1.4-*.jar`, the exact **GeckoLib** jar from the table above, and **Fabric API** (for Fabric builds) into `.minecraft/mods`.
4. Launch Minecraft with the matching Java version (`21` for `1.21.x`, `25` for `26.x`).

---

## Controls & Commands

| Key | Action |
|---|---|
| **Right-click companion** | Open interaction sidebar |
| **Shift + Right-click** | Open companion inventory (`27` backpack + `6` equipment slots) |
| **Shift** *(in scene)* | Set pace — tap or hold |
| **Space** *(in scene)* | Finish / Climax (when `HornyMeter` is full) |
| **X** | End scene |
| **N** | Scene camera, offset & body tuning panel |
| **Z** | Mod settings (shading, fades, body scaling, homes, RP importer) |
| **V** | Companion status & live orbit-camera preview (no distance limit) |

Root command: **`/tc`**
- `/tc spawn <character>` — spawn a companion (e.g., `/tc spawn jenny`)
- `/tc scene <name>` — quickly preview a scene
- `/tc custom list` / `/tc custom spawn <packId>` — list or spawn standalone imported packs
- `/tc sethome` / `delhome` / `listhomes` / `showhome` — manage home regions

---

## Building from Source

```bash
git clone https://github.com/nxrtwee/Temptation-Companions
cd Temptation-Companions
./gradlew assemble -Pmod_version=1.4 -x test
```

The built jar is placed in `build/libs/`. For Fabric branches, place the matching GeckoLib jar in `libs/`. NeoForge `1.21.1` resolves GeckoLib automatically via Maven.

---

## Credits & License

This is an independent modern Fabric & NeoForge port and continuation of the classic companion mod. Code in this repository is open under the repository license. Original character designs, rigs, animations, and voice lines remain the property of their respective creators.

This project is **not a fork** of [Pleasure Horizons](https://github.com/WitherAce/Pleasure-Horizons) and shares no code with it — the codebase is written independently from scratch. Only classic original assets may overlap, and those do not belong to Pleasure Horizons either.
