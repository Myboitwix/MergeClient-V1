'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const EDITORS = [
  'game-mod/src/main/java/com/mergeclient/pvp/HudEditorScreen.java',
  ...['26.1', '26.2', '26.3'].map(v => `compatibility/${v}/java/com/mergeclient/pvp/HudEditorScreen.java`)
];

test('HUD editor input matches each version family', () => {
  const legacy = fs.readFileSync(path.join(ROOT, EDITORS[0]), 'utf8');
  const legacyClick = legacy.slice(legacy.indexOf('mouseClicked('), legacy.indexOf('mouseDragged('));
  assert.match(legacyClick, /if \(mx >= panelX \+ 6 && mx < panelX \+ panelW - 6/);
  assert.match(legacyClick, /MergeClientPvP\.setEnabled\(option\.key\(\),\s*!MergeClientPvP\.enabled\(option\.key\(\), option\.enabledByDefault\(\)\)\)/);

  for (const relative of EDITORS.filter(path => path.startsWith('compatibility/'))) {
    const source = fs.readFileSync(path.join(ROOT, relative), 'utf8');
    const click = source.slice(source.indexOf('mouseClicked('), source.indexOf('mouseDragged('));
    assert.match(click, /int button = event\.button\(\)/);
    assert.match(click, /button == InputConstants\.MOUSE_BUTTON_LEFT/);
    assert.match(click, /if \(over\(e, mx, my\)\)/);
    assert.match(click, /dragging = e\.id\(\)/);
    assert.match(click, /setDragging\(true\)/);
    assert.doesNotMatch(click, /setEnabled\(option\.key\(\)/);
  }
});

test('saturation uses a scale-independent AppleSkin-style gold food-icon outline', () => {
  for (const relative of [
    'game-mod/src/main/java/com/mergeclient/pvp/SaturationMeter.java',
    'compatibility/26-common/java/com/mergeclient/pvp/SaturationMeter.java'
  ]) {
    const meter = fs.readFileSync(path.join(ROOT, relative), 'utf8');
    assert.match(meter, /return Math\.min\(7, Math\.round\(points \* 3\.5f\)\)/);
    assert.match(meter, /ignoredHudScalePercent/);
    assert.match(meter, /isOutlinePixel\(int x, int y, int visibleWidth\)/);
  }
  const mixins = [
    'game-mod/src/main/java/com/mergeclient/pvp/mixin/InGameHudMixin.java',
    ...['26.1', '26.2', '26.3'].map(v => `compatibility/${v}/java/com/mergeclient/pvp/mixin/InGameHudMixin.java`)
  ];
  for (const relative of mixins) {
    const source = fs.readFileSync(path.join(ROOT, relative), 'utf8');
    assert.match(source, /SaturationMeter\.indicatorWidth\(saturation, i\)/);
    assert.match(source, /SaturationMeter\.isOutlinePixel\(x, y, width\)/);
    const usesPixelFill = /int pixelColor = SaturationMeter\.isOutlinePixel\(x, y, width\)\s*\?\s*0xD8E9B84B : 0x52D8A83A;/.test(source)
      && /context\.fill\(left \+ 1 \+ x, top \+ 1 \+ y,[\s\S]{0,80}pixelColor\)/.test(source);
    const drawsGoldOutline = /if \(SaturationMeter\.isOutlinePixel\(x, y, width\)\)\s*context\.fill\([\s\S]{0,100}0xD8E9B84B\)/.test(source);
    assert.ok(usesPixelFill || drawsGoldOutline, `${relative} must render the gold saturation outline`);
  }
});
