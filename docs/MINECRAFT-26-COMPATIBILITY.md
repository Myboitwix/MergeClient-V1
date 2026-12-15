# Minecraft 26.x compatibility report

Status checked: 2026-12-15

## Build matrix

Each Minecraft version is compiled independently from its own source adapter
using official Mojang names. Java 25.0.5 and the Gradle 9.8.2 wrapper were used.

| Minecraft | Java | Gradle | Loom | Fabric Loader | Fabric API | Build/JAR |
| --- | --- | --- | --- | --- | --- | --- |
| 26.1 | 25 | 9.8.2 | 1.19.7 | 0.20.1 | 0.155.5+26.1.2 | PASS |
| 26.2 | 25 | 9.8.2 | 1.19.7 | 0.20.1 | 0.161.2+26.2 | PASS |
| 26.3 | 25 | 9.8.2 | 1.19.7 | 0.20.1 | 0.169.4+26.3 | PASS |

Generated launcher artifacts:

- `pvp-mod/variants/fabric-26.1.jar`
- `pvp-mod/variants/fabric-26.2.jar`
- `pvp-mod/variants/fabric-26.3.jar`

For each target, Gradle `build` compiled 26 Java 25 classes. The staging
validator checked the exact Minecraft, Loader (minimum 0.20.1), and Java
metadata, required classes, mixin configuration and classes, exact-version
initializer marker, custom fonts/language resources, and rejected the old
1.21 `PostFx` class/shader and remapped `MinecraftClient` class. These are
archive/build checks, not proof that the client loaded the mod successfully.

| Version | Version-specific compatibility adapter | Shared in-game features |
| --- | --- | --- |
| 26.1 | `Minecraft.setScreen`, `Gui` HUD mixin, 26.1 input/render signatures | Vanilla title screen with dedicated PvP button row, functional PvP menu/editor, globally scaled HUD, waypoints, zoom, freelook, fullbright, sprint, fonts/icons, saved settings |
| 26.2 | `Minecraft.gui` screen holder, `Hud` HUD mixin, 26.2 camera/input signatures | Same feature set |
| 26.3 | `Minecraft.gui` screen holder, `Hud` HUD mixin, 26.3 SDL/input/render signatures | Same feature set |

## Acceptance checklist

- [x] Independent compile and verified exact-version JAR for each requested
  release.
- [x] Exact launcher artifact selection/install and missing-artifact behavior
  checked automatically; no cross-version fallback.
- [x] All eleven 1.21.x JARs and exact Minecraft metadata rebuilt and checked.
- [x] Extra title-screen branding removed; vanilla navigation retained and PvP button placed in a dedicated row.
- [x] Global HUD scale defaults to 65%; saturation uses a thin marker outside vanilla hunger sprites.
- [x] Right Shift menu input uses the inverse of the rendered scale/entrance transform.
- [ ] Port and visually validate GPU-framegraph motion blur.
- [ ] Implement and visually validate an in-game custom player-avatar renderer.
- [ ] Launch each 26.x build in a graphical client; check startup, mixins,
  screens, world entry, rendering, keybinds, and settings round-trip.

## Implemented code

Separate source adapters are under `compatibility/26.1/java`,
`compatibility/26.2/java`, and `compatibility/26.3/java`; shared stable code is
under `compatibility/26-common/java`.

- **Title screen:** a `MergeTitleScreen` subclass keeps vanilla navigation,
  removes the extra MergeClient text label, and adds a centered PvP entry
  button in a dedicated row below the vanilla controls. The 26.1 adapter uses `Minecraft.setScreen`;
  26.2/26.3 use the newer `Minecraft.gui` screen holder.
- **PvP menu and HUD editor:** menu tabs, settings, waypoint manager, and
  draggable HUD positions. Menu hit-testing reverses the same scale and
  entrance translation used for rendering; editor controls are aligned to
  their visible bounds.
- **HUD:** FPS, ping, coordinates, direction, keystrokes, armor, potion
  effects, actual equipped armor icons and durability values, a single-pixel
  gold saturation marker beneath vanilla hunger sprites, CPS, duplicate-safe
  combo, reach, custom crosshair, hit color, clock, and target information.
  The configurable global HUD scale defaults to 65% and applies to all
  modules; the editor reports effective scale.
- **Menu/editor:** responsive category wrapping, scrollable module cards,
  animated open/close transitions, draggable screen-bounded HUD positions,
  overlap avoidance, and a reset-position action.
- **Waypoints:** persisted markers, dimension filtering, distance labels,
  optional beam, and latest-death marker.
- **Camera/input:** zoom with smoothing and scroll adjustment, freelook,
  click tracking, key bindings, and toggle sprint.
- **Visual/settings resources:** fullbright via the 26.x lightmap render-state
  extractor, custom Inter fonts/icons, accent/HUD settings, and persisted
  properties. Settings read/write and malformed-value failures now log
  explicitly.

The launcher's version cards identify 26.1/26.2/26.3 as exact-version PvP
targets. Launcher routing selects only the matching artifact. Launch
preparation now stops with an explicit error if a recognized supported target
does not have its exact bundled JAR; it will not silently launch another PvP
variant. Fabric/API installation and artifact installation are selected for
the requested exact Minecraft version. An unrecognized version remains
vanilla-only; a recognized target without its required artifact fails before
launch.

## Incomplete features and technical blockers

- **Motion blur — not implemented or exposed in the 26.x menu.** The 1.21
  effect uses direct OpenGL framebuffer IDs, copies, and shader calls. The
  inspected 26.x renderer uses GPU-backed `RenderTarget`s and `PostChain`
  frame-graph passes (`PostChain.addToFrame`). A correct port needs a
  frame-graph post-chain with a managed previous-frame history target and
  correct ordering before HUD extraction; the old `PostFx` cannot safely be
  reused. No such adapter has been implemented or visually validated. The
  existing 1.21 effect and shader are unchanged.
- **Custom in-world player-model renderer — not implemented or exposed.**
  26.x dispatches player avatars through `AvatarRenderer` instances selected
  from `EntityRenderDispatcher`'s player-model map. Fabric's ordinary entity
  renderer registration does not replace these avatar renderers. A custom
  implementation would need a version-specific avatar renderer/model-state
  adapter that preserves skins, equipment, capes, and layers; replacing that
  dispatch without runtime testing risks breaking all player rendering.
  The launcher's 3D skin preview is not an in-game player-model feature.

## Verification results

Commands run:

- `node scripts/build-fabric-26-variants.js --only 26.1` and
  `--only 26.2,26.3` — **PASS**, 3/3 independent builds; all staged archives
  validated.
- `node scripts/build-fabric-variants.js` — **PASS**, 11/11 exact 1.21.x
  builds; all staged archives validated.
- `node --test test/combo-tracker.test.js test/pvp-visual-regressions.test.js`
  — **PASS**, 7 tests. Includes compiled Java combo logic, HUD and menu source
  regressions, and checks for the combo guard in all 14 rebuilt JARs.
- `npm test` — **PASS**, 81 tests, 0 failures.
- `npm run dist:win` — Windows packaging could not finish: Wine is not
  installed on this Linux host. `release/win-unpacked` was created and
  verified to contain all fourteen exact-version JARs and the Inter font
  assets in `app.asar`; the requested NSIS installer was not produced.
- Runtime environment check — graphical Minecraft play was not available;
  no in-game UI/rendering behavior is certified.
- The Windows installer has not been built or installed on this Linux host.
- `javap` checks against the cached Minecraft 26.1, 26.2, and 26.3 JARs —
  verified the named targets used by the mouse, camera/FOV, entity-turn,
  renderer, HUD, lightmap, and title-screen mixins exist with the expected
  target-version classes/methods.
- Runtime environment check — **no graphical runtime available**: neither
  `DISPLAY` nor `WAYLAND_DISPLAY` is set, and `Xvfb`/`xvfb-run` are absent.
  Minecraft was **not launched in-game** on any of the three versions;
  startup, mixin application, rendering, settings round-trip, and feature
  behavior remain unverified in a live client.
- Java/Mixin compatibility check — the resolved Fabric Mixin 0.8.7 exposes
  `JAVA_25`, matching the compiled class version and descriptor.

All fourteen exact-version artifacts are present: eleven 1.21.x and three
26.x. Every artifact was rebuilt and validated against its matching game
version and contains the combo guard class.

## Windows runtime test instructions

1. Install a 64-bit Java 25 runtime and verify in Command Prompt:

   ```bat
   java --version
   ```

2. From the project folder, install Node dependencies and run the automated
   checks/build:

   ```bat
   cd C:\path\to\MergeClient-V1
   npm ci
   npm test
   npm run build:pvp-26
   ```

   The build creates/validates the three JARs listed above. For a Windows
   launcher package, run `npm run dist:win`; alternatively use `npm start`
   from the project folder.

3. In MergeClient, use a separate game directory for each release, select
   exactly **26.1**, **26.2**, or **26.3**, and click **Play**. The launcher
   installs the matching Fabric profile, Fabric API, and exact MergeClient
   JAR. Confirm the selected directory's `mods` folder contains exactly the
   matching `mergeclient-pvp-fabric-26.x.jar` and not another MergeClient
   variant.

4. For each release, check the branded title screen and its MergeClient PvP
   button; enter a local world; open the PvP menu with **Right Shift**; check
   the HUD/editor and waypoints; test **Z** zoom, **Left Alt** freelook, **B**
   fullbright, click tracking, and settings across a restart. The settings
   file is `<game directory>\config\mergeclient-pvp.properties`.

5. Inspect `<game directory>\logs\latest.log` for Fabric/mixin/render errors.
   Also inspect `<Electron user data>\MergeClient\logs\launch-latest.log` for
   launcher diagnostics. Repeat the test independently for all three versions.
   Motion blur and custom in-world player models are not expected to appear.
