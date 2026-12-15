const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');

const { patch2111Sources } = require('../scripts/build-fabric-variants');

for (const version of ['1.21.9', '1.21.10', '1.21.11']) {
  test(`${version} click-event compatibility preserves menu release handling`, t => {
    const compatibility = patch2111Sources(version);
    t.after(() => compatibility.cleanup());

    const sourcePath = path.join(compatibility.javaDir, 'com/mergeclient/pvp/MergeMenuScreen.java');
    const source = fs.readFileSync(sourcePath, 'utf8');
    const release = source.slice(source.indexOf('public boolean mouseReleased(Click click)'));

    assert.match(source, /public boolean mouseClicked\(Click click, boolean doubled\)/);
    assert.match(source, /public boolean mouseDragged\(Click click, double dx, double dy\)/);
    assert.match(release, /boolean consumed = super\.mouseReleased\(new Click\(mx, my, click\.buttonInfo\(\)\)\);/);
    assert.match(release, /if \(activeDrag != null\) \{\s*activeDrag = null;\s*MergeClientPvP\.saveConfig\(\);\s*return true;/);
    assert.match(release, /return consumed;/);
    assert.doesNotMatch(release, /return super\.mouseReleased\(mx, my, button\);/);
  });
}
