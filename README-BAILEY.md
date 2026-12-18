# Bailey's Meteor fork — 49 modules

Fork of latest Meteor Client master (commit `3407b83`, Minecraft **26.3**,
Fabric Loader 0.19.5, Fabric API 0.162.0+26.3), stripped to the modules
Bailey picked on 2026-12-18. Original Meteor GUI, categories/tabs, and HUD are untouched. Bailey later
asked for a high-quality rendering upgrade, so the rendering backbone
below was added on top; no renames beyond the merges.

**Not compiled yet** — the build machine here doesn't have the RAM/JDK for
Gradle + Loom. First build happens on Bailey's PC; paste any errors back.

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
Kept 59, deleted 110, per Bailey's yes/no review (unlisted = no).
Deleted module files, their sole-purpose mixins, and the Wasp command is gone; references from kept code were cleaned up minimally
(e.g. KillAura's pause-on-CrystalAura setting, AutoEat's aura list,
HighwayBuilder's warnings about deleted modules, Swarm's infinity-miner
subcommand). One unregistered upstream file (AntiAnchor) was also deleted.

### Merged: 59 registered → 49 visible in the GUI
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
- **ElytraFly chest swap:** Chest Swap was deleted, so its swap was inlined
  into ElytraFly (`swapChest()`): toggling ElytraFly still swaps
  chestplate ↔ elytra per the existing `chest-swap` setting.
- **Block outline:** deleting Block Selection removed its highlighted-hit
  outline hook in `LevelRendererMixin`; block outline falls back to
  vanilla/NoRender handling.
- **NameProtect gone:** Nametags and the multiplayer screen now show the raw
  username.
- Language entries for deleted modules may still exist in lang files;
  harmless leftovers.
- Registered/internal module count is 59; visible GUI count is 49.
- **Auto Log** added back 2026-12-18 at Bailey's request (Combat, original
  position). Its `toggle-auto-reconnect` setting was removed because
  Auto Reconnect was deleted per picks; everything else is upstream.

## Test checklist (first run on Bailey's PC)

- [ ] `gradlew.bat build` finishes; paste errors back if not.
- [ ] Game launches on Fabric 26.3 with the jar + Fabric API.
- [ ] GUI opens (Right Shift); count visible modules = 49.
- [ ] ESP: toggle Light / Blocks / storage / Items / Chams / Nametags /
      Wall Hack sections on and off while ESP is on; settings change things.
- [ ] Tracers and Xray work as their own modules.
- [ ] Offhand + Auto Totem section; Auto Mend + Auto EXP section;
      Marker + Breadcrumbs section.
- [ ] Hand View eat-position: eat with main hand and offhand at -1, 0, 1;
      check with non-default hand position/scale/rotation.
- [ ] GUI theme settings: change scale, accent color, background opacity.
- [ ] ElytraFly chest swap on toggle (chestplate ↔ elytra both ways).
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
