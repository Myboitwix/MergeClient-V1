'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const ROOT = path.resolve(__dirname, '..');
const PORTS = [
  { source: 'game-mod/src/main/java/com/mergeclient/pvp', common: 'game-mod/src/main/java/com/mergeclient/pvp' },
  ...['26.1', '26.2', '26.3'].map(version => ({
    source: `compatibility/${version}/java/com/mergeclient/pvp`,
    common: 'compatibility/26-common/java/com/mergeclient/pvp'
  }))
];

function runJavaHarness(helpers, harness) {
  const output = fs.mkdtempSync(path.join(os.tmpdir(), 'mergeclient-hud-test-'));
  try {
    execFileSync('javac', ['-d', output, path.join(__dirname, 'fixtures', harness), ...helpers]);
    execFileSync('java', ['-cp', output, `com.mergeclient.pvp.${harness.replace(/\.java$/, '')}`]);
  } finally {
    fs.rmSync(output, { recursive: true, force: true });
  }
}

test('saturation calculation covers partial, empty, maximum and invalid hunger slots', () => {
  for (const common of new Set(PORTS.map(port => port.common))) {
    runJavaHarness(
      [path.join(ROOT, common, 'SaturationMeter.java')],
      'SaturationMeterHarness.java'
    );
  }
});

test('75-percent global HUD scale applies to every module and preserves local Keystrokes adjustment', () => {
  for (const common of new Set(PORTS.map(port => port.common))) {
    runJavaHarness([path.join(ROOT, common, 'HudScale.java'), path.join(ROOT, common, 'GuiCoordinates.java')], 'HudScaleHarness.java');
  }
  for (const port of PORTS) {
    const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    assert.match(hud, /number\("hud\.scale", 75\)/);
    assert.match(hud, /number\("hud\.keystrokes\.scale", 100\)/);
    assert.match(hud, /HudScale\.forElement\(id, hudScale\(\), keystrokesScalePercent\(\)\)/);
    assert.match(hud, /static int scalePercent\(String id\)/);
    assert.match(hud, /RenderCompat\.scale\(m, scale, scale, 1f\)/);
    assert.match(menu, /slider\("Keystrokes scale", "hud\.keystrokes\.scale", 25, 200, 100, 1, "%"\)/);
    assert.match(menu, /slider\("HUD scale", "hud\.scale", 25, 230, 75, 1, "%"\)/);
    if (port.source.startsWith('compatibility/')) assert.doesNotMatch(editor, /PvPHud\.scalePercent\(selected\)|HUD SCALE|HUD_OPTIONS/);
    else assert.match(editor, /PvPHud\.scalePercent\(selected\)/);
    assert.match(editor, /renderedWidth\(e\)/);
    assert.match(editor, /renderedHeight\(e\)/);
  }
});
test('all supported ports register required saturation and mouse-click render hooks', () => {
  for (const port of PORTS) {
    const mixinDir = path.join(ROOT, port.source, 'mixin');
    const hud = fs.readFileSync(path.join(mixinDir, 'InGameHudMixin.java'), 'utf8');
    const mouse = fs.readFileSync(path.join(mixinDir, 'MouseMixin.java'), 'utf8');
    assert.match(hud, /require = 1/);
    assert.match(hud, /at = @At\("TAIL"\)/);
    assert.match(hud, /Saturation HUD render injection executing/);
    assert.match(mouse, /mergeclient\$trackMouseClicks/);
    assert.match(mouse, /action != (?:GLFW\.GLFW_PRESS|BUTTON_PRESS)/);
    assert.match(mouse, /recordClick\(0\)/);
    assert.match(mouse, /recordClick\(1\)/);
  }
  const baseMouse = fs.readFileSync(path.join(ROOT, PORTS[0].source, 'mixin/MouseMixin.java'), 'utf8');
  assert.match(baseMouse, /onMouseButton/);
  assert.match(baseMouse, /int button, int action, int modifiers/);
  const currentPatch = fs.readFileSync(path.join(ROOT, 'scripts/build-fabric-variants.js'), 'utf8');
  assert.match(currentPatch, /MouseInput input/);
  assert.match(currentPatch, /input\.button\(\)/);
});

test('each menu icon uses a DPI-matched, aspect-preserving atlas', () => {
  const resources = path.join(ROOT, 'game-mod/src/main/resources/assets/mergeclient_pvp');
  for (let scale = 1; scale <= 6; scale++) {
    const png = fs.readFileSync(path.join(resources, `textures/font/icons_${scale}.png`));
    const width = png.readUInt32BE(16);
    const height = png.readUInt32BE(20);
    assert.equal(width, 520 * scale, `icons_${scale}.png width`);
    assert.equal(height, 20 * scale, `icons_${scale}.png height`);
    assert.equal(width / height, 26, `icons_${scale}.png atlas aspect ratio`);
    const font = JSON.parse(fs.readFileSync(path.join(resources, `font/icons_${scale}.json`), 'utf8'));
    assert.equal(font.providers[0].file, `mergeclient_pvp:font/icons_${scale}.png`);
    assert.equal(font.providers[0].height, 20, `icons_${scale} retains a 20px logical glyph`);
    assert.equal(Array.from(font.providers[0].chars[0]).length, 26, `icons_${scale} includes all dedicated module symbols`);
  }
});



test('Keystrokes has no outer panel and supports true zero-percent fill opacity in every port', () => {
  for (const port of PORTS) {
    const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    assert.ok(hud.includes('number("hud.keystrokes.opacity", 0)'));
    assert.ok(hud.includes('Math.max(0, Math.min(100, opacity))'));
    assert.ok(!hud.includes('Gfx.round(draw, 0, 0, width, 68'));
    assert.ok(!hud.includes('Gfx.round(draw, 1, 1, width - 2, 66'));
    assert.ok(menu.includes('"hud.keystrokes.opacity", 0, 100, 0'));
  }
});

test('Right Shift menu rendering and input share the centered scale and entrance-offset transform', () => {
  for (const port of PORTS) {
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    assert.ok(menu.includes('number("ui.menu_scale", 900)'));
    assert.ok(menu.includes('MenuScale.effective('));
    assert.ok(menu.includes('RenderCompat.scale(m, uiScale, uiScale, 1f)'));
    assert.ok(menu.includes('toUiX(event.x())') || menu.includes('mx = toUiX(mx)'));
    assert.ok(menu.includes('toUiY(event.y())') || menu.includes('my = toUiY(my)'));
    assert.ok(menu.includes('GuiCoordinates.toUi(y, height, scale, animationOffsetY())'));
    assert.ok(menu.includes('private double animationOffsetY()'));
    assert.ok(menu.includes('hitClip(sx - 3, sy - 2, 48, 18, top, bottom'));
    const hitLoop = menu.indexOf('for (int i = hits.size() - 1');
    const vanillaClick = menu.indexOf('super.mouseClicked', hitLoop);
    assert.ok(hitLoop >= 0, `${port.source} must have a custom hit loop`);
    assert.ok(vanillaClick > hitLoop, `${port.source} must route custom hits before vanilla child widgets`);
    if (port.source.startsWith('compatibility/')) {
      assert.ok(menu.includes('hitClipButton(x, y, w, h, top, bottom, InputConstants.MOUSE_BUTTON_LEFT'));
      assert.ok(menu.includes('hitClipButton(x, y, w, h, top, bottom, InputConstants.MOUSE_BUTTON_RIGHT'));
    } else {
      assert.ok(menu.includes('hitClipButton(x, y, w, h, top, bottom, 0'));
      assert.ok(menu.includes('hitClipButton(x, y, w, h, top, bottom, 1'));
    }
    assert.ok(menu.includes('h.button() == -1 || h.button() == button'));
    if (port.source.startsWith('compatibility/')) {
      assert.ok(menu.includes('super.mouseClicked(new MouseButtonEvent(mx, my, event.buttonInfo()), doubleClick)'));
      assert.ok(menu.includes('super.mouseDragged(new MouseButtonEvent(mx, my, event.buttonInfo()), dx, dy)'));
      assert.match(menu, /super\.mouseReleased\(\s*new MouseButtonEvent\(toUiX\(event\.x\(\)\), toUiY\(event\.y\(\)\), event\.buttonInfo\(\)\)\)/);
      assert.match(menu, /boolean consumed = super\.mouseReleased/);
    } else {
      assert.match(menu, /mouseReleased\(double mx, double my, int button\) \{\s*mx = toUiX\(mx\);\s*my = toUiY\(my\);/);
    }
  }
});

test('menu themes, two-column layout, and draggable HUD editor bounds are valid in every source port', () => {
  for (const port of PORTS) {
    runJavaHarness([path.join(ROOT, port.source, 'MenuPalette.java'), path.join(ROOT, port.source, 'MenuScale.java'), path.join(ROOT, port.common, 'HudScale.java')], 'MenuAndHudEditorHarness.java');
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    assert.match(menu, /select\("Menu theme", "ui\.theme", MenuPalette\.NAMES\)/);
    assert.match(menu, /getProperty\("ui\.theme", "Vantablack"\)/);
    assert.match(menu, /OPTIONS\.setProperty\(s\.key\(\), nextValue\)/);
    assert.match(menu, /if \("ui\.theme"\.equals\(s\.key\(\)\)\)/);
    assert.match(menu, /OPTIONS\.setProperty\("ui\.accent", Integer\.toString\(MenuPalette\.forName\(nextValue\)\.accent\(\)\)\)/);
    assert.match(menu, /(?:int cols = 2;|Math\.min\(2, Math\.max\(1, \(cw \+ gap\) \/ \(240 \+ gap\)\)\))/);
    assert.match(menu, /cardH = (?:68|72)/);
    assert.match(menu, /drawCardDescription\(/);
    assert.match(editor, /HudScale\.dragPosition/);
    assert.match(editor, /mouseDragged\(/);
    assert.match(editor, /MergeClientPvP\.saveConfig\(\)/);
    assert.match(editor, /resetPositions/);
    assert.doesNotMatch(editor, /nonOverlappingPosition|overlapArea/);
    if (port.source.startsWith('compatibility/')) {
      assert.doesNotMatch(editor, /HUD_OPTIONS|inspectorPosition|drawInspector|HUD SCALE|SELECTED: /);
      assert.match(editor, /setDragging\(true\)/);
    } else {
      assert.match(editor, /inspectorPosition\(elements\(\)\)/);
      const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
      const client = fs.readFileSync(path.join(ROOT, port.source, 'MergeClientPvP.java'), 'utf8');
      assert.match(hud, /defaultStackY\(out\)/);
      assert.match(hud, /getScaledWidth\(\) - HudScale\.dimension/);
      assert.match(client, /migrateHudPositions\(\)/);
      assert.match(client, /hud\.layout\.migrated\.1\.1\.15/);
      assert.match(editor, /SELECTED: /);
    }
  }
});
test('settings persistence failures are reported in every Minecraft source port', () => {
  for (const port of PORTS) {
    const client = fs.readFileSync(path.join(ROOT, port.source, 'MergeClientPvP.java'), 'utf8');
    assert.match(client, /Could not load settings from/);
    assert.match(client, /Could not save settings to/);
    assert.match(client, /Skipping invalid saved waypoint/);
    assert.doesNotMatch(client, /catch \(IOException ignored\)/);
  }
});

test('1.21.9+ Click-based menu routes forward inverse-scaled coordinates to vanilla widgets', () => {
  const build = fs.readFileSync(path.join(ROOT, 'scripts/build-fabric-variants.js'), 'utf8');
  assert.ok(build.includes('super.mouseClicked(new Click(mx, my, click.buttonInfo()), doubled)'));
  assert.ok(build.includes('super.mouseDragged(new Click(mx, my, click.buttonInfo()), dx, dy)'));
  assert.ok(build.includes('super.mouseReleased(new Click(mx, my, click.buttonInfo()))'));
  assert.ok(build.includes('double mx = toUiX(click.x()), my = toUiY(click.y());'));
  assert.ok(build.includes('RenderCompat.drawBorder(c, selectedElement.x() - 2, selectedElement.y() - 2,'));
});

test('saturation overlay draws a thin gold marker inside each hunger icon', () => {
  for (const port of PORTS) {
    const mixin = fs.readFileSync(path.join(ROOT, port.source, 'mixin/InGameHudMixin.java'), 'utf8');
    assert.ok(mixin.includes('SaturationMeter.indicatorWidth(saturation, i)'));
    assert.ok(mixin.includes('SaturationMeter.isOutlinePixel(x, y, width)'));
    assert.ok(mixin.includes('top + 1 + y'));
    assert.ok(!mixin.includes('iconRight'));
    assert.ok(!mixin.includes('bottom - fillHeight'));
  }
});
