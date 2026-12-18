<p align="center">
<img src="https://meteorclient.com/icon.png" alt="meteor-client-logo" width="15%"/>
</p>

<h1 align="center">Bailey's Meteor — 49 Modules</h1>
<p align="center">Latest Meteor Client, stripped down to just the modules Bailey actually uses.</p>

<div align="center">
    <img src="https://img.shields.io/badge/Minecraft-26.3-blue" alt="Minecraft 26.3"/>
    <img src="https://img.shields.io/badge/modules-49-purple" alt="49 modules"/>
    <img src="https://img.shields.io/badge/license-GPL--3.0-green" alt="GPL-3.0"/>
    <img src="https://img.shields.io/badge/fork%20of-Meteor%20Client-orange" alt="Fork of Meteor Client"/>
</div>

## What this fork is

A personal fork of [Meteor Client](https://github.com/MeteorDevelopment/meteor-client)
(latest master, Minecraft **26.3**), cut from 169 modules down to the **49**
Bailey picked. Everything else is untouched: original Meteor GUI look,
categories, and HUD — no reskin, just Meteor's own theme settings for
customizing colors, opacity, and scale.

**Merges** (children live as sections inside the parent module):

- **ESP** — Light (Light Overlay), Blocks (Block ESP + Storage ESP),
  Entities (ESP itself), Items (Item Highlight), Chams, Nametags, Wall Hack
- **Offhand** — includes Auto Totem
- **Auto Mend** — includes Auto EXP
- **Marker** — includes Breadcrumbs
- **Tracers** and **Xray** stay as their own modules

**Extra:** Hand View gets an `eat-position` slider — 0 eats at screen
center, slide left/right from there (mirrored for offhand), with all the
normal hand position/scale/rotation settings still applied.

Full removed/merged list, deviations, and test checklist:
[README-BAILEY.md](README-BAILEY.md)

## Build

Requires **JDK 25**.

```
gradlew.bat build
```

Jar lands in `build\libs\`. Drop it into a Fabric 26.3 instance with
Fabric API. Note: 1.21.4 addons won't load in this latest-version client.

## Credit & license

All credit for Meteor Client goes to the
[Meteor Development](https://github.com/MeteorDevelopment) team and its
contributors — this is just a stripped-down personal fork. Licensed under
**GPL-3.0**, same as upstream; see [LICENSE](LICENSE). Upstream README
preserved below.

---