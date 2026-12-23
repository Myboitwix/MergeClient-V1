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
    assert.match(source, /int button = event\.button\(\)/);
    assert.match(source, /button == InputConstants\.MOUSE_BUTTON_LEFT/);
    assert.match(source, /setDragging\(true\)/);
    assert.match(source, /setDragging\(false\)/);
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
    assert.match(source, /if \(button == InputConstants\.MOUSE_BUTTON_LEFT && handleDirectToggleClick\(mx, my\)\) return true/);
    assert.match(source, /private boolean handleDirectToggleClick\(double mx, double my\)/);
    assert.match(source, /MergeClientPvP\.setEnabled\(mod\.key\(\), !MergeClientPvP\.enabled\(mod\.key\(\), mod\.def\(\)\)\)/);
    assert.match(source, /int button = event\.button\(\)/);
    assert.match(source, /button == InputConstants\.MOUSE_BUTTON_LEFT/);
    assert.match(source, /setDragging\(true\)/);
    assert.match(source, /setDragging\(false\)/);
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


test('26.x module grids render exactly two full-width cards per row in drawing and hit testing', () => {
  for (const version of VERSIONS) {
    const source = fs.readFileSync(path.join(ROOT, `compatibility/${version}/java/com/mergeclient/pvp/MergeMenuScreen.java`), 'utf8');
    assert.equal((source.match(/int cols = 2;/g) || []).length, 2);
    assert.doesNotMatch(source, /Math\.min\(3, Math\.max\(1, \(cw \+ gap\) \/ \(208 \+ gap\)\)\)/);
  }
});

test('26.x custom module hit targets use version-aware left and right mouse buttons', () => {
  for (const version of ['26.1', '26.2', '26.3']) {
    const source = fs.readFileSync(path.join(ROOT, `compatibility/${version}/java/com/mergeclient/pvp/MergeMenuScreen.java`), 'utf8');
    assert.match(source, /hitClipButton\(x, y, w, h, top, bottom, InputConstants\.MOUSE_BUTTON_LEFT/);
    assert.match(source, /hitClipButton\(x, y, w, h, top, bottom, InputConstants\.MOUSE_BUTTON_RIGHT/);
    assert.doesNotMatch(source, /hitClipButton\(x, y, w, h, top, bottom, [01],/);
  }
});

test('26.x menu and HUD editor use the real launcher icon and MergeClient title', () => {
  for (const version of VERSIONS) {
    const menu = fs.readFileSync(path.join(ROOT, `compatibility/${version}/java/com/mergeclient/pvp/MergeMenuScreen.java`), 'utf8');
    const editor = fs.readFileSync(path.join(ROOT, `compatibility/${version}/java/com/mergeclient/pvp/HudEditorScreen.java`), 'utf8');
    assert.match(menu, /MergeClientPvP\.MOD_ID \+ ":textures\/gui\/mergeclient-icon\.png"/);
    assert.match(menu, /text\(c, \"MergeClient\"/);
    assert.match(editor, /MergeClient HUD Editor/);
    assert.doesNotMatch(editor, /MERGECLIENT HUD STUDIO|HUD STUDIO/);
  }
  assert.equal(fs.existsSync(path.join(ROOT, 'game-mod/src/main/resources/assets/mergeclient_pvp/textures/gui/mergeclient-icon.png')), true);
});

test('home activity and patch notes hide scrollbar chrome but remain wheel-scrollable', () => {
  const css = fs.readFileSync(path.join(ROOT, 'src/style.css'), 'utf8');
  assert.match(css, /\.activity-list,\s*\.patch-notes-content[\s\S]*scrollbar-width:\s*none/);
  assert.match(css, /\.activity-list::-webkit-scrollbar,\s*\.patch-notes-content::-webkit-scrollbar[\s\S]*display:\s*none/);
  assert.match(css, /overscroll-behavior:\s*contain/);
});

test('navbar collapses the hidden update column and keeps window controls in the final grid column', () => {
  const css = fs.readFileSync(path.join(ROOT, 'src/navbar.css'), 'utf8');
  assert.match(css, /\.topbar:has\(\.update-button\[hidden\]\)/);
  assert.match(css, /\.topbar:has\(\.update-button\[hidden\]\) \.window-controls\s*\{\s*grid-column:\s*3/);
});
