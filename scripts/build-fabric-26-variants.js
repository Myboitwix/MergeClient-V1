#!/usr/bin/env node
'use strict';

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const ROOT = path.resolve(__dirname, '..');
const MOD_DIR = path.join(ROOT, 'game-mod-26');
const VARIANT_DIR = path.join(ROOT, 'pvp-mod', 'variants');
const VERSIONS = ['26.1', '26.2', '26.3'];
const onlyArg = process.argv.find(arg => arg.startsWith('--only='));
const onlyIndex = process.argv.indexOf('--only');
const requested = onlyArg ? onlyArg.slice('--only='.length).split(',')
  : onlyIndex >= 0 ? (process.argv[onlyIndex + 1] || '').split(',') : VERSIONS;
const selected = [...new Set(requested.map(version => version.trim()).filter(Boolean))];

if (!selected.length || selected.some(version => !VERSIONS.includes(version))) {
  console.error(`Use --only with one or more of: ${VERSIONS.join(', ')}`);
  process.exit(2);
}

async function getJson(url) {
  const response = await fetch(url, { headers: { 'User-Agent': 'MergeClient/1.1.14 (26.x build)' } });
  if (!response.ok) throw new Error(`Metadata request failed (${response.status}): ${url}`);
  return response.json();
}

async function resolveBuildMetadata(minecraftVersion) {
  const [manifest, loaderVersions, apiVersions] = await Promise.all([
    getJson('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'),
    getJson(`https://meta.fabricmc.net/v2/versions/loader/${minecraftVersion}`),
    getJson(`https://api.modrinth.com/v2/project/fabric-api/version?game_versions=${encodeURIComponent(JSON.stringify([minecraftVersion]))}&loaders=${encodeURIComponent(JSON.stringify(['fabric']))}`)
  ]);
  const release = manifest.versions.find(item => item.id === minecraftVersion && item.type === 'release');
  const loader = loaderVersions.find(item => item.loader?.stable) || loaderVersions[0];
  const api = apiVersions.find(item => item.version_type === 'release');

  if (!release) throw new Error(`Minecraft ${minecraftVersion} is not a published stable release.`);
  if (!loader?.loader?.version) throw new Error(`Fabric Loader has no build for Minecraft ${minecraftVersion}.`);
  if (!api?.version_number) throw new Error(`Fabric API has no release for Minecraft ${minecraftVersion}.`);

  return {
    minecraftVersion,
    loaderVersion: loader.loader.version,
    fabricApiVersion: api.version_number
  };
}

function sourceDirectory(version) {
  return path.join(ROOT, 'compatibility', version, 'java');
}

function runGradle(metadata, javaDir) {
  const wrapper = process.platform === 'win32' ? 'gradlew.bat' : 'gradlew';
  const args = [
    '--no-daemon', '--stacktrace',
    `-Pminecraft_version=${metadata.minecraftVersion}`,
    `-Pfabric_loader_version=${metadata.loaderVersion}`,
    `-Pfabric_api_version=${metadata.fabricApiVersion}`,
    '-Pmod_version=1.1.14',
    `-Pcompat_java_dir=${javaDir}`,
    'clean',
    'build'
  ];
  const result = spawnSync(path.join('..', 'game-mod', wrapper), args, {
    cwd: MOD_DIR,
    stdio: 'inherit',
    shell: process.platform === 'win32'
  });
  if (result.error) throw result.error;
  if (result.status !== 0) throw new Error(`Gradle failed for Minecraft ${metadata.minecraftVersion} (exit ${result.status}).`);
}

function verifyBuiltJar(jarPath, metadata) {
  const extractionDir = fs.mkdtempSync(path.join(os.tmpdir(), 'mergeclient-26-verify-'));
  try {
    const extraction = spawnSync('jar', ['--extract', '--file', jarPath, '--dir', extractionDir], {
      encoding: 'utf8'
    });
    if (extraction.error) throw extraction.error;
    if (extraction.status !== 0) {
      throw new Error(`Could not extract built JAR: ${extraction.stderr || extraction.status}`);
    }

    const entries = new Set();
    const collectEntries = directory => {
      for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
        const fullPath = path.join(directory, entry.name);
        if (entry.isDirectory()) collectEntries(fullPath);
        else if (entry.isFile()) {
          entries.add(path.relative(extractionDir, fullPath).split(path.sep).join('/'));
        }
      }
    };
    collectEntries(extractionDir);
    const readEntry = entry => fs.readFileSync(path.join(extractionDir, ...entry.split('/')));
    if (!entries.has('fabric.mod.json')) throw new Error('Built JAR is missing fabric.mod.json.');
    const mod = JSON.parse(readEntry('fabric.mod.json').toString('utf8'));
    if (mod.id !== 'mergeclient_pvp' || mod.version !== '1.1.14'
        || mod.depends?.minecraft !== metadata.minecraftVersion
        || mod.depends?.fabricloader !== `>=${metadata.loaderVersion}`
        || mod.depends?.java !== '>=25' || !mod.depends?.['fabric-api']) {
      throw new Error(`Built JAR metadata does not match Minecraft ${metadata.minecraftVersion}.`);
    }
    if (!entries.has('mergeclient-pvp.mixins.json')) throw new Error('Built JAR is missing its mixin configuration.');
    const mixins = JSON.parse(readEntry('mergeclient-pvp.mixins.json').toString('utf8'));
    if (mixins.required !== true || !Array.isArray(mixins.client)) {
      throw new Error('Built JAR mixin configuration is invalid.');
    }
    const packagePath = String(mixins.package || '').replaceAll('.', '/');
    for (const mixin of mixins.client) {
      if (!entries.has(`${packagePath}/${mixin}.class`)) {
        throw new Error(`Built JAR is missing declared mixin class ${mixin}.`);
      }
    }
    const classes = [...entries].filter(entry => entry.endsWith('.class'));
    if (!classes.length) throw new Error('Built JAR contains no Java classes.');
    if (!entries.has('com/mergeclient/pvp/MergeTitleScreen.class')) {
      throw new Error('Built JAR is missing the custom title-screen implementation.');
    }
    if (entries.has('com/mergeclient/pvp/PostFx.class')
        || entries.has('net/minecraft/client/MinecraftClient.class')
        || entries.has('assets/mergeclient_pvp/shaders/post/motion_blur.fsh')) {
      throw new Error('Built JAR contains an incompatible legacy renderer class or resource.');
    }
    const initializer = readEntry('com/mergeclient/pvp/MergeClientPvP.class');
    if (!initializer.includes(Buffer.from(`loaded for Minecraft ${metadata.minecraftVersion}`))) {
      throw new Error(`Built JAR contains the wrong or missing version-specific initializer for ${metadata.minecraftVersion}.`);
    }
    if (!entries.has('assets/mergeclient_pvp/font/inter_medium.ttf')
        || !entries.has('assets/mergeclient_pvp/font/inter_bold.ttf')
        || !entries.has('assets/mergeclient_pvp/lang/en_us.json')) {
      throw new Error('Built JAR is missing required custom font or language resources.');
    }
    for (const classPath of classes) {
      const data = readEntry(classPath);
      if (data.length < 8 || data.readUInt32BE(0) !== 0xCAFEBABE || data.readUInt16BE(6) !== 69) {
        throw new Error(`Invalid Java 25 class file in built JAR: ${classPath}`);
      }
    }
    console.log(`Verified ${metadata.minecraftVersion}: exact metadata, ${classes.length} Java 25 classes, mixins, and PvP resources.`);
  } finally {
    fs.rmSync(extractionDir, { recursive: true, force: true });
  }
}

async function buildVersion(version) {
  console.log(`\n=== MergeClient PvP build for Minecraft ${version} ===`);
  const javaDir = sourceDirectory(version);
  const javaSources = fs.existsSync(javaDir)
    ? fs.readdirSync(javaDir, { recursive: true }).filter(file => String(file).endsWith('.java'))
    : [];
  if (!javaSources.length) {
    throw new Error(`Minecraft ${version} dependencies are available, but its version-specific source port is missing; no JAR was produced.`);
  }

  const metadata = await resolveBuildMetadata(version);
  console.log(`Loader ${metadata.loaderVersion} · Fabric API ${metadata.fabricApiVersion} · Java 25 · official Minecraft names`);
  runGradle(metadata, javaDir);

  const builtJar = path.join(MOD_DIR, 'build', 'libs', `mergeclient-pvp-${version}-1.1.14.jar`);
  if (!fs.existsSync(builtJar) || fs.statSync(builtJar).size < 1024) {
    throw new Error(`Expected build output is missing or unexpectedly small: ${builtJar}`);
  }
  const destination = path.join(VARIANT_DIR, `fabric-${version}.jar`);
  const stagingDir = fs.mkdtempSync(path.join(VARIANT_DIR, `.staging-${version}-`));
  try {
    const staged = path.join(stagingDir, `fabric-${version}.jar`);
    fs.copyFileSync(builtJar, staged);
    verifyBuiltJar(staged, metadata);
    fs.renameSync(staged, destination);
  } finally {
    fs.rmSync(stagingDir, { recursive: true, force: true });
  }

  const manifestPath = path.join(ROOT, 'compatibility', 'targets.json');
  const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
  const target = manifest.targets.find(item => item.id === `fabric-${version}`);
  if (!target) throw new Error(`Compatibility manifest has no target entry for ${version}.`);
  target.status = 'built';
  target.loaderVersion = metadata.loaderVersion;
  target.fabricApiVersion = metadata.fabricApiVersion;
  manifest.availableBuilds = [...new Set([...(manifest.availableBuilds || []), `fabric-${version}`])]
    .sort((a, b) => a.localeCompare(b, undefined, { numeric: true }));
  fs.writeFileSync(manifestPath, `${JSON.stringify(manifest, null, 2)}\n`);
  console.log(`BUILT ${path.relative(ROOT, destination)}`);
}

async function main() {
  fs.mkdirSync(VARIANT_DIR, { recursive: true });
  const failures = [];
  const successful = [];
  for (const version of selected) {
    try {
      await buildVersion(version);
      successful.push(version);
    } catch (error) {
      failures.push({ version, error: error.message });
      console.error(`FAILED ${version}: ${error.message}`);
    }
  }
  console.log(`\nBuilt ${successful.length}/${selected.length} requested 26.x versions.`);
  if (failures.length) {
    console.error('Some requested versions failed; existing variants were preserved.');
    process.exitCode = 1;
  }
}

main().catch(error => {
  console.error(error.stack || error.message);
  process.exitCode = 1;
});
