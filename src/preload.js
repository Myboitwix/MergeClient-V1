const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('merge', {
  minimize: () => ipcRenderer.invoke('window:minimize'), close: () => ipcRenderer.invoke('window:close'),
  checkForUpdates: () => ipcRenderer.invoke('updates:check'),
  installUpdate: () => ipcRenderer.invoke('updates:install'),
  getLatestReleaseInfo: () => ipcRenderer.invoke('updates:latest-info'),
  getAppInfo: () => ipcRenderer.invoke('app:info'),
  getMinecraftVersions: () => ipcRenderer.invoke('minecraft:versions'),
  signInMicrosoft: () => ipcRenderer.invoke('auth:microsoft-login'),
  forgetMicrosoftAccount: profileId => ipcRenderer.invoke('auth:microsoft-forget', profileId),
  getLatestWorldName: gameDir => ipcRenderer.invoke('world:latest-name', gameDir),
  onUpdateStatus: cb => ipcRenderer.on('updates:status', (_, status) => cb(status)),
  getSettings: () => ipcRenderer.invoke('settings:get'), saveSettings: s => ipcRenderer.invoke('settings:save', s),
  chooseFolder: () => ipcRenderer.invoke('dialog:folder'), chooseFile: () => ipcRenderer.invoke('dialog:file'),
  search: (q, t) => ipcRenderer.invoke('modrinth:search', q, t), lookupPlayer: name => ipcRenderer.invoke('player:lookup', name), install: (id, t, v) => ipcRenderer.invoke('modrinth:install', id, t, v), toggleFile: (p, enabled, t) => ipcRenderer.invoke('file:toggle', p, enabled, t), removeFile: p => ipcRenderer.invoke('file:remove', p),
  launch: p => ipcRenderer.invoke('game:launch', p), open: url => ipcRenderer.invoke('external:open', url), pvpStatus: version => ipcRenderer.invoke('pvp:status', version), installPvpMod: () => ipcRenderer.invoke('pvp:install'), openPvpSource: () => ipcRenderer.invoke('pvp:open-source'),
  onLog: cb => ipcRenderer.on('game:log', (_, line) => cb(line)), onClosed: cb => ipcRenderer.on('game:closed', (_, code) => cb(code)),
  onAccountSelected: cb => ipcRenderer.on('accounts:selected', (_, account) => cb(account))
});
