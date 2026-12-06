'use strict';

function parseVersion(value) {
  const match = String(value || '').trim().replace(/^v/i, '').match(/^(\d+)\.(\d+)\.(\d+)(?:[-+].*)?$/);
  return match ? match.slice(1, 4).map(Number) : null;
}

function isNewerVersion(candidate, current) {
  const next = parseVersion(candidate);
  const installed = parseVersion(current);
  if (!next || !installed) return false;
  for (let index = 0; index < 3; index += 1) {
    if (next[index] !== installed[index]) return next[index] > installed[index];
  }
  return false;
}

function findInstallerAsset(assets, version) {
  const expected = `MergeClient-Setup-${String(version).replace(/^v/i, '')}.exe`;
  return (Array.isArray(assets) ? assets : []).find(asset => asset && asset.name === expected && typeof asset.browser_download_url === 'string') || null;
}

module.exports = { parseVersion, isNewerVersion, findInstallerAsset };
