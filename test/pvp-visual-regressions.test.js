'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const PORTS = [
  {
    source: 'game-mod/src/main/java/com/mergeclient/pvp',
    common: 'game-mod/src/main/java/com/mergeclient/pvp',
    armorSlots: /p\.getEquippedStack\(slot\)/,
    itemDraw: /draw\.drawItem\(piece\.stack\(\),/
  },
  ...['26.1', '26.2', '26.3'].map(version => ({
    source: `compatibility/${version}/java/com/mergeclient/pvp`,
    common: 'compatibility/26-common/java/com/mergeclient/pvp',
    armorSlots: /p\.getItemBySlot\(slot\)/,
    itemDraw: /draw\.item\(piece\.stack\(\),/
  }))
];

test('armor HUD reads each equipped slot and renders the real item stack', () => {
  for (const port of PORTS) {
    const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
    assert.match(hud, /EquipmentSlot\.HEAD[\s\S]*EquipmentSlot\.CHEST[\s\S]*EquipmentSlot\.LEGS[\s\S]*EquipmentSlot\.FEET/);
    assert.match(hud, port.armorSlots);
    assert.match(hud, port.itemDraw);
    assert.match(hud, /stack\.getDamage\(\)|stack\.getDamageValue\(\)/);
    assert.match(hud, /stack\.getMaxDamage\(\)/);
  }
});

test('armor layout and keystrokes controls are configurable on every port', () => {
  for (const port of PORTS) {
    const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    assert.match(hud, /if \(!pieces\.isEmpty\(\)\) \{/);
    assert.match(hud, /"hud\.armor\.layout", "horizontal"/);
    assert.match(hud, /int w = vertical \? 56 : 176, h = vertical \? pieces\.size\(\) \* 20 : 18/);
    assert.doesNotMatch(hud, /\b[CLB] --\b/);
    if (port.source.startsWith('compatibility/')) {
      assert.match(hud, /drawKey\(mc, draw, options\.keyUp, 25, 0, 22/);
      assert.match(hud, /drawKey\(mc, draw, options\.keyLeft, 0, 25, 22/);
      assert.match(hud, /drawKey\(mc, draw, options\.keyDown, 25, 25, 22/);
      assert.match(hud, /drawKey\(mc, draw, options\.keyRight, 50, 25, 22/);
    } else {
      assert.match(hud, /drawKey\(draw, options\.forwardKey, 25, 0, 22/);
      assert.match(hud, /drawKey\(draw, options\.leftKey, 0, 25, 22/);
      assert.match(hud, /drawKey\(draw, options\.backKey, 25, 25, 22/);
      assert.match(hud, /drawKey\(draw, options\.rightKey, 50, 25, 22/);
    }
    assert.match(hud, /drawSpaceKey\(draw/);
    assert.match(hud, /"hud\.keystrokes\.cps", true/);
    assert.match(menu, /select\("Layout", "hud\.armor\.layout", "horizontal", "vertical"\)/);
    assert.match(menu, /toggle\("Show mouse buttons", "hud\.keystrokes\.mouse", true\)/);
    assert.match(menu, /toggle\("Show click counters", "hud\.keystrokes\.cps", true\)/);
    assert.match(menu, /"hud\.keystrokes\.pressed_color"/);
    assert.match(menu, /"hud\.keystrokes\.text_color"/);
    assert.match(menu, /"hud\.keystrokes\.opacity"/);
    assert.match(menu, /"hud\.keystrokes\.style"/);
  }
});

test('saturation is a scale-independent icon-shaped gold overlay inside vanilla hunger sprites', () => {
  for (const port of PORTS) {
    const mixin = fs.readFileSync(path.join(ROOT, port.source, 'mixin/InGameHudMixin.java'), 'utf8');
    const meterPath = port.source.startsWith('compatibility/')
      ? 'compatibility/26-common/java/com/mergeclient/pvp/SaturationMeter.java'
      : 'game-mod/src/main/java/com/mergeclient/pvp/SaturationMeter.java';
    const meter = fs.readFileSync(path.join(ROOT, meterPath), 'utf8');
    assert.match(mixin, /getSaturationLevel\(\)/);
    assert.match(mixin, port.source.startsWith('compatibility/')
      ? /player\.getFoodData\(\)\.getSaturationLevel\(\)/
      : /player\.getHungerManager\(\)\.getSaturationLevel\(\)/);
    assert.match(mixin, /@Inject\(method = "(?:renderFood|extractFood)", at = @At\("TAIL"\), require = 1\)/);
    assert.match(mixin, /saturationInjectionReported/);
    assert.match(mixin, /Saturation HUD render injection executing/);
    assert.match(mixin, /SaturationMeter\.indicatorWidth\(saturation, i\)/);
    assert.match(mixin, /SaturationMeter\.isOutlinePixel\(x, y, width\)/);
    assert.match(mixin, /0xD8E9B84B/);
    assert.match(meter, /isOutlinePixel\(int x, int y, int visibleWidth\)/);
    assert.match(meter, /Math\.min\(7, Math\.round\(points \* 3\.5f\)\)/);
    assert.doesNotMatch(mixin, /AppleSkin-style saturation cue/);
    assert.doesNotMatch(mixin, /iconRight/);
    assert.doesNotMatch(mixin, /bottom - fillHeight/);
    assert.doesNotMatch(mixin, /@Inject\(method = "(?:renderFood|extractFood)"[^\n]*require = 0/);
  }
});

test('menu retains all sections and has responsive categories, scrolling, and close animation', () => {
  for (const port of PORTS) {
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    assert.match(menu, /MODS,\s*WAYPOINTS,\s*SETTINGS/);
    assert.match(menu, /chipRows/);
    assert.match(menu, /mouseScrolled|scroll = Math\.max/);
    assert.match(menu, /scrollAnim/);
    assert.match(menu, /closingAt/);
    assert.match(menu, /closing \? 1f - eased : eased/);
  }
});

test('HUD editor clamps positions without forcing them away from overlaps and persists resets', () => {
  for (const port of PORTS) {
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    const scale = fs.readFileSync(path.join(ROOT, port.common, 'HudScale.java'), 'utf8');
    assert.match(editor, /HudScale\.dragPosition/);
    assert.match(scale, /static int\[\] dragPosition/);
    assert.match(scale, /Math\.max\(0, Math\.min\(maxX/);
    assert.doesNotMatch(editor, /nonOverlappingPosition|candidateXs|candidateYs|overlapArea/);
    assert.match(editor, /resetPositions/);
    assert.match(editor, /hud\.pos\./);
    assert.match(editor, /MergeClientPvP\.saveConfig\(\)/);
    if (!port.source.startsWith("compatibility/")) assert.match(editor, /SELECTED: /);
    assert.match(editor, /selectedElement\.x\(\) - 2/);
  }
});

test('PvP menus use compact proportions and let selected waypoints edit names and coordinates', () => {
  for (const port of PORTS) {
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    const client = fs.readFileSync(path.join(ROOT, port.source, 'MergeClientPvP.java'), 'utf8');
    assert.match(menu, /Math\.min\(width - 28, Math\.min\(1100, Math\.round\(width \* 0\.58f\)\)\)/);
    assert.match(menu, /Math\.min\(height - 24, Math\.min\(700, Math\.round\(height \* 0\.68f\)\)\)/);
    assert.match(menu, /cardH = 68/);
    assert.match(menu, /CUSTOMIZE HUD/);
    assert.match(menu, /hit\(saveX, sy, saveW, 16, \(a, b\) -> saveWaypointFromFields\(mc\)\)/);
    assert.match(menu, /wpX\.set(?:Text|Value)\(Double\.toString\(waypoint\.x\(\)\)\)/);
    assert.match(menu, /wpY\.set(?:Text|Value)\(Double\.toString\(waypoint\.y\(\)\)\)/);
    assert.match(menu, /wpZ\.set(?:Text|Value)\(Double\.toString\(waypoint\.z\(\)\)\)/);
    assert.match(client, /updateWaypoint\(int index, String name, double x, double y, double z\)/);
  }
});

test('HUD studio keeps 1.21 controls and makes 26.x a drag-only canvas', () => {
  for (const port of PORTS) {
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    if (port.source.startsWith('compatibility/')) {
      const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
      assert.doesNotMatch(editor, /HUD_OPTIONS|HudOption|drawInspector|inspectorPosition|HUD SCALE/);
      assert.match(editor, /HudScale\.dragPosition/);
      assert.match(editor, /setDragging\(true\)/);
      assert.match(editor, /saveButton/);
      assert.match(editor, /resetPositions/);
      assert.match(menu, /private static final List<Mod> MODS/);
      assert.match(menu, /MergeClientPvP\.setEnabled\(mod\.key\(\),/);
    } else {
      assert.match(editor, /HUD_OPTIONS/);
      assert.match(editor, /HUD SCALE/);
      assert.match(editor, /PvPHud\.scalePercent\(selected\)/);
      assert.match(editor, /drawInspector/);
    }
  }
});
test('rounded UI geometry uses equal physical-pixel normalization on every source port', () => {
  for (const port of PORTS) {
    const gfx = fs.readFileSync(path.join(ROOT, port.source, 'Gfx.java'), 'utf8');
    assert.match(gfx, /RenderCompat\.scale\(m,\s*1f \/ k,\s*1f \/ k,\s*1f\)/);
    assert.doesNotMatch(gfx, /RenderCompat\.scale\(m,\s*1f \/ k,\s*1f,\s*1f\)/);
  }
});

test('compact editor controls remain on 1.21; 26.x preview canvas has no inspector hitboxes', () => {
  for (const port of PORTS) {
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    if (port.source.startsWith('compatibility/')) {
      assert.doesNotMatch(editor, /HUD_OPTIONS|inspectorPosition|drawInspector|scaleY|panelX/);
      assert.match(editor, /mouseDragged\(/);
      assert.match(editor, /HudScale\.dragPosition/);
    } else {
      assert.match(editor, /inspectorPosition\(elements\(\)\)/);
      assert.match(editor, /mx < x \+ 14 && my >= y && my < y \+ 13/);
    }
  }
});
test('26.x title screen keeps vanilla controls, removes extra branding, and positions PvP in its own row', () => {
  const title = fs.readFileSync(path.join(ROOT, 'compatibility/26-common/java/com/mergeclient/pvp/MergeTitleScreen.java'), 'utf8');
  assert.match(title, /for \(var child : children\(\)\)/);
  assert.match(title, /vanillaButton\.getY\(\) \+ vanillaButton\.getHeight\(\) \+ 6/);
  assert.match(title, /width \/ 2 - 100, buttonY, 200, 20/);
  assert.doesNotMatch(title, /Gfx\.centered|MERGECLIENT/);
});

test('the rebuilt Keystrokes HUD uses conventional WASD, SPACE and mouse buttons with readable CPS', () => {
  for (const port of PORTS) {
    const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
    if (port.source.startsWith('compatibility/')) {
      assert.match(hud, /drawKey\(mc, draw, options\.keyUp, 25, 0, 22/);
      assert.match(hud, /drawKey\(mc, draw, options\.keyLeft, 0, 25, 22/);
      assert.match(hud, /drawKey\(mc, draw, options\.keyDown, 25, 25, 22/);
      assert.match(hud, /drawKey\(mc, draw, options\.keyRight, 50, 25, 22/);
      assert.match(hud, /options\.keyJump/);
    } else {
      assert.match(hud, /drawKey\(draw, options\.forwardKey, 25, 0, 22/);
      assert.match(hud, /drawKey\(draw, options\.leftKey, 0, 25, 22/);
      assert.match(hud, /drawKey\(draw, options\.backKey, 25, 25, 22/);
      assert.match(hud, /drawKey\(draw, options\.rightKey, 50, 25, 22/);
      assert.match(hud, /options\.jumpKey/);
    }
    assert.match(hud, /drawSpaceKey/);
    assert.match(hud, /drawMouseButton/);
    assert.match(hud, /MergeClientPvP\.cps\(button\) \+ " CPS"/);
    assert.match(hud, /draw\.fill\(x, y, x \+ size, y \+ size, border\)/);
    assert.match(hud, /draw\.fill\(x, y, x \+ 64, y \+ 24, border\)/);
    assert.doesNotMatch(hud, /drawFlatKey|keycap/);
  }
});

test('Right Shift menus apply selectable themes without changing geometry or animation', () => {
  for (const port of PORTS) {
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    const palette = fs.readFileSync(path.join(ROOT, port.source, 'MenuPalette.java'), 'utf8');
    assert.match(menu, /select\("Menu theme", "ui\.theme", MenuPalette\.NAMES\)/);
    assert.match(menu, /applyTheme\(\)/);
    assert.match(menu, /getProperty\("ui\.theme", "Vantablack"\)/);
    assert.match(palette, /"Vantablack".*?"Midnight".*?"Ocean".*?"Emerald".*?"Crimson".*?"Blood"/s);
    assert.match(palette, /"Gold".*?"Arctic".*?"Monochrome".*?"Pure White".*?"Obsidian".*?"Carbon"/s);
    assert.match(menu, /pw = Math\.max\(0, Math\.min\(width - 28, Math\.min\(1100, Math\.round\(width \* 0\.58f\)\)\)\)/);
    assert.match(menu, /ph = Math\.max\(0, Math\.min\(height - 24, Math\.min\(700, Math\.round\(height \* 0\.68f\)\)\)\)/);
    assert.match(menu, /closing \? 1f - eased : eased/);
  }
});

test('every rebuilt JAR packages the combo guard used by its matching sources', () => {
  const { execFileSync } = require('node:child_process');
  for (const version of [
    ...Array.from({ length: 11 }, (_, i) => `1.21.${i + 1}`),
    '26.1', '26.2', '26.3'
  ]) {
    const jar = path.join(ROOT, 'pvp-mod/variants', `fabric-${version}.jar`);
    const entries = execFileSync('jar', ['--list', '--file', jar], { encoding: 'utf8' });
    assert.match(entries, /com\/mergeclient\/pvp\/ComboTracker\.class/, `${version} is missing the combo guard`);
  }
});

test('new health, hunger, and held-item modules have dedicated icons and live renderers', () => {
  for (const port of PORTS) {
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
    assert.match(menu, /new Mod\("Health Display", "hud\.health", false, "HUD", 20,/);
    assert.match(menu, /new Mod\("Hunger Display", "hud\.hunger", false, "HUD", 21,/);
    assert.match(menu, /new Mod\("Held Item", "hud\.held_item", false, "HUD", 22,/);
    assert.match(menu, /new Mod\("Potion Effects", "hud\.potions", true, "HUD", 23,/);
    assert.match(menu, /new Mod\("Clock Display", "hud\.clock", false, "HUD", 24,/);
    assert.match(menu, /new Mod\("Memory Usage", "hud\.memory", false, "HUD", 25,/);
    assert.match(hud, /enabled\("hud\.health", false\)/);
    assert.match(hud, /enabled\("hud\.hunger", false\)/);
    assert.match(hud, /enabled\("hud\.held_item", false\)/);
    const gfx = fs.readFileSync(path.join(ROOT, port.source, 'Gfx.java'), 'utf8');
    assert.match(gfx, /Math\.min\(25, index\)/);
  }
});
