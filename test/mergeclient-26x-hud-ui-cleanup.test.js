'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const VERSIONS = ['26.1', '26.2', '26.3'];
const source = (version, file) => fs.readFileSync(path.join(ROOT,
  `compatibility/${version}/java/com/mergeclient/pvp/${file}`), 'utf8');

test('26.x HUD editor is a drag-only canvas with save/reset and captured drag persistence', () => {
  for (const version of VERSIONS) {
    const editor = source(version, 'HudEditorScreen.java');
    assert.doesNotMatch(editor, /HUD_OPTIONS|HudOption|drawInspector\(|inspectorPosition\(/);
    assert.match(editor, /HudScale\.dragPosition/);
    assert.match(editor, /setDragging\(true\)/);
    assert.match(editor, /setDragging\(false\)/);
    assert.match(editor, /mouseDragged\(/);
    assert.match(editor, /saveButton\(/);
    assert.match(editor, /resetButton\(/);
    assert.match(editor, /MergeClientPvP\.saveConfig\(\)/);
    assert.match(editor, /textures\/gui\/mergeclient-icon\.png/);
    assert.match(editor, /MergeClient HUD Editor/);
    assert.doesNotMatch(editor, /MERGECLIENT HUD STUDIO|HUD STUDIO/);
    assert.doesNotMatch(editor, /DRAG TO POSITION/);
  }
});

test('26.x Right Shift lists have no drawn scrollbar and retain wheel scrolling', () => {
  for (const version of VERSIONS) {
    const menu = source(version, 'MergeMenuScreen.java');
    assert.doesNotMatch(menu, /^\s*scrollbar\(c,/m);
    assert.match(menu, /mouseScrolled\(/);
  }
});

test('Keystrokes pressed-key color uses every named theme accent', () => {
  for (const version of VERSIONS) {
    const menu = source(version, 'MergeMenuScreen.java');
    assert.match(menu, /THEME_ACCENTS\s*=\s*MenuPalette\.NAMES\.stream\(\)/);
    assert.match(menu, /"ui\.accent"\.equals\(s\.key\(\)\)\s*\? THEME_ACCENTS/);
    assert.match(menu, /"hud\.keystrokes\.pressed_color"\.equals\(s\.key\(\)\)\s*\? UI_PALETTE/);
  }
});

test('custom crosshair replaces vanilla instead of drawing a second crosshair', () => {
  for (const version of VERSIONS) {
    const mixin = source(version, 'mixin/InGameHudMixin.java');
    const hud = source(version, 'PvPHud.java');
    assert.match(mixin, /method = "extractCrosshair"[\s\S]*?cancellable = true/);
    assert.match(mixin, /enabled\("hud\.custom_crosshair", false\)\) ci\.cancel\(\)/);
    assert.match(hud, /enabled\("hud\.custom_crosshair", false\)/);
  }
});

test('combo tracking includes players and other living entities', () => {
  for (const version of VERSIONS) {
    const mod = source(version, 'MergeClientPvP.java');
    assert.match(mod, /target instanceof LivingEntity/);
    assert.match(mod, /hit\.getEntity\(\) instanceof net\.minecraft\.world\.entity\.LivingEntity/);
  }
});

test('saturation overlay draws a clipped food silhouette with a brighter gold edge', () => {
  const helper = fs.readFileSync(path.join(ROOT,
    'compatibility/26-common/java/com/mergeclient/pvp/SaturationMeter.java'), 'utf8');
  assert.match(helper, /isFoodPixel\(int x, int y, int visibleWidth\)/);
  assert.match(helper, /x == (?:visibleWidth|clipped) - 1/);
  for (const version of VERSIONS) {
    const mixin = source(version, 'mixin/InGameHudMixin.java');
    assert.match(mixin, /SaturationMeter\.isFoodPixel\(x, y, width\)/);
    assert.match(mixin, /0xD8E9B84B : 0x52D8A83A/);
  }
});

test('Right Shift uses the launcher icon resource and keeps the MergeClient title', () => {
  for (const version of VERSIONS) {
    const menu = source(version, 'MergeMenuScreen.java');
    assert.match(menu, /textures\/gui\/mergeclient-icon\.png/);
    assert.match(menu, /text\(c, "MergeClient"/);
  }
  assert.equal(fs.existsSync(path.join(ROOT,
    'game-mod/src/main/resources/assets/mergeclient_pvp/textures/gui/mergeclient-icon.png')), true);
});

test('26.x hit color outlines the last living entity with the selected RGB value', () => {
  const mixin = fs.readFileSync(path.join(ROOT, 'compatibility/26-common/java/com/mergeclient/pvp/mixin/HitColorMixin.java'), 'utf8');
  assert.match(mixin, /method = "isCurrentlyGlowing"[\s\S]*MergeClientPvP\.isHitColorTarget/);
  assert.match(mixin, /method = "getTeamColor"[\s\S]*MergeClientPvP\.hitColor/);
  for (const version of VERSIONS) {
    const mod = source(version, 'MergeClientPvP.java');
    assert.match(mod, /target instanceof LivingEntity living/);
    assert.match(mod, /lastHitEntity = living/);
    assert.match(mod, /lastHitEntityAge = player\.tickCount/);
  }
});

test('26.x in-game account switcher writes a validated next-launch request', () => {
  const screen = fs.readFileSync(path.join(ROOT, 'compatibility/26-common/java/com/mergeclient/pvp/AccountSwitcherScreen.java'), 'utf8');
  assert.match(screen, /mergeclient-account-switch-request\.txt/);
  assert.match(screen, /next launch/);
  for (const version of VERSIONS) {
    const menu = source(version, 'MergeMenuScreen.java');
    assert.match(menu, /new AccountSwitcherScreen\(\)/);
  }
});
