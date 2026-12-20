# Bailey's Meteor fork — 50 modules

Fork of latest Meteor Client master (commit `3407b83`, Minecraft **26.3**,
Fabric Loader 0.19.5, Fabric API 0.162.0+26.3), stripped to the modules
Bailey picked on 2026-12-18. Original Meteor GUI, categories/tabs, and HUD are untouched. Bailey later
asked for a high-quality rendering upgrade, so the rendering backbone
below was added on top; no renames beyond the merges.

**Compiles** — `gradlew build` succeeds on JDK 25 (verified 2026-12-19,
after fixing three leftover compile errors). Not yet tested in-game; see the
test checklist below.

## Build (Windows)

1. Install **JDK 25** (this Meteor version requires it — see
   `gradle/libs.versions.toml`, `jdk = "25"`).
2. Unzip / clone this repo, open a terminal in the folder.
3. Run:
   ```
   gradlew.bat build
   ```
4. The mod jar lands in `build\libs\` (the `meteor-client-*.jar` without
   `-sources` in the name).
5. Put it in the `mods` folder of a Fabric **26.3** instance with Fabric API.

Note: this is latest-Minecraft only. Bailey's 1.21.4 addons (BepHax,
Stardust, Jeff, Bayware) and Base Brain will **not** load in this client.

## What changed

### Removed: 110 of 169 modules
Kept 59 from Bailey's yes/no review (unlisted = no), plus AFK Vanilla Fly, No Jump Delay, Control Fly and Pitch 40 added later = 63 registered, 53 visible.
Deleted module files, their sole-purpose mixins, and the Wasp command is gone; references from kept code were cleaned up minimally
(e.g. KillAura's pause-on-CrystalAura setting, AutoEat's aura list,
HighwayBuilder's warnings about deleted modules, Swarm's infinity-miner
subcommand). One unregistered upstream file (AntiAnchor) was also deleted.

### Merged: 63 registered → 53 visible in the GUI
Merges are surface-level on purpose: the child modules still exist and work
internally (so mixins and cross-module calls keep working), but they're
hidden from the GUI list/search/favorites. Each child gets a toggle plus its
settings as a section inside the parent. Turning the parent on enables the
children whose toggle is on; turning it off disables them. Flipping a child
toggle while the parent is on takes effect immediately.

- **ESP** = ESP (its own General/Colors settings are the Entities part) +
  - Light section → Light Overlay
  - Blocks section → Block ESP (`blocks` toggle) + Storage ESP (`storage` toggle)
  - Items section → Item Highlight
  - Chams, Nametags, Wall Hack sections
- **Tracers** and **Xray** stay separate modules, per Bailey.
- **Offhand** contains Auto Totem (Auto Totem section).
- **Auto Mend** contains Auto EXP (Auto EXP section).
- **Marker** contains Breadcrumbs (Breadcrumbs section).

Known quirk: merged child settings are the same setting objects shown in two
places internally, so they may serialize under both parent and child in the
config. Harmless, but watch for it if settings ever look duplicated/reset.

### Hand View: eat-position slider
New `eat-position` slider in Hand View (-1 to 1, default 0).
0 = item eats at center of screen (vanilla). Positive moves the eat/drink
animation toward the hand's side, negative toward the other side; mirrored
for the offhand. It shifts after the vanilla eat transform, so all existing
Hand View position/scale/rotation settings still apply on top. Does nothing
while `disable-eating-animation` is on.

### GUI customization (no reskin)
Meteor's original look stays. Customization already exists in the theme
settings — GUI scale, accent/checkbox/plus/minus/favorite colors, text
colors, background colors (with alpha = opacity), module background,
outline, separator, scrollbar, slider, and Starscript colors
(`MeteorGuiTheme`). No code change was needed, so none was made.
**Deviation:** no GUI blur setting — Meteor's Blur module was deleted per
Bailey's picks and adding blur would mean touching rendering, which the
gameplan said not to do. Ask if you want it back.

### Rendering backbone (added 2026-12-18 at Bailey's request)
Original implementation, built on Meteor's existing framebuffer
post-process infrastructure (the ESP/storage outline shader already
rendered entities/storage into an off-screen target and composited an
outline back). Not a module — settings live in **Config -> Rendering**:

- `render-quality` — Off / Low / Medium / High (default High).
  Off restores stock Meteor rendering. Lower presets cap the outline
  shader's search radius (Low 2px, Medium 4px) as a performance
  safeguard; with an Iris shader pack active the radius is capped at 4px.
- `glow-softness` — smooth (smoothstep) glow falloff in the outline
  shader, plus distance-weighted colour blending where outlines overlap.
- `gradient-fills` + `gradient-strength` — brighter-top / darker-bottom
  gradient on box fills (ESP, Storage ESP, Block ESP, Marker — everything
  drawn through the shared `Renderer3D.boxSides`/`quadVertical`) and on
  the outline shader's fill.
- `near-opacity` / `far-opacity` — ESP and Storage ESP distance fade:
  nearby highlights fade down toward near-opacity, distant ones stay at
  far-opacity, smoothly across each module's existing fade-distance.

- **Tracers** (separate module, on the backbone): camera-facing thick
  lines with adjustable `line-width` (approx. screen pixels, 1 = stock),
  `gradient` fade along the line (segmented per quality preset),
  `glow` + `glow-strength` halo, `through-walls` toggle (off = depth-
  tested, only visible part shows), and near/far distance opacity over
  its `fade-distance`. Anti-aliased core line stays on top. Render
  quality Off = stock thin tracer.
Already in stock Meteor, verified in code: line smoothing on the world
line pipelines (`withLineSmooth()`), so ESP/tracer lines are anti-aliased
without changes. Deferred (next phase, needs a compile/test loop first):
true resolution-scaled post-process, multi-pass blur bloom, and thick
camera-facing lines — the hook points are `PostProcessShader`
(framebuffer + composite), `MeteorRenderPipelines.POST_OUTLINE`, and
`Renderer3D.line/boxLines`.

### Other small deviations / notes
- **Elytra Fly replaced (2026-12-18):** stock Meteor ElytraFly (Vanilla/Packet/Pitch40/Bounce modes) was removed at Bailey's request and replaced with an original reimplementation of Jeff's ElytraFlyPlusPlus behavior (miles352; Jeff has no license file, credited): bounce + motion-Y boost/tunnel bounce, pitch/yaw lock, Baritone highway obstacle passer with portal-trap avoidance (needs Baritone loaded; warns and runs bounce-only without it), chestplate fake-fly, and `toggle-elytra` chest swap (swap inlined, Chest Swap module stays deleted). Pose/glide mixins now key off fake-fly; bounce landing recast kept.
- **No Jump Delay added (2026-12-18):** Jeff's module, original reimplementation; zeroes the jump cooldown each tick via the existing `LivingEntityAccessor`.
- **Block outline:** deleting Block Selection removed its highlighted-hit
  outline hook in `LevelRendererMixin`; block outline falls back to
  vanilla/NoRender handling.
- **NameProtect gone:** Nametags and the multiplayer screen now show the raw
  username.
- Language entries for deleted modules may still exist in lang files;
  harmless leftovers.
- Registered/internal module count is 63; visible GUI count is 53.
- **Auto Log** added back 2026-12-18 at Bailey's request (Combat, original
  position). Its `toggle-auto-reconnect` setting was removed because
  Auto Reconnect was deleted per picks; everything else is upstream.

AFK Vanilla Fly: behavior from Jeff (miles352/meteor-stashhunting-addon) AFKVanillaFly; no license file in that repo, so reimplemented originally here with credit.

## Modules (50)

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
| AFK Vanilla Fly | Hands-off elytra cruise: locks altitude, smooth pitch, timed rockets (behavior from Jeff by miles352; original reimplementation, Jeff has no license file) |
| Control Fly | Controlled elytra flight, Vanilla/Packet modes (stock Meteor mode logic, GPL-3.0), WASD/jump/sneak steering, chestplate fake-fly (from Jeff by miles352) |
| Elytra Fly | Bounce elytra flight with motion-Y boost, Baritone highway obstacle passer + portal-trap avoidance, chestplate fake-fly (ElytraFlyPlusPlus behavior from Jeff by miles352; replaces stock ElytraFly); original reimplementation, Jeff has no license file |
| No Jump Delay | Removes the delay between jumps (behavior from Jeff by miles352; original reimplementation) |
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

## Test checklist (first run on Bailey's PC)

- [ ] `gradlew.bat build` finishes; paste errors back if not.
- [ ] Game launches on Fabric 26.3 with the jar + Fabric API.
- [ ] GUI opens (Right Shift); count visible modules = 53.
- [ ] ESP: toggle Light / Blocks / storage / Items / Chams / Nametags /
      Wall Hack sections on and off while ESP is on; settings change things.
- [ ] Tracers and Xray work as their own modules.
- [ ] Offhand + Auto Totem section; Auto Mend + Auto EXP section;
      Marker + Breadcrumbs section.
- [ ] Hand View eat-position: eat with main hand and offhand at -1, 0, 1;
      check with non-default hand position/scale/rotation.
- [ ] GUI theme settings: change scale, accent color, background opacity.
- [ ] Elytra Fly: bounce on a highway, motion-Y boost, pitch/yaw lock; obstacle passer with Baritone loaded; chestplate fake-fly with elytra in hotbar; toggle-elytra swap both ways.
- [ ] No Jump Delay: hold jump, continuous bouncing with no pause.
- [ ] HighwayBuilder, Swarm command (`.swarm`), Notebot, Packet Logger.
- [ ] KillAura, AutoEat, AutoArmor, AutoTool still behave.
- [ ] Auto Log disconnects at set health / on totem pop (test in singleplayer first).
- [ ] Rendering: ESP in Shader mode — glow looks smooth, not stepped;
      compare render-quality Off vs High.
- [ ] Rendering: ESP Box mode + Storage ESP — gradient fill visible,
      nearby boxes fainter than distant ones (near/far opacity sliders).
- [ ] Rendering: Tracers line-width/gradient/glow/through-walls on/off.
- [ ] Rendering: FPS with many entities at High vs Low; Iris shader pack
      on/off if used.


- **Control Fly added (2026-12-18):** new Movement module with Vanilla/Packet modes adapted from stock Meteor ElytraFly mode logic (GPL-3.0, upstream 3407b83): WASD/jump/sneak steering, horizontal/vertical speed, acceleration (Vanilla), fall multiplier, auto-take-off, stop-in-water, no-unloaded-chunks, chestplate fake-fly + toggle-elytra. Jeff has no control/vanilla/packet fly module — only chestplate fake-fly inside ElytraFlyPlusPlus; that fake-fly logic now lives in shared `utils/player/FakeFly.java` used by both Elytra Fly and Control Fly (original reimplementation, credited to miles352). Turning Control Fly on disables Elytra Fly / AFK Vanilla Fly so they don't fight. Pose/glide mixins check fake-fly on either module.
- [ ] Control Fly: Vanilla steering + acceleration; Packet steering; chestplate fake-fly in both modes; auto-take-off; conflict auto-disable of Elytra Fly/AFK Vanilla Fly.

- **Pitch 40 added (2026-12-18):** one Movement module combining stock Meteor Pitch40 (GPL-3.0, upstream 3407b83: pitch oscillation 37.72°/-54.77° between `pitch40-lower-bounds`/`pitch40-upper-bounds`, rotate speeds up/down) with Jeff's Pitch40Util behavior (miles352; no license file, original reimplementation, credited): `auto-adjust-bounds` re-anchors bounds at climb apex / after falling below lower bound (`bound-gap` 60) so height keeps increasing, `auto-firework` fires a rocket (hotbar refill included) when upward velocity drops below `velocity-threshold` while pitched up, with `cooldown-ticks`. Turning Pitch 40 on disables Elytra Fly / Control Fly / AFK Vanilla Fly, and vice versa.
- [ ] Pitch 40: oscillation gains height over several cycles with auto-adjust-bounds on; auto-firework triggers on velocity loss; manual bounds mode validation; conflict auto-disable both ways.
