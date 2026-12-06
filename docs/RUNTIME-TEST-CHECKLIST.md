# MergeClient Windows Runtime Test Checklist

Use this checklist on a graphical Windows 10/11 machine. Run every listed game version separately; each uses a different JAR. A build, metadata audit, launcher status message, or mixin-application log is not proof that an in-game feature works.

## Test record

Copy this block for each test run and attach the complete `logs/latest.log`, MergeClient `launch-latest.log`, crash report (if any), and screenshots. Redact account names and machine-specific paths before sharing logs.

```text
Date/time:
Tester:
Windows edition/build:
GPU and driver:
Display resolution / refresh:
Launcher installer SHA-256:
Game directory (isolated test directory):
Minecraft patch:
Bundled JAR SHA-256:
Installed JAR SHA-256:
Java runtime (expect Java 21):
Fabric Loader version:
Matching Fabric API version:
World type/seed:
Overall result: NOT RUN
Regression/crash notes:
```

## A. Installer and exact-artifact discovery

- [ ] Build the NSIS installer using the PowerShell commands in `README.md`; confirm the build succeeds without rebuilding any PvP JAR.
- [ ] Install to the default location or record the custom location. Confirm `MergeClient.exe` and `resources\pvp-mod\variants\` exist.
- [ ] Confirm exactly eleven `fabric-1.21.1.jar` through `fabric-1.21.11.jar` files are bundled.
- [ ] In Settings, choose a new disposable game directory (do not use a valuable existing profile/world).
- [ ] For each version below, select it in Versions and confirm PvP status reports a matching build.
- [ ] In the PvP page, install the PvP mod. Compare SHA-256 of the installed `mods\mergeclient-pvp-<version>.jar` with the matching bundled JAR. The hashes must match.
- [ ] Switch to another 1.21.x patch and repeat. Confirm the prior managed MergeClient JAR is moved to `mods\.mergeclient-disabled\`, the newly selected version alone remains active, and unrelated mods are untouched.
- [ ] Select an unsupported version (for example 26.1). Confirm the launcher does not claim that a MergeClient PvP build is available and does not activate a stale 1.21.x JAR.

For PowerShell hash comparison, set both paths for the selected patch:

```powershell
$version = "1.21.11"
$install = "$env:LOCALAPPDATA\Programs\MergeClient"
$gameDir = "C:\MergeClient-Test"
$bundled = Join-Path $install "resources\pvp-mod\variants\fabric-$version.jar"
$installed = Join-Path $gameDir "mods\mergeclient-pvp-$version.jar"
$sourceHash = (Get-FileHash $bundled -Algorithm SHA256).Hash
$installedHash = (Get-FileHash $installed -Algorithm SHA256).Hash
if ($sourceHash -ne $installedHash) { throw "Installed JAR does not match the $version bundle." }
"PASS: installed $version JAR matches the bundled JAR ($sourceHash)"
```

Expected: the command prints `PASS` and the same SHA-256 for both files. Update the version and install path for each row.

## B. Per-version launch and feature matrix

For each exact patch, use the matching Java 21 Fabric profile and API, create/open a disposable single-player world, and complete every feature check in section C. Record `PASS`, `FAIL`, or `NOT RUN`; do not infer a pass from another patch.

| Minecraft | Correct JAR discovered | Clean game startup | Features in C | Logs/screenshots saved | Result |
|---|---|---|---|---|---|
| 1.21.1 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.2 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.3 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.4 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.5 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.6 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.7 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.8 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.9 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.10 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |
| 1.21.11 | NOT RUN | NOT RUN | NOT RUN | NOT RUN | NOT RUN |

## C. Feature checks (complete for every row in B)

- [ ] **Startup/mixins:** reach the title screen and enter a world; check `latest.log` for missing mixin targets, failed injections, missing classes/resources, shader compile errors, or repeated rendering exceptions. Save the log.
- [ ] **Custom GUI:** press Right Shift; confirm the MergeClient menu opens, renders correctly, responds to mouse/keyboard input, and closes. Reopen it and verify state remains coherent.
- [ ] **PvP HUD:** check keystrokes, CPS, FPS, ping, coordinates, direction, armor durability, potion effects, combo/target readouts, and crosshair. Verify values update; toggle widgets and test available anchor/scale controls.
- [ ] **HUD/editor persistence:** change a HUD setting, leave and re-enter the world, then restart Minecraft; record whether the setting persists as intended.
- [ ] **Waypoints:** create a named waypoint at the current location, move away, and check its distance/directional indicator. Re-enter the world and confirm save/load, edit, and removal behavior.
- [ ] **Freelook:** activate and move the camera while confirming the player movement/body direction remains unchanged; release/reset and confirm camera orientation returns without a stuck state.
- [ ] **Zoom:** activate/release repeatedly while moving and using the mouse; confirm magnification and return behavior are smooth and do not leave sensitivity/FOV altered.
- [ ] **Fullbright:** toggle in a dark area and confirm visibility changes; toggle off and verify original lighting returns without persistent gamma/render-state changes.
- [ ] **Motion blur:** test stationary view, slow pan, and fast pan; toggle off/on and check for shader errors, stale frames, resource leaks, visual corruption, and FPS impact. The 1.21.6–1.21.11 path uses a different GPU post-effect pipeline and must be checked independently.
- [ ] **Keybinds:** verify each existing default keybind, change at least one keybind, test it in-game, restart, and verify there are no duplicate/conflicting bindings or stuck-key states.
- [ ] **Player rendering:** inspect first- and third-person view, player skin/model, hand/item use, armor, and other visible players where available. Check for missing textures, incorrect arm/hand transforms, rendering glitches, and crashes.
- [ ] **World/menu transitions:** return to title screen and re-enter the world; repeat GUI/HUD opening and visual toggles. Exit normally and verify the client closes without a crash report.

## D. Actual results (maintained separately from static checks)

| Evidence type | Current status |
|---|---|
| JAR metadata, bytecode, declared resources and mixin classes | Structurally audited for all 11 variants; not gameplay certification |
| Launcher unit tests | Pass (includes exact variant selection, no neighboring-version fallback, and copy/disable behavior) |
| Installed Windows NSIS application | Not tested; installer not yet built on Windows |
| Gameplay/features on graphical Windows | Not tested |
| 1.21.5 headless launch attempt | Fabric and MergeClient loaded and three mixins applied; GLFW stopped before renderer/world startup because the host has no display |

Do not change the result labels above unless test evidence is recorded. Keep each patch's results separate; a pass on one version does not certify the other ten.
