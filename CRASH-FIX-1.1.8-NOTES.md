# MergeClient 1.1.8 crash-isolation patch

## What changed

- Normal launches now use the requested vanilla Minecraft profile by default.
- MergeClient-managed PvP JARs are moved into `mods/.mergeclient-disabled/` unless the user explicitly enables the PvP launch option.
- The PvP page now has a persistent opt-in checkbox: **Load MergeClient PvP mod when launching Minecraft**.
- When the option is enabled, the existing exact-version Fabric profile, Fabric API, and matching MergeClient PvP JAR path is used.
- Added regression coverage for the opt-in launch decision.

## Why

The 1.1.7 launch handler automatically prepared Fabric, installed Fabric API, copied the MergeClient PvP JAR into the active mods directory, and launched the Fabric profile on every supported version. This happened even for ordinary single-player and multiplayer play. The runtime checklist in 1.1.7 explicitly marked actual gameplay tests as NOT RUN. The patch isolates the custom mod from ordinary launches until it has been tested in-game.

## Important verification note

This patch does not prove that the PvP mod itself is the sole cause of the reported crash; no `latest.log` or crash report was available. It removes the custom mod from the normal launch path, which is the safest source-level isolation patch based on the 1.1.7 code. Test vanilla single-player and multiplayer first. If vanilla still crashes, collect `logs/latest.log` and the newest crash report because another cause remains.

## Build on Windows

From `MergeClient-V1-main\MergeClient-1.0.0`:

```powershell
npm ci
npm test
npm run dist:win
```

Installer output: `release\MergeClient-Setup-1.1.8.exe`
