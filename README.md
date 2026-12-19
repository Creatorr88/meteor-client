<p align="center">
<img src="https://meteorclient.com/icon.png" alt="meteor-client-logo" width="15%"/>
</p>

<h1 align="center">Bailey's Meteor</h1>
<p align="center"><b>Latest Meteor Client, stripped to the 53 modules Bailey actually uses.</b></p>

<div align="center">
    <img src="https://img.shields.io/badge/Minecraft-26.3-blue" alt="Minecraft 26.3"/>
    <img src="https://img.shields.io/badge/modules-53_visible-purple" alt="53 visible modules"/>
    <img src="https://img.shields.io/badge/GUI-original_Meteor-orange" alt="Original Meteor GUI"/>
    <img src="https://img.shields.io/badge/license-GPL--3.0-green" alt="GPL-3.0"/>
</div>

## About

A personal fork of [Meteor Client](https://github.com/MeteorDevelopment/meteor-client)
(latest master, Minecraft **26.3**), cut from 169 modules down to **53 visible**
ones. The original Meteor GUI, categories, and HUD are untouched — no reskin,
just Meteor's own theme settings for colors, opacity, and scale.

## What's different from stock Meteor

- **110 modules removed** — only Bailey's picks remain (63 registered,
  53 visible after merges), plus AFK Vanilla Fly and No Jump Delay from Jeff, Control Fly (Vanilla/Packet controlled flight), and Pitch 40 (stock Pitch40 + Jeff's Pitch40Util).
- **Merged modules** — related modules live as sections inside one parent
  instead of cluttering the list (see the indented rows below).
- **Hand View eat slider** — an `eat-position` setting: `0` eats at screen
  center, slide left/right from there, mirrored for offhand, with all normal
  hand position/scale/rotation settings still applied.
- **Upgraded rendering** — a high-quality backbone under the visual modules:
  soft glow outlines, gradient fills, near/far distance opacity, and thick
  gradient Tracers with optional glow. Tune it in **Config → Rendering**
  (quality Off/Low/Medium/High; Off = stock Meteor).

## Modules (53)

### Combat (5)

| Module | What it does |
|---|---|
| Auto Armor | Automatically equips armor |
| Auto Log | Automatically disconnects you when certain requirements are met |
| Criticals | Performs critical attacks when you hit your target |
| Kill Aura | Attacks specified entities around you |
| Offhand | Allows you to hold specified items in your offhand |
| ↳ Auto Totem | *Inside Offhand* — automatically equips a totem in your offhand |

### Player (12)

| Module | What it does |
|---|---|
| Air Place | Places a block where your crosshair is pointing |
| Anti AFK | Performs different actions to prevent getting kicked while AFK |
| Anti Hunger | Reduces (does NOT remove) hunger consumption |
| Auto Clicker | Automatically clicks |
| Auto Eat | Automatically eats food |
| Auto Fish | Automatically fishes for you |
| Auto Mend | Automatically replaces items in your offhand with mending when fully repaired |
| ↳ Auto EXP | *Inside Auto Mend* — automatically repairs your armor and tools in PvP |
| Auto Replenish | Automatically refills items in your hotbar, main hand, or offhand |
| Auto Tool | Automatically switches to the most effective tool when performing an action |
| Fake Player | Spawns a client-side fake player for testing |
| Portals | Allows you to use GUIs normally while in a Nether Portal |
| Rotation | Changes/locks your yaw and pitch |

### Movement (9)

| Module | What it does |
|---|---|
| AFK Vanilla Fly | Hands-off elytra cruise: locks altitude, smooth pitch, timed rockets (from Jeff by miles352) |
| Control Fly | Controlled elytra flight, Vanilla/Packet modes (stock Meteor mode logic, GPL-3.0), WASD/jump/sneak steering, chestplate fake-fly (from Jeff by miles352) |
| Elytra Fly | Bounce elytra flight with motion-Y boost, Baritone highway obstacle passer + portal-trap avoidance, chestplate fake-fly (ElytraFlyPlusPlus behavior from Jeff by miles352; replaces stock ElytraFly) |
| No Jump Delay | Removes the delay between jumps (from Jeff by miles352) |
| Pitch 40 | Pitch40 elytra flight (stock Meteor mode logic, GPL-3.0) with Pitch40Util built in: auto-adjusting height bounds so you keep gaining height + auto-firework when velocity drops (from Jeff by miles352) |
| GUI Move | Allows you to perform various actions while in GUIs |
| Safe Walk | Prevents you from walking off blocks |
| Sneak | Sneaks for you |
| Sprint | Automatically sprints |

### Render (14)

| Module | What it does |
|---|---|
| Better Tooltips | Displays more useful tooltips for certain items |
| Camera Tweaks | Allows modification of the third person camera |
| ESP | Renders entities through walls — one module, sections below |
| ↳ Light | *Light Overlay* — shows blocks where mobs can spawn |
| ↳ Blocks | *Block ESP* (specified blocks through walls) + *Storage ESP* (specified storage blocks) |
| ↳ Entities | ESP's own entity settings |
| ↳ Items | *Item Highlight* — highlights selected items in GUIs |
| ↳ Chams | Tweaks rendering of entities |
| ↳ Nametags | Customizable nametags above players, items, and other entities |
| ↳ Wall Hack | Makes blocks translucent |
| Freecam | Allows the camera to move away from the player |
| Free Look | Allows more rotation options in third person |
| Fullbright | Lights up your world |
| Hand View | Alters the way items are rendered in your hands (+ eat-position slider) |
| Marker | Renders shapes — useful for large scale projects |
| ↳ Breadcrumbs | *Inside Marker* — displays a trail behind where you have walked |
| No Render | Disables certain animations or overlays from rendering |
| Pop Chams | Renders a ghost where players pop totem |
| Time Changer | Set a custom time |
| Tracers | Tracer lines to specified entities — thick, gradient, optional glow |
| Xray | Only renders specified blocks — good for mining |
| Zoom | Zooms your view |

### World (7)

| Module | What it does |
|---|---|
| Auto Sign | Automatically writes signs — the first sign's text will be used |
| Auto Smelter | Automatically smelts items from your inventory |
| Enderman Look | Either looks at all Endermen or prevents you from looking at them |
| Highway Builder | Automatically builds highways |
| Nuker | Breaks blocks around you |
| Spawn Proofer | Automatically spawnproofs unlit areas |
| Timer | Changes the speed of everything in your game |

### Misc (6)

| Module | What it does |
|---|---|
| Better Chat | Improves your chat experience in various ways |
| Inventory Tweaks | Various inventory related utilities |
| Notebot | Plays noteblocks |
| Packet Logger | Allows you to log certain packets |
| Sound Blocker | Cancels out selected sounds |
| Swarm | Control multiple instances of Meteor from one central host |

Full removed/merged list, deviations, and test checklist:
[README-BAILEY.md](README-BAILEY.md)

## Build

Requires **JDK 25**.

```
gradlew.bat build
```

The jar lands in `build\libs\` (the `meteor-client-*.jar` without `-sources`).
Drop it into a Fabric **26.3** instance with Fabric API.
Note: this is latest-Minecraft only — 1.21.4 addons won't load in it.

## Credit & license

All credit for Meteor Client goes to the
[Meteor Development](https://github.com/MeteorDevelopment) team and its
contributors — this is just a stripped-down personal fork. Licensed under
**GPL-3.0**, same as upstream; see [LICENSE](LICENSE).

---

## Upstream README

<p align="center">
<img src="https://meteorclient.com/icon.png" alt="meteor-client-logo" width="15%"/>
</p>

<h1 align="center">Meteor</h1>
<p align="center">A Minecraft Fabric Utility Mod for anarchy servers.</p>

<div align="center">
    <a href="https://discord.gg/bBGQZvd"><img src="https://img.shields.io/discord/689197705683140636?logo=discord" alt="Discord"/></a>
    <br>
    <img src="https://img.shields.io/github/last-commit/MeteorDevelopment/meteor-client" alt="GitHub last commit"/>
    <img src="https://img.shields.io/github/commit-activity/w/MeteorDevelopment/meteor-client" alt="GitHub commit activity"/>
    <img src="https://img.shields.io/github/contributors/MeteorDevelopment/meteor-client" alt="GitHub contributors"/>
    <br>
    <img src="https://img.shields.io/github/languages/code-size/MeteorDevelopment/meteor-client" alt="GitHub code size in bytes"/>
    <img src="https://img.shields.io/endpoint?url=https://ghloc.vercel.app/api/MeteorDevelopment/meteor-client/badge?filter=.java$&label=lines%20of%20code&color=blue" alt="GitHub lines of code"/>
</div>

## Usage

### Building
- Clone this repository
- Run `./gradlew build`

### Installation
Follow the [guide](https://meteorclient.com/faq/installation) on the wiki.

## Contributions
We will review and help with all reasonable pull requests as long as the guidelines below are met.

- The license header must be applied to all java source code files.
- IDE or system-related files should be added to the `.gitignore`, never committed in pull requests.
- In general, check existing code to make sure your code matches relatively close to the code already in the project.
- Favour readability over compactness.
- If you need help, check out the [Google Java Style Guide](https://google.github.io/styleguide/javaguide.html) for a reference.

## Bugs and Suggestions
Bug reports and suggestions should be made in this repo's [issue tracker](https://github.com/MeteorDevelopment/meteor-client/issues) using the templates provided.  
Please provide as much information as you can to best help us understand your issue and give a better chance of it being resolved.

## Donations
All of our work is completely free and non-profit (donations pay only for hosting costs), therefore we are very grateful for all donations made to support us in running our community.  
Donations can be made via our [website](https://meteorclient.com/donate) and the minimum amount to get donor benefits is €5.  
You will be rewarded with a role on our Discord server and a customisable in-game cape.  
⚠️ _Make sure to create a Meteor account and link your Discord and Minecraft accounts to fully experience your rewards._ ⚠️

## Credits
[Cabaletta](https://github.com/cabaletta) and [WagYourTail](https://github.com/wagyourtail) for [Baritone](https://github.com/cabaletta/baritone)  
The [Fabric Team](https://github.com/FabricMC) for [Fabric](https://github.com/FabricMC/fabric-loader) and [Yarn](https://github.com/FabricMC/yarn)

## Licensing
This project is licensed under the [GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.en.html). 

If you use **ANY** code from the source:
- You must disclose the source code of your modified work and the source code you took from this project. This means you are not allowed to use code from this project (even partially) in a closed-source and/or obfuscated application.
- You must state clearly and obviously to all end users that you are using code from this project.
- Your application must also be licensed under the same license.

*If you have any other questions, check our [FAQ](https://meteorclient.com/faq) or ask in our [Discord](https://meteorclient.com/discord) server.*
