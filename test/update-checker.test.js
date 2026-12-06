const test = require('node:test');
const assert = require('node:assert/strict');
const { parseVersion, isNewerVersion, findInstallerAsset } = require('../src/update-checker');

test('parses stable semantic versions and v-prefixed tags', () => {
  assert.deepEqual(parseVersion('v1.2.3'), [1, 2, 3]);
  assert.deepEqual(parseVersion('1.2.3'), [1, 2, 3]);
  assert.equal(parseVersion('latest'), null);
});

test('detects only newer releases', () => {
  assert.equal(isNewerVersion('1.1.2', '1.1.1'), true);
  assert.equal(isNewerVersion('1.2.0', '1.1.9'), true);
  assert.equal(isNewerVersion('1.1.1', '1.1.1'), false);
  assert.equal(isNewerVersion('1.0.9', '1.1.1'), false);
});

test('selects the exact versioned Windows installer asset', () => {
  const assets = [
    { name: 'latest.yml', browser_download_url: 'https://example.test/latest.yml' },
    { name: 'MergeClient-Setup-1.2.0.exe', browser_download_url: 'https://example.test/setup.exe' }
  ];
  assert.equal(findInstallerAsset(assets, 'v1.2.0').name, 'MergeClient-Setup-1.2.0.exe');
  assert.equal(findInstallerAsset(assets, '1.3.0'), null);
});
