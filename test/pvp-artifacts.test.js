'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { resolveTarget, targetAvailability } = require('../src/compatibility');
const {
  getArtifactRoot,
  findBundledPvpJar,
  installBundledPvpMod
} = require('../src/pvp-artifacts');

const PROJECT_ROOT = path.resolve(__dirname, '..');
const JAVA_25_CLASS_MAJOR = 69;

function makeTempDir(t) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'mergeclient-pvp-test-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  return dir;
}

function readJarEntry(jarPath, entry, tempRoot) {
  const extractDir = fs.mkdtempSync(path.join(tempRoot, 'jar-entry-'));
  execFileSync('jar', ['--extract', '--file', jarPath, entry], { cwd: extractDir });
  return fs.readFileSync(path.join(extractDir, entry));
}

function assertIconResources(entries, version) {
  for (let scale = 1; scale <= 6; scale++) {
    assert.ok(entries.has(`assets/mergeclient_pvp/font/icons_${scale}.json`),
      `${version} is missing icons_${scale}.json`);
  }
  assert.ok(entries.has('assets/mergeclient_pvp/textures/font/icons_1.png'),
    `${version} is missing the shared icon atlas`);
}

test('packaged and development launchers resolve artifacts from their respective roots', () => {
  assert.equal(getArtifactRoot(true, 'C:\\MergeClient\\resources', 'C:\\source'), 'C:\\MergeClient\\resources');
  assert.equal(getArtifactRoot(false, 'C:\\MergeClient\\resources', 'C:\\source'), 'C:\\source');
});

test('each 1.21 target finds only its exact bundled JAR', t => {
  const root = makeTempDir(t);
  const variants = path.join(root, 'pvp-mod', 'variants');
  fs.mkdirSync(variants, { recursive: true });
  for (let patch = 1; patch <= 11; patch++) {
    fs.writeFileSync(path.join(variants, `fabric-1.21.${patch}.jar`), `variant-${patch}`);
  }

  for (let patch = 1; patch <= 11; patch++) {
    const target = resolveTarget(`1.21.${patch}`);
    assert.equal(
      findBundledPvpJar(root, target),
      path.join(variants, `fabric-1.21.${patch}.jar`)
    );
  }
  assert.equal(findBundledPvpJar(root, resolveTarget('26.1')), null);
});

test('all 26.x targets select only their exact built artifact', t => {
  const root = makeTempDir(t);
  const variants = path.join(root, 'pvp-mod', 'variants');
  fs.mkdirSync(variants, { recursive: true });

  for (const version of ['26.1', '26.2', '26.3']) {
    fs.copyFileSync(
      path.join(PROJECT_ROOT, 'pvp-mod', 'variants', `fabric-${version}.jar`),
      path.join(variants, `fabric-${version}.jar`)
    );
    const target = resolveTarget(version);
    const artifact = findBundledPvpJar(root, target);
    assert.equal(artifact, path.join(variants, `fabric-${version}.jar`));
    assert.equal(targetAvailability(version, Boolean(artifact)).available, true);
  }
});

test('26.x JAR metadata, mixins, Java bytecode, and required resources match each exact target', t => {
  const tempRoot = makeTempDir(t);
  for (const version of ['26.1', '26.2', '26.3']) {
    const jarPath = path.join(PROJECT_ROOT, 'pvp-mod', 'variants', `fabric-${version}.jar`);
    const entries = new Set(execFileSync('jar', ['--list', '--file', jarPath], { encoding: 'utf8' })
      .split(/\r?\n/).filter(Boolean));
    assertIconResources(entries, version);
    assert.ok(entries.has('fabric.mod.json'), `${version} is missing fabric.mod.json`);
    assert.ok(entries.has('mergeclient-pvp.mixins.json'), `${version} is missing mixin metadata`);

    const metadata = JSON.parse(readJarEntry(jarPath, 'fabric.mod.json', tempRoot).toString('utf8'));
    assert.equal(metadata.id, 'mergeclient_pvp');
    assert.equal(metadata.depends.minecraft, version);
    assert.equal(metadata.depends.java, '>=25');
    assert.equal(metadata.depends.fabricloader, '>=0.20.1');
    assert.ok(metadata.depends['fabric-api']);

    const mixins = JSON.parse(readJarEntry(jarPath, 'mergeclient-pvp.mixins.json', tempRoot).toString('utf8'));
    assert.equal(mixins.required, true);
    assert.ok(Array.isArray(mixins.client) && mixins.client.length > 0);
    for (const mixin of mixins.client) {
      assert.ok(entries.has(`${mixinPackagePath(mixins.package)}/${mixin}.class`),
        `${version} is missing mixin class ${mixin}`);
    }

    const classes = [...entries].filter(entry => entry.endsWith('.class'));
    assert.ok(classes.length > 0);
    assert.ok(entries.has('com/mergeclient/pvp/MergeTitleScreen.class'));
    assert.ok(!entries.has('com/mergeclient/pvp/PostFx.class'));
    assert.ok(!entries.has('net/minecraft/client/MinecraftClient.class'));
    const initializer = readJarEntry(jarPath, 'com/mergeclient/pvp/MergeClientPvP.class', tempRoot);
    assert.equal(initializer.readUInt32BE(0), 0xCAFEBABE);
    assert.equal(initializer.readUInt16BE(6), JAVA_25_CLASS_MAJOR);
    assert.ok(initializer.includes(Buffer.from(`loaded for Minecraft ${version}`)));
    assert.ok(entries.has('assets/mergeclient_pvp/font/inter_medium.ttf'));
    assert.ok(entries.has('assets/mergeclient_pvp/font/inter_bold.ttf'));
    assert.ok(entries.has('assets/mergeclient_pvp/lang/en_us.json'));
    assert.ok(!entries.has('assets/mergeclient_pvp/shaders/post/motion_blur.fsh'));
  }
});

function mixinPackagePath(packageName) {
  return packageName.replaceAll('.', '/');
}

test('every existing 1.21.x variant remains a valid exact-version JAR', t => {
  const tempRoot = makeTempDir(t);
  for (let patch = 1; patch <= 11; patch++) {
    const version = `1.21.${patch}`;
    const jarPath = path.join(PROJECT_ROOT, 'pvp-mod', 'variants', `fabric-${version}.jar`);
    const entries = new Set(execFileSync('jar', ['--list', '--file', jarPath], { encoding: 'utf8' })
      .split(/\r?\n/).filter(Boolean));
    assert.ok(entries.has('fabric.mod.json'));
    assertIconResources(entries, version);
    const metadata = JSON.parse(readJarEntry(jarPath, 'fabric.mod.json', tempRoot).toString('utf8'));
    assert.equal(metadata.depends.minecraft, version);
  }
});

test('26.x installation copies only the selected build and preserves unmanaged mods', t => {
  const root = makeTempDir(t);
  const gameDir = path.join(root, 'game');
  const variants = path.join(root, 'bundle', 'pvp-mod', 'variants');
  const modsDir = path.join(gameDir, 'mods');
  fs.mkdirSync(variants, { recursive: true });
  fs.mkdirSync(modsDir, { recursive: true });
  fs.writeFileSync(path.join(modsDir, 'third-party-mod.jar'), 'unmanaged mod');

  for (const version of ['26.1', '26.2', '26.3']) {
    const bundleJar = path.join(variants, `fabric-${version}.jar`);
    const sourceJar = path.join(PROJECT_ROOT, 'pvp-mod', 'variants', `fabric-${version}.jar`);
    fs.copyFileSync(sourceJar, bundleJar);
    const installedPath = installBundledPvpMod(path.join(root, 'bundle'), gameDir, resolveTarget(version));
    assert.equal(installedPath, path.join(modsDir, `mergeclient-pvp-fabric-${version}.jar`));
    assert.deepEqual(fs.readFileSync(installedPath), fs.readFileSync(sourceJar));
    assert.equal(fs.readFileSync(path.join(modsDir, 'third-party-mod.jar'), 'utf8'), 'unmanaged mod');
  }
});

test('missing 26.x artifact fails explicitly without cross-version fallback', t => {
  const root = makeTempDir(t);
  const variants = path.join(root, 'pvp-mod', 'variants');
  fs.mkdirSync(variants, { recursive: true });
  fs.writeFileSync(path.join(variants, 'fabric-26.3.jar'), 'wrong exact version');

  assert.equal(findBundledPvpJar(root, resolveTarget('26.1')), null);
  assert.throws(
    () => installBundledPvpMod(root, path.join(root, 'game'), resolveTarget('26.1')),
    /build for Minecraft 26\.1 is not included/
  );
});

test('missing exact variant is not replaced by a neighboring patch', t => {
  const root = makeTempDir(t);
  const variants = path.join(root, 'pvp-mod', 'variants');
  fs.mkdirSync(variants, { recursive: true });
  fs.writeFileSync(path.join(variants, 'fabric-1.21.10.jar'), 'only neighboring build');
  assert.equal(findBundledPvpJar(root, resolveTarget('1.21.11')), null);
});

test('installation copies the selected artifact and disables only previous managed PvP JARs', t => {
  const root = makeTempDir(t);
  const gameDir = path.join(root, 'game');
  const variants = path.join(root, 'bundle', 'pvp-mod', 'variants');
  const modsDir = path.join(gameDir, 'mods');
  fs.mkdirSync(variants, { recursive: true });
  fs.mkdirSync(modsDir, { recursive: true });
  fs.writeFileSync(path.join(variants, 'fabric-1.21.11.jar'), 'selected variant');
  fs.writeFileSync(path.join(modsDir, 'mergeclient-pvp-1.21.10.jar'), 'previous variant');
  fs.writeFileSync(path.join(modsDir, 'third-party-mod.jar'), 'unmanaged mod');

  const installedPath = installBundledPvpMod(path.join(root, 'bundle'), gameDir, resolveTarget('1.21.11'));
  assert.equal(installedPath, path.join(modsDir, 'mergeclient-pvp-1.21.11.jar'));
  assert.equal(fs.readFileSync(installedPath, 'utf8'), 'selected variant');
  assert.equal(
    fs.readFileSync(path.join(modsDir, '.mergeclient-disabled', 'mergeclient-pvp-1.21.10.jar'), 'utf8'),
    'previous variant'
  );
  assert.equal(fs.readFileSync(path.join(modsDir, 'third-party-mod.jar'), 'utf8'), 'unmanaged mod');
});
