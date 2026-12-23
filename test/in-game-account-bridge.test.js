'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { writeAccountsSnapshot, consumeSwitchRequest } = require('../src/in-game-account-bridge');

test('in-game account bridge shares profile labels only and validates switch requests', () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'mergeclient-account-bridge-'));
  try {
    const accounts = [{ name: 'Player One', type: 'offline' }, { name: 'MicrosoftUser', type: 'microsoft', token: 'MUST_NOT_LEAK' }];
    const file = writeAccountsSnapshot(root, accounts, 'Player One');
    const snapshot = fs.readFileSync(file, 'utf8');
    assert.match(snapshot, /account.count=2/);
    assert.doesNotMatch(snapshot, /MUST_NOT_LEAK|token=/i);
    fs.writeFileSync(path.join(root, 'config', 'mergeclient-account-switch-request.txt'), 'MicrosoftUser');
    assert.equal(consumeSwitchRequest(root, accounts).name, 'MicrosoftUser');
    assert.equal(fs.existsSync(path.join(root, 'config', 'mergeclient-account-switch-request.txt')), false);
    fs.writeFileSync(path.join(root, 'config', 'mergeclient-account-switch-request.txt'), 'Unknown');
    assert.equal(consumeSwitchRequest(root, accounts), null);
  } finally { fs.rmSync(root, { recursive: true, force: true }); }
});
