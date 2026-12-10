'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const PORTS = [
  {
    source: 'game-mod/src/main/java/com/mergeclient/pvp',
    armorSlots: /p\.getEquippedStack\(slot\)/,
    itemDraw: /draw\.drawItem\(piece\.stack\(\),/
  },
  ...['26.1', '26.2', '26.3'].map(version => ({
    source: `compatibility/${version}/java/com/mergeclient/pvp`,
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
    assert.match(hud, /drawKey\(mc, draw, "forward", [^,]+, 26, 3, 20/);
    assert.match(hud, /drawKey\(mc, draw, "left", [^,]+, 3, 25, 20/);
    assert.match(hud, /drawKey\(mc, draw, "back", [^,]+, 26, 25, 20/);
    assert.match(hud, /drawKey\(mc, draw, "right", [^,]+, 49, 25, 20/);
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

test('AppleSkin-style saturation tint scales cleanly inside native hunger-icon bounds', () => {
  for (const port of PORTS) {
    const mixin = fs.readFileSync(path.join(ROOT, port.source, 'mixin/InGameHudMixin.java'), 'utf8');
    assert.match(mixin, /getSaturationLevel\(\)/);
    assert.match(mixin, port.source.startsWith('compatibility/')
      ? /player\.getFoodData\(\)\.getSaturationLevel\(\)/
      : /player\.getHungerManager\(\)\.getSaturationLevel\(\)/);
    assert.match(mixin, /@Inject\(method = "(?:renderFood|extractFood)", at = @At\("TAIL"\), require = 1\)/);
    assert.match(mixin, /saturationInjectionReported/);
    assert.match(mixin, /Saturation HUD render injection executing/);
    assert.match(mixin, /AppleSkin-style saturation cue/);
    assert.match(mixin, /iconRight - 1, iconBottom - 2/);
    assert.match(mixin, /0x00FFD34D/);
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

test('HUD editor clamps, avoids overlap where space permits, resets, and persists positions', () => {
  for (const port of PORTS) {
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    assert.match(editor, /nonOverlappingPosition/);
    assert.match(editor, /Math\.max\(0, Math\.min\(maxX/);
    assert.match(editor, /candidateXs/);
    assert.match(editor, /candidateYs/);
    assert.match(editor, /overlapArea/);
    assert.match(editor, /resetPositions/);
    assert.match(editor, /hud\.pos\./);
    assert.match(editor, /MergeClientPvP\.saveConfig\(\)/);
  }
});

test('PvP menus use compact proportions and let selected waypoints edit names and coordinates', () => {
  for (const port of PORTS) {
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    const client = fs.readFileSync(path.join(ROOT, port.source, 'MergeClientPvP.java'), 'utf8');
    assert.match(menu, /Math\.min\(width - 28, 720\)/);
    assert.match(menu, /Math\.min\(height - 24, 420\)/);
    assert.match(menu, /cardH = 60/);
    assert.match(menu, /CUSTOMIZE HUD/);
    assert.match(menu, /hit\(saveX, sy, saveW, 16, \(a, b\) -> saveWaypointFromFields\(mc\)\)/);
    assert.match(menu, /wpX\.set(?:Text|Value)\(Double\.toString\(waypoint\.x\(\)\)\)/);
    assert.match(menu, /wpY\.set(?:Text|Value)\(Double\.toString\(waypoint\.y\(\)\)\)/);
    assert.match(menu, /wpZ\.set(?:Text|Value)\(Double\.toString\(waypoint\.z\(\)\)\)/);
    assert.match(client, /updateWaypoint\(int index, String name, double x, double y, double z\)/);
  }
});

test('HUD studio exposes live element toggles, per-keystrokes scale, selection, and explicit save/reset actions', () => {
  for (const port of PORTS) {
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    assert.match(editor, /HUD_OPTIONS/);
    assert.match(editor, /hud\.target_info/);
    assert.match(editor, /hud\.scale/);
    assert.match(editor, /hud\.keystrokes\.scale/);
    assert.match(editor, /KEY SIZE/);
    assert.match(editor, /saveButton/);
    assert.match(editor, /resetPositions/);
    assert.match(editor, /selected = e\.id\(\)/);
    assert.match(editor, /drawInspector/);
  }
});

test('rounded UI geometry uses equal physical-pixel normalization on every source port', () => {
  for (const port of PORTS) {
    const gfx = fs.readFileSync(path.join(ROOT, port.source, 'Gfx.java'), 'utf8');
    assert.match(gfx, /RenderCompat\.scale\(m,\s*1f \/ k,\s*1f \/ k,\s*1f\)/);
    assert.doesNotMatch(gfx, /RenderCompat\.scale\(m,\s*1f \/ k,\s*1f,\s*1f\)/);
  }
});

test('compact HUD inspector keeps its click targets aligned with the rendered controls', () => {
  for (const port of PORTS) {
    const editor = fs.readFileSync(path.join(ROOT, port.source, 'HudEditorScreen.java'), 'utf8');
    assert.match(editor, /int x = 8, w = 166, header = 26, row = 12/);
    assert.match(editor, /height - panelHeight - 4/);
    assert.match(editor, /int panelX = 8, panelY = Math\.max\(30, Math\.min\(38, height - \(26 \+ HUD_OPTIONS\.size\(\) \* 12 \+ 40\) - 4\)\)/);
    assert.match(editor, /mx < x \+ 14 && my >= y && my < y \+ 13/);
    assert.match(editor, /my >= scaleY \+ 1 && my < scaleY \+ 14/);
  }
});

test('the transparent keystrokes layout retains aligned keys and readable live mouse CPS', () => {
  for (const port of PORTS) {
    const hud = fs.readFileSync(path.join(ROOT, port.source, 'PvPHud.java'), 'utf8');
    assert.match(hud, /drawKey\(mc, draw, "forward", [^,]+, 26, 3, 20/);
    assert.match(hud, /drawKey\(mc, draw, "left", [^,]+, 3, 25, 20/);
    assert.match(hud, /drawKey\(mc, draw, "back", [^,]+, 26, 25, 20/);
    assert.match(hud, /drawKey\(mc, draw, "right", [^,]+, 49, 25, 20/);
    assert.match(hud, /drawSpaceKey\(draw/);
    assert.match(hud, /String cps = MergeClientPvP\.cps\(button\) \+ " CPS"/);
    assert.match(hud, /Gfx\.text\(draw, cps, x \+ 31, y \+ 8/);
    assert.match(hud, /Gfx\.round\(draw, x, y, size, size, 4, border\)/);
    assert.match(hud, /Gfx\.round\(draw, 3, 48, 66, 17, 4/);
    assert.match(hud, /Gfx\.round\(draw, x, y, 64, 24, 4/);
    assert.doesNotMatch(hud, /drawFlatKey/);
    assert.doesNotMatch(hud, /"keycap"\.equals/);
    assert.match(hud, /text_color", 0xFFE9E5EF/);
  }
});

test('Right Shift menus use the requested black palette without changing geometry or animation', () => {
  for (const port of PORTS) {
    const menu = fs.readFileSync(path.join(ROOT, port.source, 'MergeMenuScreen.java'), 'utf8');
    assert.match(menu, /PANEL = 0xFF020202, HEADER = 0xFF050505, CARD = 0xFF080808/);
    assert.match(menu, /LINE = 0xFF191919/);
    assert.match(menu, /TXT = 0xFFFFFFFF/);
    assert.match(menu, /pw = Math\.max\(0, Math\.min\(width - 28, 720\)\)/);
    assert.match(menu, /ph = Math\.max\(0, Math\.min\(height - 24, 420\)\)/);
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
