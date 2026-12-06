# MergeClient 1.1.9 — Minecraft launch metadata repair

## Root cause addressed

The 1.1.8 source had a Fabric metadata merge helper but never used it in the launch path. In addition, a Fabric profile could be left in the vanilla version folder under the vanilla version ID. MCLC would then read `KnotClient` as the main class while assembling only the vanilla classpath, producing `ClassNotFoundException: net.fabricmc.loader.impl.launch.knot.KnotClient`.

## Changes

- Vanilla launches validate the version JSON against the official vanilla main class and restore official Mojang metadata when the vanilla ID contains Fabric metadata.
- The vanilla client JAR is checked against Mojang's SHA-1 and re-downloaded if missing or invalid.
- Fabric launches merge official vanilla metadata with the installed Fabric profile, including both libraries and argument arrays.
- Fabric launch metadata is passed to MCLC through its `overrides.versionJson` and `overrides.minecraftJar` options, instead of relying on MCLC to resolve `inheritsFrom`.
- Added regression tests for contaminated vanilla metadata, correct vanilla metadata, merged Fabric libraries/arguments, and launch-handler wiring.
- The existing opt-in PvP setting and managed-mod isolation behavior are retained.

## Verification

Run on Windows from `MergeClient-V1-main\MergeClient-1.0.0`:

```powershell
npm ci
npm test
npm run dist:win
```

Installer output: `release\MergeClient-Setup-1.1.9.exe`

Source-level tests can validate metadata handling, but actual Windows gameplay still needs runtime testing with the user's Minecraft installation.
