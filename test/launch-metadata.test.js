'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { isVanillaMetadata, mergeFabricMetadata } = require('../src/launch-metadata');

test('vanilla metadata validation rejects a Fabric KnotClient profile under a vanilla ID', () => {
  const contaminated = {
    id: '1.21.4',
    mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient',
    downloads: { client: { url: 'https://example.invalid/client.jar' } },
    libraries: []
  };
  assert.equal(isVanillaMetadata(contaminated, '1.21.4'), false);
});

test('official vanilla metadata is accepted only for its matching version ID', () => {
  const vanilla = {
    id: '1.21.4',
    mainClass: 'net.minecraft.client.main.Main',
    downloads: { client: { url: 'https://example.invalid/client.jar' } },
    libraries: []
  };
  assert.equal(isVanillaMetadata(vanilla, '1.21.4'), true);
  assert.equal(isVanillaMetadata(vanilla, '1.21.5'), false);
});

test('Fabric metadata merge preserves vanilla dependencies and includes Fabric Loader libraries', () => {
  const vanilla = {
    id: '1.21.4',
    mainClass: 'net.minecraft.client.main.Main',
    downloads: { client: { url: 'client.jar' } },
    assetIndex: { id: '17' },
    assets: '17',
    libraries: [{ name: 'com.mojang:brigadier:1.3.10' }],
    arguments: { game: ['--username', '${auth_player_name}'], jvm: ['-Xmx2G'] }
  };
  const fabric = {
    id: 'fabric-loader-0.20.1-1.21.4',
    inheritsFrom: '1.21.4',
    mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient',
    libraries: [{ name: 'net.fabricmc:fabric-loader:0.20.1' }],
    arguments: { game: ['--fabric'], jvm: ['-Dfabric=true'] }
  };

  const merged = mergeFabricMetadata(vanilla, fabric, fabric.id);
  assert.equal(merged.id, fabric.id);
  assert.equal(merged.mainClass, fabric.mainClass);
  assert.equal(Object.hasOwn(merged, 'inheritsFrom'), false);
  assert.deepEqual(merged.downloads, vanilla.downloads);
  assert.deepEqual(merged.assetIndex, vanilla.assetIndex);
  assert.ok(merged.libraries.some(item => item.name === 'com.mojang:brigadier:1.3.10'));
  assert.ok(merged.libraries.some(item => item.name === 'net.fabricmc:fabric-loader:0.20.1'));
  assert.deepEqual(merged.arguments.game, ['--username', '${auth_player_name}', '--fabric']);
  assert.deepEqual(merged.arguments.jvm, ['-Xmx2G', '-Dfabric=true']);
});

test('launch handler repairs vanilla metadata and supplies merged Fabric metadata through MCLC overrides', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/main.js'), 'utf8');
  assert.match(source, /vanillaLaunchMetadata\s*=\s*await ensureVanillaVersionMetadata\(gameDir, requestedVersion\)/);
  assert.match(source, /fabricLaunchMetadata\s*=\s*await prepareFabricLaunchMetadata\(gameDir, requestedVersion, fabricProfile\)/);
  assert.match(source, /opts\.overrides\s*=\s*\{[\s\S]*?versionJson:\s*fabricLaunchMetadata\.versionJson[\s\S]*?minecraftJar:\s*fabricLaunchMetadata\.minecraftJar/);
});
