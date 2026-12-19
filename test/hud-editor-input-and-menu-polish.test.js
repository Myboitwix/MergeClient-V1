'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const VERSIONS = ['26.1', '26.2', '26.3'];
const MENU_PORTS = [
  'game-mod/src/main/java/com/mergeclient/pvp/MergeMenuScreen.java',
  ...VERSIONS.map(v => `compatibility/${v}/java/com/mergeclient/pvp/MergeMenuScreen.java`)
];

test('26.x HUD editor drag uses the current event pointer without re-adding deltas', () => {
  for (const version of VERSIONS) {
    const source = fs.readFileSync(path.join(ROOT, `compatibility/${version}/java/com/mergeclient/pvp/HudEditorScreen.java`), 'utf8');
    assert.match(source, /int button = event\.input\(\)/);
    assert.match(source, /mouseDragged\(MouseButtonEvent event, double dx, double dy\)/);
    assert.match(source, /double mx = event\.x\(\), my = event\.y\(\)/);
    assert.doesNotMatch(source, /dragPointerX|dragPointerY/);
    assert.match(source, /offsetX\s*=\s*\(int\)\s*mx\s*-\s*e\.x\(\)/);
    assert.match(source, /offsetY\s*=\s*\(int\)\s*my\s*-\s*e\.y\(\)/);
  }
});

test('26.x Right Shift ON/OFF switches have a direct mouse-click fallback', () => {
  for (const version of VERSIONS) {
    const source = fs.readFileSync(path.join(ROOT, `compatibility/${version}/java/com/mergeclient/pvp/MergeMenuScreen.java`), 'utf8');
    assert.match(source, /if \(button == 0 && handleDirectToggleClick\(mx, my\)\) return true/);
    assert.match(source, /private boolean handleDirectToggleClick\(double mx, double my\)/);
    assert.match(source, /MergeClientPvP\.setEnabled\(mod\.key\(\), !MergeClientPvP\.enabled\(mod\.key\(\), mod\.def\(\)\)\)/);
    assert.match(source, /int button = event\.input\(\)/);
    assert.match(source, /in\(\(int\) mx, \(int\) my, x, y, cardW, cardH\)/);
    assert.match(source, /gearX = sx - 20/);
  }
});

test('accent picker exposes the twelve actual theme accents in every menu port', () => {
  for (const file of MENU_PORTS) {
    const source = fs.readFileSync(path.join(ROOT, file), 'utf8');
    assert.match(source, /THEME_ACCENTS\s*=\s*MenuPalette\.NAMES\.stream\(\)[\s\S]*MenuPalette\.forName\(name\)\.accent\(\)/);
    assert.match(source, /"ui\.accent"\.equals\(s\.key\(\)\)\s*\?\s*THEME_ACCENTS/);
    assert.match(source, /int size = 10, gap = 3/);
    assert.match(source, /s\.type\(\) == T_COLOR \? 174/);
  }
});

test('module descriptions are rendered 10 percent larger in every menu port', () => {
  for (const file of MENU_PORTS) {
    const source = fs.readFileSync(path.join(ROOT, file), 'utf8');
    assert.match(source, /descriptionScale\s*=\s*1\.10f/);
    assert.match(source, /RenderCompat\.scale\(matrices, descriptionScale, descriptionScale, 1f\)/);
  }
});
