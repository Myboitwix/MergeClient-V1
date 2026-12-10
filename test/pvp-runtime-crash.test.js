'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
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

test('1.21 GUI matrix adapters call the native 3D and 2D stack APIs directly', () => {
  const source = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/RenderCompat.java'), 'utf8');
  assert.match(source, /matrices instanceof MatrixStack stack/);
  assert.match(source, /stack\.push\(\)/);
  assert.match(source, /stack\.pop\(\)/);
  assert.match(source, /matrices instanceof Matrix3x2fStack stack/);
  assert.match(source, /stack\.pushMatrix\(\)/);
  assert.match(source, /stack\.popMatrix\(\)/);
  assert.doesNotMatch(source, /invokeNoArgs|invokeRequired/);
  assert.match(source, /context\.drawSpriteStretched\(RenderLayer::getGuiTextured/);
  assert.doesNotMatch(source, /getMethods\(\)|getMethod\(/);
});

test('remapped 1.21.4 JAR calls intermediary MatrixStack push and pop methods', () => {
  const jar = path.join(__dirname, '../pvp-mod/variants/fabric-1.21.4.jar');
  const bytecode = execFileSync('javap', [
    '-classpath', jar, '-c', '-p', 'com.mergeclient.pvp.RenderCompat'
  ], { encoding: 'utf8' });
  assert.match(bytecode, /net\/minecraft\/class_4587\.method_22903/);
  assert.match(bytecode, /net\/minecraft\/class_4587\.method_22909/);
});

test('26.x GUI matrix adapters use Matrix3x2fStack APIs and pose accessors', () => {
  for (const version of ['26.1', '26.2', '26.3']) {
    const root = path.join(__dirname, `../compatibility/${version}/java/com/mergeclient/pvp`);
    const compat = fs.readFileSync(path.join(root, 'RenderCompat.java'), 'utf8');
    const menu = fs.readFileSync(path.join(root, 'MergeMenuScreen.java'), 'utf8');
    const hud = fs.readFileSync(path.join(root, 'PvPHud.java'), 'utf8');
    assert.match(compat, /Matrix3x2fStack matrices/);
    assert.match(compat, /matrices\.pushMatrix\(\)/);
    assert.match(compat, /matrices\.popMatrix\(\)/);
    assert.doesNotMatch(compat, /invokeNoArgs|invokeRequired/);
    assert.match(menu, /c\.pose\(\)/);
    assert.match(hud, /draw\.pose\(\)/);
  }
});

test('HUD render failures disable only the MergeClient overlay instead of escaping the callback', () => {
  const initializer = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/MergeClientPvP.java'), 'utf8');
  const hud = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/PvPHud.java'), 'utf8');
  assert.match(initializer, /try\s*\{\s*PvPHud\.render\([\s\S]*?\}\s*catch\s*\(Throwable error\)/);
  assert.match(initializer, /PvPHud\.disableForSession\(error\)/);
  assert.match(hud, /disabledForSession\s*\|\|\s*mc\.player == null/);
});

test('26.x HUD callbacks catch rendering failures and disable only the overlay', () => {
  for (const version of ['26.1', '26.2', '26.3']) {
    const initializer = fs.readFileSync(path.join(__dirname, `../compatibility/${version}/java/com/mergeclient/pvp/MergeClientPvP.java`), 'utf8');
    const hud = fs.readFileSync(path.join(__dirname, `../compatibility/${version}/java/com/mergeclient/pvp/PvPHud.java`), 'utf8');
    assert.match(initializer, /try\s*\{\s*PvPHud\.render\([\s\S]*?\}\s*catch\s*\(Throwable error\)/);
    assert.match(initializer, /PvPHud\.disableForSession\(error\)/);
    assert.match(hud, /disabledForSession\s*\|\|/);
  }
});

test('menu render failures close the custom screen without escaping the render callback', () => {
  const menu = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/MergeMenuScreen.java'), 'utf8');
  assert.match(menu, /catch\s*\(Throwable error\)/);
  assert.match(menu, /Custom menu rendering disabled after an error/);
  assert.match(menu, /MinecraftClient\.getInstance\(\)\.setScreen\(null\)/);
  for (const version of ['26.1', '26.2', '26.3']) {
    const port = fs.readFileSync(path.join(__dirname, `../compatibility/${version}/java/com/mergeclient/pvp/MergeMenuScreen.java`), 'utf8');
    assert.match(port, /catch\s*\(Throwable error\)/);
    const closeCall = version === '26.1'
      ? /Minecraft\.getInstance\(\)\.setScreen\(null\)/
      : /Minecraft\.getInstance\(\)\.gui\.setScreen\(null\)/;
    assert.match(port, closeCall);
  }
});

test('all scale-specific icon fonts reference the packaged icon atlas', () => {
  const fonts = path.join(__dirname, '../game-mod/src/main/resources/assets/mergeclient_pvp/font');
  const assets = path.join(__dirname, '../game-mod/src/main/resources/assets/mergeclient_pvp');
  for (let scale = 1; scale <= 6; scale++) {
    const definition = JSON.parse(fs.readFileSync(path.join(fonts, `icons_${scale}.json`), 'utf8'));
    for (const provider of definition.providers) {
      if (provider.type !== 'bitmap') continue;
      const texture = provider.file.replace(/^mergeclient_pvp:/, '');
      assert.ok(fs.existsSync(path.join(assets, 'textures', texture)), `missing ${provider.file}`);
    }
  }
});

test('launcher captures Minecraft crash diagnostics when the Java child exits', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/main.js'), 'utf8');
  assert.match(source, /collectMinecraftCrashDiagnostics\(gameDir, launchStartedAt - 2000\)/);
  assert.match(source, /===== MINECRAFT EXIT DIAGNOSTICS =====/);
});

test('1.21 mouse mixin records CPS on mouse press events', () => {
  const mouse = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/java/com/mergeclient/pvp/mixin/MouseMixin.java'), 'utf8');
  assert.match(mouse, /@Inject\(method = "onMouseButton", at = @At\("HEAD"\), require = 1\)/);
  assert.match(mouse, /action != GLFW\.GLFW_PRESS/);
  assert.match(mouse, /button == GLFW\.GLFW_MOUSE_BUTTON_1\) MergeClientPvP\.recordClick\(0\)/);
  assert.match(mouse, /button == GLFW\.GLFW_MOUSE_BUTTON_2\) MergeClientPvP\.recordClick\(1\)/);
});

test('26.x mouse mixins record CPS on mouse press events', () => {
  for (const version of ['26.1', '26.2', '26.3']) {
    const mouse = fs.readFileSync(path.join(__dirname, `../compatibility/${version}/java/com/mergeclient/pvp/mixin/MouseMixin.java`), 'utf8');
    assert.match(mouse, /@Inject\(method = "onButton", at = @At\("HEAD"\), require = 1\)/);
    if (version === '26.3') {
      assert.match(mouse, /BUTTON_PRESS = 1/);
      assert.match(mouse, /LEFT_BUTTON = 0/);
      assert.match(mouse, /RIGHT_BUTTON = 1/);
      assert.match(mouse, /input\.button\(\) == LEFT_BUTTON\) MergeClientPvP\.recordClick\(0\)/);
      assert.match(mouse, /input\.button\(\) == RIGHT_BUTTON\) MergeClientPvP\.recordClick\(1\)/);
    } else {
      assert.match(mouse, /action != GLFW\.GLFW_PRESS/);
      assert.match(mouse, /input\.button\(\) == GLFW\.GLFW_MOUSE_BUTTON_1\) MergeClientPvP\.recordClick\(0\)/);
      assert.match(mouse, /input\.button\(\) == GLFW\.GLFW_MOUSE_BUTTON_2\) MergeClientPvP\.recordClick\(1\)/);
    }
  }
});
