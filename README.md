# MergeClient 1.1.15

## 1.1.15 source update status — 2026-12-23

This source package includes the December 23 HUD, saturation, Hit Color, Keystrokes,
launcher navigation, PvP-default, Right Shift retention, and in-game account-selector
changes. See [UPDATE-2026-12-23-FINAL.md](./UPDATE-2026-12-23-FINAL.md) for the complete
change and verification record.

`npm test` passes **114/114** and the launcher JavaScript syntax checks pass. The updated
Minecraft Java sources have **not** been compiled in this environment: Gradle 9.8.2
could not be downloaded because `services.gradle.org` was unreachable. The fourteen JARs
currently in `pvp-mod/variants` are carried forward from the uploaded source and have not
been regenerated from the 1.1.15 sources. No new Windows installer was built. Compile the
updated JAR matrix and package the Windows installer through the project's GitHub Actions
workflow before distributing this version. A graphical Minecraft smoke test is still
required for visual/runtime confirmation.

Existing launcher pages and user settings are retained unless called out in the update record.

MergeClient launcher based on the supplied 0.9.0 source. Existing launcher pages and user settings are retained.

## PvP compatibility architecture

The launcher resolves the exact selected Minecraft patch and looks for its matching mod artifact. It never reuses an unrelated MergeClient JAR. For supported 1.21.x releases, the package contains one exact JAR per game patch (`fabric-1.21.1.jar` through `fabric-1.21.11.jar`); 26.1, 26.2, and 26.3 each have a separate exact-version port. Every JAR pins its Minecraft version in metadata.

When one of these versions is launched, MergeClient automatically:
- selects the matching MergeClient PvP artifact;
- installs/uses a Fabric Loader profile for that exact Minecraft version;
- downloads the Fabric API release for that exact version;
- moves other active Fabric API releases into `.mergeclient-disabled/fabric-api`;
- moves other MergeClient PvP JARs into `.mergeclient-disabled` before activating the chosen variant.

### Build matrix status

| Minecraft | Runtime Java | PvP status |
|---|---:|---|
| 1.21.1–1.21.5 | 21 | Exact JARs built and metadata/bytecode checked; gameplay still needs in-game validation |
| 1.21.6–1.21.11 | 21 | Exact JARs built with GPU-backed motion-blur compatibility; rendering and gameplay still need in-game validation |
| 26.1 | 25 | Separate Mojang-mapped exact JAR built; gameplay still needs in-game validation |
| 26.2 | 25 | Separate render-backend/Vulkan-safe exact JAR built; gameplay still needs in-game validation |
| 26.3 | 25 | Separate SDL input exact JAR built; gameplay still needs in-game validation |
| 1.8.9 | 8 | Separate Legacy Fabric/Forge port required |

The 26.x targets use a different, unobfuscated Minecraft toolchain and API surface. Minecraft 26.2 introduces a switchable Vulkan backend; 26.3 changes the input stack to SDL. The existing mod uses Yarn-mapped 1.21 classes, direct OpenGL/LWJGL calls, and GLFW-era mouse hooks, so assigning it a broad version range would be unsafe. Minecraft 1.8.9 is old enough to require its own mod loader and a separate implementation.

**Important:** all eleven exact 1.21.x JARs and all three exact 26.x JARs exist in `pvp-mod/variants` and passed build-time verification. This does not certify runtime mixin application or gameplay features. Minecraft 1.8.9 remains unsupported until its separate port is implemented.

## Build the Windows installer from existing artifacts

The installer-only procedure does not rebuild or alter the fourteen PvP JARs. It requires Node.js 20 or newer and network access to install the locked npm dependencies; Java and Gradle are not required when using the existing JARs. Start from a clean checkout that contains all eleven 1.21.x JARs and all three 26.x JARs in `pvp-mod/variants`.

In PowerShell:

```powershell
Set-Location C:\path\to\MergeClient-1.0.0
node --version
npm --version
if ([int]((npm --version).Split('.')[0]) -ge 11) { npm install-scripts approve electron --allow-scripts-pin }
npm ci
npm test
npm run dist:win
```

Alternatively, run the checked-in Windows procedure:

```powershell
.\BUILD-WINDOWS.bat
```

Expected results:
- `node --version` prints `v20.x` or newer.
- With npm 11, approving the pinned Electron install script allows Electron's postinstall to fetch the runtime that the launcher package needs.
- `npm test` exits 0.
- Electron Builder creates `release\MergeClient-Setup-1.1.15.exe` and `release\win-unpacked\`.
- `release\win-unpacked\resources\pvp-mod\variants\` contains all fourteen exact-version JARs.

`BUILD-WINDOWS.bat` performs the same clean install, preflight, tests, NSIS packaging, and output checks. It fails instead of building if an exact JAR or the project npm lockfile is missing. Do not run `BUILD-ALL.bat` for an installer-only rebuild: that script recompiles the mod matrix.

Install the generated NSIS executable on a Windows machine, then verify the installed resource copy:

```powershell
$install = "$env:LOCALAPPDATA\Programs\MergeClient"
Test-Path "$install\MergeClient.exe"
$bundled = Get-ChildItem "$install\resources\pvp-mod\variants" -Filter "fabric-1.21.*.jar"
$bundled.Count
```

Expected: `Test-Path` is `True` and the total JAR count is `14` (eleven 1.21.x and three 26.x builds). If a different install directory was selected in the installer, set `$install` to that directory. The launcher obtains bundled variants from Electron's `process.resourcesPath`; the source checkout uses its project root instead. Automated tests cover exact variant selection, missing-version non-fallback, and copying the chosen JAR while preserving unrelated mods. This does not replace the installed-app/manual checks below.

Start the installed launcher with `Start-Process "$install\MergeClient.exe"`. Select each supported Minecraft version in the Versions page: the PvP page should report a matching build for all fourteen packaged versions. In a disposable game directory, click **Install PvP mod** for each version, then compare the installed JAR hash with the bundled file as shown in [RUNTIME-TEST-CHECKLIST.md](./docs/RUNTIME-TEST-CHECKLIST.md).

The checked-in GitHub Actions workflow builds the NSIS installer on a Windows runner, verifies all fourteen rebuilt PvP JARs are packaged byte-for-byte, and uploads `MergeClient-Setup-1.1.15.exe` as the `mergeclient-windows-installer` artifact. The headless Linux development environment cannot perform in-game visual verification; successful builds do not replace the manual checks below.

#### Windows download warnings and code signing

The Windows NSIS installer and `MergeClient.exe` must be Authenticode-signed
with a certificate issued to the actual publisher to establish publisher
identity. The current build does not have such a certificate: unsigned,
newly-distributed self-extracting installers can be flagged as unrecognized
or dangerous by browser reputation services and Windows SmartScreen. Signing
does not guarantee an immediate clean reputation or prevent every
false-positive detection; do not strip, wrap, or modify the executable to
evade scanning.

For CI signing, add these repository Actions secrets, obtained from the
organization's trusted code-signing certificate provider:

- `WINDOWS_CSC_LINK`: certificate file path or base64-encoded PFX.
- `WINDOWS_CSC_KEY_PASSWORD`: PFX password.

The Windows workflow passes these to Electron Builder and verifies
Authenticode signatures on both the installer and packaged launcher when the
certificate secret is present. Without the secrets, builds remain unsigned
and CI prints a warning. Never commit a certificate or password. If Google
Safe Browsing still blocks a correctly signed release, submit the exact
release URL and file hash through Google's false-positive reporting process;
do not ask users to disable browser or antivirus protections.

### Build the mod variants (separate operation)

For source rebuilds, Node.js 20+ and JDK 25 are required; the checked-in Gradle Wrapper supplies Gradle 9.8.2. Build one variant with `BUILD-PVP-ONE.bat 1.21.11`. `BUILD-ALL.bat` runs the full 1.21.x matrix and then packages the launcher.

## Build on Linux

Use the same Node.js and JDK versions, then run `./BUILD-PVP-ONE.sh 1.21.11` for one variant or `./BUILD-ALL.sh` for the full matrix and Linux AppImage packaging. Each build resolves exact per-version Yarn, Fabric Loader, and Fabric API metadata and publishes a JAR only after its metadata, mixins, and Java bytecode pass verification.

## Verification in this source package

- All eleven exact Minecraft 1.21.1–1.21.11 JARs were built individually. Each declares its exact Minecraft version, Fabric Loader `>=0.20.1`, Java `>=21`, and Fabric API `*`; the launcher resolves/downloads the matching API release, while the JAR metadata itself does not pin that API version. Each passed mixin configuration/class and Java 21 bytecode checks.
- Minecraft 1.21.11 used Yarn `1.21.11+build.6`, Fabric Loader `0.20.1`, and Fabric API `0.141.7+1.21.11`; its JAR has 22 Java 21 classes. The other versions resolved their exact matching dependencies during their builds.
- The JAR audit found all 43 source resources, all declared mixin classes, and no missing references to MergeClient's own classes in every artifact. No mixin config declares a refmap; production injection targets inspected in the JARs use intermediary names.
- Versions 1.21.6–1.21.11 use Minecraft's native post-effect pipeline and pooled GPU frame resources for motion blur. The source compiles and the shader is packaged, but runtime rendering is not certified.
- An actual Loom `runClient` attempt for Minecraft 1.21.5 loaded Fabric, MergeClient, and 55 mods. The EntityLook, InGameHud, and SimpleOption mixins were observed applying. Startup then failed at GLFW initialization (`0x1000E`, no supported platform) because this host has no display/Wayland/X server. No menu, world, render frame, or feature behavior was tested.
- **Runtime feature status:** PvP HUD, custom GUI, waypoints, freelook behavior, zoom behavior, fullbright behavior, motion blur, keybind behavior, and player rendering are all **not runtime-tested**. Mixin application during startup is not treated as feature validation.
- **Recommended smoke-test setup:** launch each exact built JAR with its matching Fabric API in an isolated offline game directory on a Windows desktop runner or Linux runner with Xvfb and Mesa OpenGL. Enable verbose Mixin logging/export, enter a deterministic single-player test world, and use a small client test companion (Fabric Client Game Test API) to open the GUI, invoke keybinds, inspect HUD/waypoint state, toggle visual options, and capture screenshots/logs. This harness has not yet been implemented.
- Launcher tests pass. Electron Builder prepared `release/win-unpacked` with all eleven external JARs using `--config.win.signAndEditExecutable=false` (executable signing/resource editing was skipped). The NSIS installer could not be completed on this Linux host because Wine is unavailable. No Linux AppImage has been built.
- The project-local npm lockfile supports clean `npm ci` installs; the pre-existing repository-root `package-lock.json` remains byte-for-byte unchanged. An earlier dependency audit reported 25 findings (7 moderate, 15 high, 3 critical); the lockfile pins that dependency tree but does not remediate those advisories.
- The runtime checklist is in [RUNTIME-TEST-CHECKLIST.md](./docs/RUNTIME-TEST-CHECKLIST.md). It distinguishes artifact/build checks from actual gameplay observations; all runtime feature checks remain untested until completed on a graphical machine.


### Rebuild one Minecraft 1.21.x variant

To build or rebuild an individual patch release, run (for example):

```bat
node scripts/build-fabric-variants.js --only 1.21.11
```

You can also pass multiple comma-separated versions, such as `--only 1.21.10,1.21.11`. The script resolves metadata for the selected release, builds it with the Gradle wrapper, and stages the JAR only after verification. It does not clean the Gradle build directory and does not replace other variants.


## MergeClient 1.1.0 launcher UI

- The home screen places Recent Activities in the right-hand panel.
- Server-session activity is timed from Minecraft client connection log events and finalized on disconnect or game exit. A launch request or time spent at the main menu is not counted as server playtime.
- Minecraft 1.21.1–1.21.11 are grouped under one expandable `1.21.x` version card. Selecting a patch still resolves that exact patch's PvP JAR.
- Historical patch notes are consolidated in `PATCH-NOTES.txt`.


## Automatic Windows updates

The installed Windows launcher checks the public GitHub Releases page for a newer stable version at startup. If one is available, it asks before downloading. The installer is verified against its published SHA-256 checksum and then started after the launcher closes. You can also use **Check for updates** from the system-tray menu.

The first updater-enabled build is version **1.1.1**. Users of older 1.1.0 installers must install 1.1.1 once manually; subsequent releases update from inside the launcher. To publish an update, bump `version` in `package.json` (and the matching top-level lockfile metadata), commit the change, and push a matching tag such as `v1.1.2`. The GitHub Actions workflow runs tests, builds the Windows NSIS installer, creates its SHA-256 file, and publishes both to GitHub Releases. Do not upload an installer manually without its matching `.sha256` file.
