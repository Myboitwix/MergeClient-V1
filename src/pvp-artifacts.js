'use strict';

const fs = require('fs');
const path = require('path');

function getArtifactRoot(isPackaged, resourcesPath, projectRoot) {
  return isPackaged ? resourcesPath : projectRoot;
}

function findBundledPvpJar(root, target) {
  if (!target) return null;
  const candidate = path.join(root, 'pvp-mod', 'variants', target.artifact);
  return fs.existsSync(candidate) ? candidate : null;
}

function disableManagedPvpMods(gameDir) {
  const modsDir = path.join(gameDir, 'mods');
  if (!fs.existsSync(modsDir)) return;
  const disabledDir = path.join(modsDir, '.mergeclient-disabled');
  for (const name of fs.readdirSync(modsDir)) {
    if (!/^mergeclient-pvp(?:[-_.][a-z0-9_.-]+)?\.jar$/i.test(name)) continue;
    fs.mkdirSync(disabledDir, { recursive: true });
    const from = path.join(modsDir, name);
    let to = path.join(disabledDir, name);
    if (fs.existsSync(to)) to = path.join(disabledDir, `${Date.now()}-${name}`);
    fs.renameSync(from, to);
  }
}

function installBundledPvpMod(root, gameDir, target) {
  const source = findBundledPvpJar(root, target);
  if (!source) throw new Error(`The MergeClient PvP build for ${target?.label || 'this Minecraft version'} is not included in this launcher package.`);
  const modsDir = path.join(gameDir, 'mods');
  fs.mkdirSync(modsDir, { recursive: true });
  disableManagedPvpMods(gameDir);
  const modTag = target.minecraftVersion || target.id;
  const targetPath = path.join(modsDir, `mergeclient-pvp-${modTag}.jar`);
  fs.copyFileSync(source, targetPath);
  return targetPath;
}

module.exports = {
  getArtifactRoot,
  findBundledPvpJar,
  disableManagedPvpMods,
  installBundledPvpMod
};
