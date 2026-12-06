# MergeClient 1.1.10 — PvP join-crash hotfix

## Confirmed 1.21.4 HUD failure

Minecraft 1.21.4's `DrawContext.drawSpriteStretched` takes a `Function<Identifier, RenderLayer>` as its first parameter. The previous compatibility helper attempted to call `RenderLayer.getGuiTextured()` with no arguments and supplied a `RenderLayer` instance, although the actual API requires the texture-to-layer function `RenderLayer.getGuiTextured(Identifier)`. When the custom potion HUD rendered a status-effect icon (for example, when a server or world gives the player an effect), this could throw on the render thread as the player entered the world/server.

The helper now supplies the required function. HUD callback errors are also contained: MergeClient disables its own HUD for the current session and writes the stack trace to `latest.log` rather than allowing a custom overlay failure to terminate Minecraft.

## Better crash evidence

When the Minecraft Java process exits, MergeClient now appends a newly-created crash report and the tail of the current game's `logs/latest.log` to:

`%APPDATA%\\mergeclient\\MergeClient\\logs\\launch-latest.log`

This makes follow-up failures diagnosable without relying on a screenshot of the crash screen.

## Validation

Node tests cover the renderer factory contract, HUD failure containment, and crash-report collection. A Windows in-game test is still required to verify the actual 1.21.4 join path.

## Build the tested target on Windows

Run `BUILD-PVP-HOTFIX-1.21.4.bat` from the extracted project folder. It rebuilds the exact 1.21.4 PvP JAR first, runs the full Node test suite, and then builds the Windows installer. This step is required because the packaged JAR is a compiled artifact; editing Java source alone does not replace it.
