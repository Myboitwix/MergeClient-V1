# MergeClient 1.1.15 — source update

Date: 2026-12-23  
Base: user-supplied `MergeClient-latest.zip` (December 20 source)

## Changes in this source package

- Removed the dedicated PvP page from the launcher navigation. The existing Play button and its launch handler were left in place.
- Added a one-time settings migration that enables the MergeClient PvP mod for existing installs and first-run defaults. Later manual OFF choices are preserved.
- Added held-food saturation prediction for the main-hand or off-hand food item. The prediction applies vanilla hunger/saturation caps and renders the gold food-icon overlay in all supported source ports.
- Replaced the old screen-wide Hit Color flash with a mixin that temporarily tints the actual last-hit living entity outline using the selected color.
- Removed the `HUD STUDIO` label. The 1.21 editor keeps its inspector docked right; HUD elements default to a separate left-side column and stack vertically, including newly enabled elements. A one-time position migration removes old saved positions that caused the top-left pile-up. Dragging, pointer offset, bounds clamping and persistence remain wired.
- Rebuilt the Keystrokes HUD to the conventional WASD / SPACE / LMB / RMB arrangement, with live pressed states and CPS counters.
- Retained the established dark two-column Right Shift menu, theme picker, and DPI-matched text/icon rendering; the account switcher is available from Settings.
- Added an in-game account selector for all supported Minecraft source ports. It selects a saved launcher account for the **next launch**. The launcher validates the request against saved accounts; Microsoft tokens remain in Electron safe storage and are never copied into the game directory. A running Microsoft session is not hot-swapped.
- Bumped launcher/mod source version to 1.1.15.

## Verification

- `npm test`: **114 passed, 0 failed**.
- `node --check` passed for `src/main.js`, `src/preload.js`, `src/renderer.js`, and `src/in-game-account-bridge.js`.
- Added regression tests for entity Hit Color wiring, all-port account-switcher wiring, non-overlapping HUD defaults, launcher PvP navigation removal, and preservation of the Play action.
- Confirmed the launcher Play button markup and `window.merge.launch(...)` action were not changed by the navigation removal.

## Not built or runtime-verified here

- The Minecraft Gradle build could not download Gradle 9.8.2 because this environment could not resolve `services.gradle.org`. Therefore this source update does **not** include newly compiled Minecraft JARs or a new Windows installer.
- The fourteen existing JARs under `pvp-mod/variants` are the artifacts inherited from the uploaded source archive; they have **not** been regenerated from these 1.1.15 Java sources.
- The visual behavior still needs a real graphical Minecraft test, especially the saturation overlay appearance, outline tint on mobs/players, HUD drag/save after relaunch, Right Shift readability, and account selection through a full launcher relaunch.

This is an updated source package and patch, not a verified Windows release. Build the updated JAR matrix and Windows installer through the project's Windows/GitHub Actions build workflow before distributing it.
