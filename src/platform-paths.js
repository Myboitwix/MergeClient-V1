'use strict';

const path = require('node:path');

function defaultMinecraftDirectory(platform, home, appData) {
  if (platform === 'win32') return path.win32.join(appData, '.minecraft');
  if (platform === 'darwin') return path.posix.join(home, 'Library', 'Application Support', 'minecraft');
  return path.posix.join(home, '.minecraft');
}

module.exports = { defaultMinecraftDirectory };
