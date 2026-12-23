'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const ROOT = path.resolve(__dirname, '..');
const SOURCES = [
  'game-mod/src/main/java/com/mergeclient/pvp',
  'compatibility/26.1/java/com/mergeclient/pvp',
  'compatibility/26.2/java/com/mergeclient/pvp',
  'compatibility/26.3/java/com/mergeclient/pvp'
];

test('one target hit cannot increment the combo twice in a game tick on any port', t => {
  for (const source of SOURCES) {
    const classes = fs.mkdtempSync(path.join(os.tmpdir(), 'mergeclient-combo-'));
    t.after(() => fs.rmSync(classes, { recursive: true, force: true }));
    execFileSync('javac', [
      '-d', classes,
      path.join(ROOT, source, 'ComboTracker.java'),
      path.join(__dirname, 'fixtures/ComboTrackerHarness.java')
    ]);
    execFileSync('java', ['-cp', classes, 'com.mergeclient.pvp.ComboTrackerHarness']);
  }
});

test('attack callback registration is local-player-only and accepts living targets', () => {
  for (const source of SOURCES) {
    const initializer = fs.readFileSync(path.join(ROOT, source, 'MergeClientPvP.java'), 'utf8');
    assert.match(initializer, /COMBO_TRACKER\.register\(target,\s*player\.(?:age|tickCount)\)/);
    assert.match(initializer, /target instanceof (?:net\.minecraft\.world\.entity\.)?(?:LivingEntity|PlayerEntity|Player)/);
    assert.match(initializer, /player == client\.player/);
    assert.match(initializer, /COMBO_TRACKER\.expire\(client\.player\.(?:age|tickCount)\)/);
  }
});
