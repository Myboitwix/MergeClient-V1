'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const {
  resolveTarget,
  minimumJavaForVersion,
  targetAvailability,
  shouldEnablePvpLaunch,
  migratePvpDefault,
  requirePvpTargetAvailable
} = require('../src/compatibility');

test('every requested 1.21 release resolves to its own exact artifact', () => {
  for (let n = 1; n <= 11; n++) {
    const version = `1.21.${n}`;
    const target = resolveTarget(version);
    assert.equal(target.id, `fabric-${version}`);
    assert.equal(target.minecraftVersion, version);
    assert.equal(target.artifact, `fabric-${version}.jar`);
  }
});

test('26.x patch releases route to the correct separate port family', () => {
  assert.equal(resolveTarget('26.1').id, 'fabric-26.1');
  assert.equal(resolveTarget('26.1.2'), null, 'unbuilt patch releases must not inherit a different JAR');
  assert.equal(resolveTarget('26.2').id, 'fabric-26.2');
  assert.equal(resolveTarget('26.3').id, 'fabric-26.3');
});

test('1.8.9 resolves to the separate legacy target', () => {
  assert.equal(resolveTarget('1.8.9').id, 'legacy-1.8.9');
});

test('Java runtime baseline follows Minecraft runtime generations', () => {
  assert.equal(minimumJavaForVersion('1.8.9'), 8);
  assert.equal(minimumJavaForVersion('1.17.1'), 16);
  assert.equal(minimumJavaForVersion('1.20.4'), 17);
  assert.equal(minimumJavaForVersion('1.20.6'), 21);
  assert.equal(minimumJavaForVersion('1.21.11'), 21);
  assert.equal(minimumJavaForVersion('26.3'), 25);
});

test('missing artifacts are reported instead of loading a different-version JAR', () => {
  const result = targetAvailability('26.3', false);
  assert.equal(result.available, false);
  assert.match(result.reason, /not packaged yet/i);
});

test('launch preparation rejects missing exact artifacts for every supported target', () => {
  for (const version of ['1.21.1', '1.21.11', '26.1', '26.2', '26.3']) {
    assert.throws(
      () => requirePvpTargetAvailable(version, false),
      /no exact-version MergeClient PvP artifact.*No other version's JAR will be used/
    );
  }
  assert.equal(requirePvpTargetAvailable('26.1', true).available, true);
  assert.equal(requirePvpTargetAvailable('26.4', false).target, null);
});

const fs = require('node:fs');
const path = require('node:path');

test('1.21 PvP metadata is pinned at build time instead of claiming a broad range', () => {
  const metadata = fs.readFileSync(path.join(__dirname, '../game-mod/src/main/resources/fabric.mod.json'), 'utf8');
  assert.match(metadata, /\"minecraft\"\s*:\s*\"\$\{minecraftVersion\}\"/);
  assert.doesNotMatch(metadata, />=1\.21\.1\s*<1\.22\.0/);
});

test('compatibility manifest declares all exact 1.21 variants and built 26.x ports', () => {
  const matrix = JSON.parse(fs.readFileSync(path.join(__dirname, '../compatibility/targets.json'), 'utf8'));
  const targets = matrix.targets.filter(target => target.id.startsWith('fabric-1.21.'));
  const versions = targets.map(target => target.minecraft[0]);
  assert.equal(versions.length, 11);
  const availableBuilds = new Set(matrix.availableBuilds);
  for (const target of targets) {
    assert.equal(target.status === 'built', availableBuilds.has(target.id));
    if (!availableBuilds.has(target.id)) assert.equal(target.status, 'pending-build');
  }
  for (const version of ['26.1', '26.2', '26.3']) {
    const id = `fabric-${version}`;
    assert.equal(matrix.targets.find(target => target.id === id).status, 'built');
    assert.ok(availableBuilds.has(id));
  }
  assert.equal(matrix.targets.find(target => target.id === 'legacy-1.8.9').status, 'port-required');
});

test('launcher version cards advertise the built 26.x PvP targets instead of pending ports', () => {
  const renderer = fs.readFileSync(path.join(__dirname, '../src/renderer.js'), 'utf8');
  assert.match(renderer, /Exact-version Fabric PvP build · Java 25/);
  assert.doesNotMatch(renderer, /PvP port pending · Java 25/);
});

test('the first update migrates the old saved OFF default to ON exactly once', () => {
  const migrated = migratePvpDefault({ enablePvpMod: false, accounts: [] });
  assert.equal(migrated.enablePvpMod, true);
  assert.equal(migrated.pvpDefaultMigrated, true);
  const laterChoice = migratePvpDefault({ enablePvpMod: false, pvpDefaultMigrated: true });
  assert.equal(laterChoice.enablePvpMod, false, 'a later manual OFF choice is respected');
});

test('MergeClient PvP is enabled by default and can be explicitly disabled', () => {
  const available = targetAvailability('1.21.11', true);
  assert.equal(shouldEnablePvpLaunch({}, available), true);
  assert.equal(shouldEnablePvpLaunch({ enablePvpMod: false }, available), false);
  assert.equal(shouldEnablePvpLaunch({ enablePvpMod: true }, available), true);
  assert.equal(shouldEnablePvpLaunch({ enablePvpMod: true }, targetAvailability('1.21.11', false)), false);
  assert.equal(shouldEnablePvpLaunch({ enablePvpMod: true }, targetAvailability('26.1', true)), true);
  assert.equal(shouldEnablePvpLaunch({ enablePvpMod: true }, targetAvailability('1.8.9', true)), false);
});
