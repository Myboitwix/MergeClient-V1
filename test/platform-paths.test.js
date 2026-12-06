'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { defaultMinecraftDirectory } = require('../src/platform-paths');

test('default game directory uses each operating system convention', () => {
  assert.equal(defaultMinecraftDirectory('win32', 'C:\\Users\\Player', 'C:\\Users\\Player\\AppData\\Roaming'),
    'C:\\Users\\Player\\AppData\\Roaming\\.minecraft');
  assert.equal(defaultMinecraftDirectory('darwin', '/Users/player', '/Users/player/Library/Application Support'),
    '/Users/player/Library/Application Support/minecraft');
  assert.equal(defaultMinecraftDirectory('linux', '/home/player', '/home/player/.config'),
    '/home/player/.minecraft');
});
