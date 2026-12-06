'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { collectMinecraftCrashDiagnostics } = require('../src/minecraft-crash-diagnostics');

function tempGameDir(t) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'mergeclient-game-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  return dir;
}

test('captures the crash report and latest.log created during the current launch', t => {
  const gameDir = tempGameDir(t);
  const startedAt = Date.now() - 1000;
  const crashDir = path.join(gameDir, 'crash-reports');
  const logsDir = path.join(gameDir, 'logs');
  fs.mkdirSync(crashDir, { recursive: true });
  fs.mkdirSync(logsDir, { recursive: true });
  const report = path.join(crashDir, 'crash-2026-12-06_19.00.00-client.txt');
  const latest = path.join(logsDir, 'latest.log');
  fs.writeFileSync(report, 'java.lang.IllegalStateException: test crash');
  fs.writeFileSync(latest, '[Render thread/ERROR]: test latest log');
  const details = collectMinecraftCrashDiagnostics(gameDir, startedAt);
  assert.match(details, /Minecraft crash report/);
  assert.match(details, /IllegalStateException: test crash/);
  assert.match(details, /Minecraft latest\.log/);
  assert.match(details, /test latest log/);
});

test('does not attach crash reports from before the current launch', t => {
  const gameDir = tempGameDir(t);
  const crashDir = path.join(gameDir, 'crash-reports');
  fs.mkdirSync(crashDir, { recursive: true });
  const oldReport = path.join(crashDir, 'crash-old.txt');
  fs.writeFileSync(oldReport, 'old unrelated crash');
  const old = new Date(Date.now() - 60_000);
  fs.utimesSync(oldReport, old, old);
  const details = collectMinecraftCrashDiagnostics(gameDir, Date.now() - 1000);
  assert.doesNotMatch(details, /old unrelated crash/);
  assert.match(details, /No new Minecraft crash report/);
});

test('1.21.4 sprite rendering supplies a texture-to-RenderLayer factory', () => {
  const source = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/RenderCompat.java'), 'utf8');
  assert.match(source, /Function\.class\.isAssignableFrom\(pipelineType\)/);
  assert.match(source, /getMethod\("getGuiTextured", identifier\)/);
  assert.doesNotMatch(source, /getMethod\("getGuiTextured"\)/);
});

test('HUD render failures disable only the MergeClient overlay instead of escaping the callback', () => {
  const initializer = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/MergeClientPvP.java'), 'utf8');
  const hud = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/PvPHud.java'), 'utf8');
  assert.match(initializer, /try\s*\{\s*PvPHud\.render\([\s\S]*?\}\s*catch\s*\(Throwable error\)/);
  assert.match(initializer, /PvPHud\.disableForSession\(error\)/);
  assert.match(hud, /disabledForSession\s*\|\|\s*mc\.player == null/);
});

test('launcher captures Minecraft crash diagnostics when the Java child exits', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/main.js'), 'utf8');
  assert.match(source, /collectMinecraftCrashDiagnostics\(gameDir, launchStartedAt - 2000\)/);
  assert.match(source, /===== MINECRAFT EXIT DIAGNOSTICS =====/);
});

test('1.21 mouse mixin does not intercept button callbacks for CPS tracking', () => {
  const mouse = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/mixin/MouseMixin.java'), 'utf8');
  const initializer = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/MergeClientPvP.java'), 'utf8');
  assert.doesNotMatch(mouse, /onMouseButton/);
  assert.doesNotMatch(mouse, /mergeclient\$leftWasDown|mergeclient\$rightWasDown/);
  assert.match(initializer, /attackKey\.isPressed/);
  assert.match(initializer, /useKey\.isPressed/);
  assert.match(initializer, /recordClick\(0\)/);
  assert.match(initializer, /recordClick\(1\)/);
});

test('26.x mouse mixins do not intercept mouse button callbacks', () => {
  for (const version of ['26.1', '26.2', '26.3']) {
    const mouse = fs.readFileSync(path.join(__dirname, `../compatibility/${version}/java/com/mergeclient/pvp/mixin/MouseMixin.java`), 'utf8');
    const initializer = fs.readFileSync(path.join(__dirname, `../compatibility/${version}/java/com/mergeclient/pvp/MergeClientPvP.java`), 'utf8');
    assert.doesNotMatch(mouse, /@Inject\(method = "onButton"/);
    assert.match(initializer, /keyAttack\.isDown/);
    assert.match(initializer, /keyUse\.isDown/);
  }
});
