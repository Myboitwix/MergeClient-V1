'use strict';

/**
 * MergeClient's PvP compatibility map.
 *
 * Each target is a separately compiled artifact. Do not point two Minecraft
 * families at the same JAR unless their bytecode/API compatibility has been
 * deliberately verified.
 */
const TARGETS = Object.freeze({
  'fabric-1.21': Object.freeze({
    id: 'fabric-1.21',
    family: 'fabric-remapped',
    loader: 'fabric',
    javaMin: 21,
    versions: Object.freeze(Array.from({ length: 11 }, (_, i) => `1.21.${i + 1}`)),
    label: 'Minecraft 1.21.x'
  }),
  'fabric-26.1': Object.freeze({
    id: 'fabric-26.1', family: 'fabric-unobfuscated', loader: 'fabric',
    artifact: 'fabric-26.1.jar', javaMin: 25, versions: Object.freeze(['26.1']), label: 'Minecraft 26.1'
  }),
  'fabric-26.2': Object.freeze({
    id: 'fabric-26.2', family: 'fabric-unobfuscated', loader: 'fabric',
    artifact: 'fabric-26.2.jar', javaMin: 25, versions: Object.freeze(['26.2']), label: 'Minecraft 26.2'
  }),
  'fabric-26.3': Object.freeze({
    id: 'fabric-26.3', family: 'fabric-sdl', loader: 'fabric',
    artifact: 'fabric-26.3.jar', javaMin: 25, versions: Object.freeze(['26.3']), label: 'Minecraft 26.3'
  }),
  'legacy-1.8.9': Object.freeze({
    id: 'legacy-1.8.9', family: 'legacy-fabric', loader: 'legacy-fabric',
    artifact: 'legacy-1.8.9.jar', javaMin: 8, versions: Object.freeze(['1.8.9']), label: 'Minecraft 1.8.9'
  })
});

function resolveTarget(version) {
  const value = String(version || '').trim();
  if (/^1\.21\.(?:[1-9]|1[01])$/.test(value)) {
    const base = TARGETS['fabric-1.21'];
    return Object.freeze({
      ...base,
      id: `fabric-${value}`,
      artifact: `fabric-${value}.jar`,
      minecraftVersion: value,
      label: `Minecraft ${value}`
    });
  }
  if (value === '26.1') return TARGETS['fabric-26.1'];
  if (value === '26.2') return TARGETS['fabric-26.2'];
  if (value === '26.3') return TARGETS['fabric-26.3'];
  if (value === '1.8.9') return TARGETS['legacy-1.8.9'];
  return null;
}

function minimumJavaForVersion(version) {
  const value = String(version || '').trim();
  const parts = value.match(/^(\d+)\.(\d+)(?:\.(\d+))?/);
  if (!parts) return 21;
  const major = Number(parts[1]);
  const minor = Number(parts[2]);
  const patch = Number(parts[3] || 0);
  if (major >= 26) return 25;
  if (major === 1 && minor === 21) return 21;
  if (major === 1 && minor === 20 && patch >= 5) return 21;
  if (major === 1 && minor >= 18) return 17;
  if (major === 1 && minor === 17) return 16;
  return 8;
}

function targetAvailability(version, artifactExists) {
  const target = resolveTarget(version);
  if (!target) return { target: null, available: false, reason: 'No MergeClient PvP target is defined for this Minecraft version.' };
  const available = Boolean(artifactExists);
  return {
    target,
    available,
    reason: available
      ? `${target.label} has a matching MergeClient PvP build.`
      : `${target.label} is recognized, but its version-specific MergeClient PvP build is not packaged yet.`
  };
}

function migratePvpDefault(settings) {
  const current = settings && typeof settings === 'object' ? settings : {};
  if (current.pvpDefaultMigrated === true) return current;
  return { ...current, enablePvpMod: true, pvpDefaultMigrated: true };
}

function shouldEnablePvpLaunch(settings, status) {
  return settings?.enablePvpMod !== false
    && Boolean(status?.available)
    && status?.target?.loader === 'fabric';
}

function requirePvpTargetAvailable(version, artifactExists) {
  const status = targetAvailability(version, artifactExists);
  if (status.target && !status.available) {
    throw new Error(`${status.target.label} has no exact-version MergeClient PvP artifact in this launcher package. No other version's JAR will be used.`);
  }
  return status;
}

module.exports = {
  TARGETS,
  resolveTarget,
  minimumJavaForVersion,
  targetAvailability,
  shouldEnablePvpLaunch,
  migratePvpDefault,
  requirePvpTargetAvailable
};
