const { app, BrowserWindow, ipcMain, shell, Tray, Menu, nativeImage, safeStorage } = require('electron');
const path = require('path');
const fs = require('fs');
const https = require('https');
const { spawn } = require('child_process');
const crypto = require('crypto');
const { isNewerVersion, findInstallerAsset } = require('./update-checker');
const { getLatestRelease } = require('./github-releases');
const { Client, Authenticator } = require('minecraft-launcher-core');
const {
  resolveTarget,
  minimumJavaForVersion,
  targetAvailability,
  shouldEnablePvpLaunch,
  migratePvpDefault,
  requirePvpTargetAvailable
} = require('./compatibility');
const { defaultMinecraftDirectory } = require('./platform-paths');
const { getArtifactRoot, findBundledPvpJar, disableManagedPvpMods, installBundledPvpMod } = require('./pvp-artifacts');
const { isVanillaMetadata, mergeFabricMetadata } = require('./launch-metadata');
const { collectMinecraftCrashDiagnostics } = require('./minecraft-crash-diagnostics');
const { writeAccountsSnapshot, consumeSwitchRequest } = require('./in-game-account-bridge');

let win;
let tray = null;
let isQuitting = false;
const client = new Client();
let launchListeners = {};
let lastLaunchDiagnostics = [];
let activeLaunchLogPath = null;
const MAX_LAUNCH_DIAGNOSTICS = 160;
const defaultGameDir = () => defaultMinecraftDirectory(
  process.platform,
  app.getPath('home'),
  app.getPath('appData')
);
function rememberLaunchDiagnostic(line) {
  const value = String(line);
  lastLaunchDiagnostics.push(value);
  if (lastLaunchDiagnostics.length > MAX_LAUNCH_DIAGNOSTICS) lastLaunchDiagnostics.shift();
  if (activeLaunchLogPath) {
    try {
      fs.mkdirSync(path.dirname(activeLaunchLogPath), { recursive: true });
      fs.appendFileSync(activeLaunchLogPath, value + '\n', 'utf8');
    } catch { /* Diagnostics must never interrupt game launch. */ }
  }
  win?.webContents.send('game:log', value);
}
function getLaunchFailureDetails() {
  const useful = lastLaunchDiagnostics.filter(line => /couldn't start|failed to start|error|exception|not found|unable|invalid|missing/i.test(line));
  const tail = (useful.length ? useful : lastLaunchDiagnostics).slice(-8);
  return tail.length ? tail.join('\n') : 'The launcher library returned no Java process and supplied no diagnostic output. Check that the selected version JSON/JAR, Java runtime, and libraries exist in the selected game directory.';
}
const dataDir = () => path.join(app.getPath('userData'), 'MergeClient');
const configPath = () => path.join(dataDir(), 'settings.json');
const authVaultPath = () => path.join(dataDir(), 'auth-vault.json');
const volatileMicrosoftTokens = new Map();
let latestReleaseCache = null;
let latestReleaseCacheAt = 0;
let latestReleasePromise = null;

function readAuthVault() {
  try {
    const value = JSON.parse(fs.readFileSync(authVaultPath(), 'utf8'));
    return value && typeof value === 'object' ? value : {};
  } catch { return {}; }
}

function storeMicrosoftToken(profile, xbox) {
  if (!profile?.id || !profile?.name) throw new Error('Microsoft sign-in succeeded, but Minecraft did not return a valid Java profile.');
  const token = xbox.save();
  if (typeof token !== 'string' || !token) throw new Error('Microsoft sign-in succeeded, but its refresh token could not be saved.');
  volatileMicrosoftTokens.set(profile.id, token);
  if (!safeStorage.isEncryptionAvailable()) return false;
  const vault = readAuthVault();
  vault[profile.id] = safeStorage.encryptString(token).toString('base64');
  fs.mkdirSync(dataDir(), { recursive: true });
  fs.writeFileSync(authVaultPath(), JSON.stringify(vault, null, 2), { mode: 0o600 });
  return true;
}

function readMicrosoftToken(profileId) {
  if (volatileMicrosoftTokens.has(profileId)) return volatileMicrosoftTokens.get(profileId);
  if (!safeStorage.isEncryptionAvailable()) return null;
  const encrypted = readAuthVault()[profileId];
  if (typeof encrypted !== 'string') return null;
  try {
    const token = safeStorage.decryptString(Buffer.from(encrypted, 'base64'));
    volatileMicrosoftTokens.set(profileId, token);
    return token;
  } catch (error) {
    console.error('Could not decrypt a saved Microsoft account token:', error);
    return null;
  }
}

function removeMicrosoftToken(profileId) {
  if (!profileId) return false;
  volatileMicrosoftTokens.delete(profileId);
  const vault = readAuthVault();
  if (Object.prototype.hasOwnProperty.call(vault, profileId)) {
    delete vault[profileId];
    fs.writeFileSync(authVaultPath(), JSON.stringify(vault, null, 2), { mode: 0o600 });
  }
  return true;
}

async function microsoftLogin() {
  const { Auth } = require('msmc');
  const auth = new Auth('select_account');
  const xbox = await auth.launch('electron', { width: 520, height: 720, resizable: false });
  const minecraft = await xbox.getMinecraft();
  const profile = minecraft?.profile;
  if (!profile?.id || !profile?.name) {
    throw new Error('Microsoft sign-in completed, but no Minecraft Java profile was returned. Check that this Microsoft account owns Minecraft Java Edition or has eligible access.');
  }
  const saved = storeMicrosoftToken(profile, xbox);
  return {
    name: profile.name,
    uuid: profile.id,
    savedSecurely: saved,
    message: saved
      ? 'Microsoft account connected. Its refresh token is encrypted using Windows secure storage.'
      : 'Microsoft account connected for this launcher session, but Windows secure storage is unavailable. Sign in again after restarting MergeClient.'
  };
}

async function getMicrosoftAuthorization(account) {
  if (!account?.uuid) throw new Error(`Microsoft account ${account?.name || ''} has no saved Minecraft profile ID. Remove it and sign in again.`);
  const serialized = readMicrosoftToken(account.uuid);
  if (!serialized) throw new Error(`The secure Microsoft sign-in for ${account.name} is missing or cannot be decrypted. Open Accounts and sign in with Microsoft again.`);
  const { Auth } = require('msmc');
  const auth = new Auth('select_account');
  const xbox = await auth.refresh(serialized);
  const minecraft = await xbox.getMinecraft();
  if (!minecraft?.profile?.id || minecraft.profile.id !== account.uuid) {
    throw new Error('Microsoft returned a different Minecraft profile. Sign in again to confirm the correct account.');
  }
  // MSMC refreshes account credentials when needed. Keep the encrypted copy current.
  storeMicrosoftToken(minecraft.profile, xbox);
  return minecraft.mclc();
}

async function latestReleaseInfo() {
  if (latestReleaseCache && Date.now() - latestReleaseCacheAt < 5 * 60 * 1000) return latestReleaseCache;
  if (latestReleasePromise) return latestReleasePromise;
  latestReleasePromise = getLatestRelease().then(release => {
    latestReleaseCache = release;
    latestReleaseCacheAt = Date.now();
    return release;
  }).finally(() => { latestReleasePromise = null; });
  return latestReleasePromise;
}

function findLatestWorldName(gameDir) {
  const savesDir = path.join(gameDir || defaultGameDir(), 'saves');
  try {
    const candidates = fs.readdirSync(savesDir, { withFileTypes: true })
      .filter(entry => entry.isDirectory())
      .map(entry => {
        const folder = path.join(savesDir, entry.name);
        const levelDat = path.join(folder, 'level.dat');
        const fallback = path.join(folder, 'level.dat_old');
        let stamp = 0;
        try { stamp = fs.statSync(levelDat).mtimeMs; }
        catch { try { stamp = fs.statSync(fallback).mtimeMs; } catch { stamp = fs.statSync(folder).mtimeMs; } }
        return { name: entry.name, stamp };
      })
      .sort((a, b) => b.stamp - a.stamp);
    return candidates[0]?.name || null;
  } catch { return null; }
}
function readSettings() {
  try { return JSON.parse(fs.readFileSync(configPath(), 'utf8')); }
  catch { return { gameDir: defaultGameDir(), javaPath: '', minRam: 2, maxRam: 4, width: 1280, height: 720, accent: '#4ca8ff', theme: 'midnight', accounts: [{ name: 'Player', type: 'offline' }], selectedAccount: 'Player', version: DEFAULT_MINECRAFT_VERSION, mods: [], packs: [] }; }
}
function saveSettings(value) {
  fs.mkdirSync(dataDir(), { recursive: true });
  fs.writeFileSync(configPath(), JSON.stringify(value, null, 2));
  return true;
}

function pollInGameAccountSwitchRequest() {
  const settings = readSettings();
  const gameDir = settings.gameDir || defaultGameDir();
  const account = consumeSwitchRequest(gameDir, settings.accounts || []);
  if (!account) return false;
  settings.selectedAccount = account.name;
  saveSettings(settings);
  win?.webContents.send('accounts:selected', { name: account.name, type: account.type || 'offline' });
  return true;
}
function showLauncher() {
  if (!win || win.isDestroyed()) createWindow();
  if (win.isMinimized()) win.restore();
  win.show();
  win.focus();
  tray?.setToolTip('MergeClient — launcher ready');
}

function createTray() {
  if (tray) return;
  const iconPath = path.join(__dirname, '..', 'assets', process.platform === 'win32' ? 'icon.ico' : 'icon.png');
  let icon = nativeImage.createFromPath(iconPath);
  if (icon.isEmpty()) icon = nativeImage.createEmpty();
  tray = new Tray(icon);
  tray.setToolTip('MergeClient');
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: 'Open MergeClient', click: showLauncher },
    { label: 'Check for updates', click: () => checkForUpdates({ silent: false }) },
    { type: 'separator' },
    { label: 'Quit MergeClient', click: () => { isQuitting = true; app.quit(); } }
  ]));
  tray.on('double-click', showLauncher);
}

function createWindow() {
  win = new BrowserWindow({ width: 980, height: 660, minWidth: 760, minHeight: 520, frame: false, transparent: false, backgroundColor: '#101a2a', title: 'MergeClient', icon: path.join(__dirname, '..', 'assets', process.platform === 'win32' ? 'icon.ico' : 'icon.png'), webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false } });
  win.loadFile(path.join(__dirname, 'index.html'));
  win.on('closed', () => { win = null; });
}
app.whenReady().then(() => {
  // Earlier builds persisted the old OFF default. Flip it ON exactly once, then respect
  // any later choice the player makes in Settings.
  const existingSettings = readSettings();
  const pvpMigratedSettings = migratePvpDefault(existingSettings);
  if (pvpMigratedSettings !== existingSettings) saveSettings(pvpMigratedSettings);
  createTray();
  createWindow();
  pollInGameAccountSwitchRequest();
  const accountRequestPoll = setInterval(pollInGameAccountSwitchRequest, 750);
  accountRequestPoll.unref?.();
  // The first updater-enabled installer is installed manually once. Later releases
  // are discovered automatically from this project's public GitHub Releases page.
  if (app.isPackaged && process.platform === 'win32') {
    setTimeout(() => checkForUpdates({ silent: true }), 5000);
  }
});
app.on('window-all-closed', () => { if (process.platform === 'darwin' && isQuitting) app.quit(); });
app.on('before-quit', () => { isQuitting = true; });
app.on('activate', () => showLauncher());



let updateCheckInProgress = false;
let pendingUpdateAssets = null;

async function checkForUpdates({ silent = false } = {}) {
  if (updateCheckInProgress) return { status: 'checking' };
  if (!app.isPackaged || process.platform !== 'win32') {
    if (!silent) await require('electron').dialog.showMessageBox(win, {
      type: 'info', title: 'MergeClient updates',
      message: 'Automatic updates are available in the installed Windows release build.'
    });
    return { status: 'unsupported' };
  }

  updateCheckInProgress = true;
  try {
    const release = await latestReleaseInfo();
    if (release.draft || release.prerelease || !isNewerVersion(release.tag_name, app.getVersion())) {
      if (!silent) await require('electron').dialog.showMessageBox(win, {
        type: 'info', title: 'MergeClient updates', message: `You're up to date. Installed version: ${app.getVersion()}.`
      });
      return { status: 'up-to-date', latest: release.tag_name };
    }

    const installer = findInstallerAsset(release.assets, release.tag_name);
    const checksumAsset = installer && release.assets?.find(asset => asset.name === `${installer.name}.sha256`);
    if (!installer || !checksumAsset) throw new Error(`MergeClient ${release.tag_name} is newer, but its release is missing the exact Windows installer or SHA-256 checksum.`);

    pendingUpdateAssets = { installer, checksumAsset, version: release.tag_name };
    win?.webContents.send('updates:status', { status: 'available', version: release.tag_name });
    if (!silent) return { status: 'available', version: release.tag_name };
    return { status: 'available', version: release.tag_name };
  } catch (error) {
    console.error('MergeClient update check failed:', error);
    const message = error.message || String(error);
    win?.webContents.send('updates:status', { status: 'error', message });
    if (!silent) {
      const { dialog } = require('electron');
      const owner = win && !win.isDestroyed() ? win : undefined;
      await dialog.showMessageBox(owner, { type: 'warning', title: 'MergeClient update check failed', message: 'MergeClient could not retrieve release information from GitHub.', detail: `${message}\n\nRetry later or check the GitHub Releases page.`, buttons: ['OK'] });
    }
    return { status: 'error', error: message };
  } finally { updateCheckInProgress = false; }
}

async function installAvailableUpdate() {
  if (!pendingUpdateAssets) return { status: 'error', error: 'No verified update is currently available. Check for updates again.' };
  const { installer, checksumAsset } = pendingUpdateAssets;
  try {
    win?.webContents.send('updates:status', { status: 'installing' });
    const [installerResponse, checksumResponse] = await Promise.all([
      fetch(installer.browser_download_url, { headers: { 'User-Agent': 'MergeClient-Updater' } }),
      fetch(checksumAsset.browser_download_url, { headers: { 'User-Agent': 'MergeClient-Updater' } })
    ]);
    if (!installerResponse.ok || !checksumResponse.ok) throw new Error(`Could not download the update assets from GitHub (installer HTTP ${installerResponse.status}, checksum HTTP ${checksumResponse.status}).`);
    const [installerBuffer, checksumText] = await Promise.all([
      installerResponse.arrayBuffer(), checksumResponse.text()
    ]);
    const expectedHash = checksumText.trim().split(/\s+/)[0].toLowerCase();
    const actualHash = crypto.createHash('sha256').update(Buffer.from(installerBuffer)).digest('hex');
    if (!/^[a-f0-9]{64}$/.test(expectedHash) || actualHash !== expectedHash) {
      throw new Error('The downloaded installer failed its SHA-256 integrity check. It was not run.');
    }

    const installerPath = path.join(app.getPath('temp'), installer.name);
    fs.writeFileSync(installerPath, Buffer.from(installerBuffer));
    const child = spawn(installerPath, [], { detached: true, stdio: 'ignore', windowsHide: false });
    child.on('error', error => require('electron').dialog.showErrorBox('Could not start update installer', error.message));
    child.unref();
    isQuitting = true;
    app.quit();
    return { status: 'installing' };
  } catch (error) {
    const message = error.message || String(error);
    win?.webContents.send('updates:status', { status: 'error', message });
    return { status: 'error', error: message };
  }
}

ipcMain.handle('updates:check', () => checkForUpdates({ silent: false }));
ipcMain.handle('updates:install', () => installAvailableUpdate());
ipcMain.handle('updates:latest-info', async () => latestReleaseInfo());
ipcMain.handle('app:info', () => {
  let notes = null;
  try { notes = JSON.parse(fs.readFileSync(path.join(__dirname, 'release-notes.json'), 'utf8')); }
  catch (error) { console.warn('Could not load bundled patch notes:', error.message); }
  return { version: app.getVersion() || require('../package.json').version || '1.1.7', platform: process.platform, notes };
});
ipcMain.handle('auth:microsoft-login', () => microsoftLogin());
ipcMain.handle('auth:microsoft-forget', (_, profileId) => removeMicrosoftToken(String(profileId || '')));
ipcMain.handle('world:latest-name', (_, gameDir) => findLatestWorldName(gameDir));
ipcMain.handle('window:minimize', () => win.minimize());
ipcMain.handle('window:close', () => win.close());
ipcMain.handle('settings:get', () => readSettings());
ipcMain.handle('settings:save', (_, s) => saveSettings(s));
ipcMain.handle('dialog:folder', async () => {
  const { dialog } = require('electron');
  const result = await dialog.showOpenDialog(win, { properties: ['openDirectory', 'createDirectory'] });
  return result.canceled ? null : result.filePaths[0];
});
ipcMain.handle('dialog:file', async () => {
  const { dialog } = require('electron');
  const result = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: [{ name: 'Java', extensions: ['exe', ''] }] });
  return result.canceled ? null : result.filePaths[0];
});
ipcMain.handle('player:lookup', async (_, username) => {
  const clean = String(username || '').trim();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(clean)) throw new Error('Invalid Minecraft username');
  const response = await fetch(`https://api.mojang.com/users/profiles/minecraft/${encodeURIComponent(clean)}`);
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`Mojang API returned ${response.status}`);
  return response.json();
});

ipcMain.handle('modrinth:search', async (_, query = '', type = 'mod') => {
  const projectType = ['mod', 'resourcepack', 'modpack'].includes(type) ? type : 'mod';
  const facets = `[["project_type:${projectType}"]]`;
  const cleanQuery = String(query || '').trim();
  const index = cleanQuery ? 'relevance' : 'downloads';
  const url = `https://api.modrinth.com/v2/search?query=${encodeURIComponent(cleanQuery)}&facets=${encodeURIComponent(facets)}&limit=24&index=${index}`;
  const response = await fetch(url, { headers: { 'User-Agent': 'MergeClient/1.1.7 (launcher)' } });
  if (!response.ok) throw new Error(`Modrinth returned ${response.status}`);
  return response.json();
});

ipcMain.handle('minecraft:versions', async () => {
  const response = await fetch('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json', { headers: { 'User-Agent': 'MergeClient/1.1.7' } });
  if (!response.ok) throw new Error(`Minecraft version manifest returned HTTP ${response.status}`);
  const manifest = await response.json();
  return (manifest.versions || []).filter(item => item.type === 'release').map(item => ({ id: item.id, type: item.type, releaseTime: item.releaseTime }));
});
ipcMain.handle('modrinth:install', async (_, projectId, type = 'mod', gameVersion = '1.21.4') => {
  type = ['mod', 'resourcepack', 'modpack'].includes(type) ? type : 'mod';
  const loaderPart = type === 'resourcepack' || type === 'modpack' ? '' : `&loaders=${encodeURIComponent(JSON.stringify(['fabric']))}`;
  const url = `https://api.modrinth.com/v2/project/${encodeURIComponent(projectId)}/version?game_versions=${encodeURIComponent(JSON.stringify([gameVersion]))}${loaderPart}`;
  const response = await fetch(url, { headers: { 'User-Agent': 'MergeClient/0.1.0 (launcher)' } });
  if (!response.ok) throw new Error(`Could not fetch project versions (${response.status})`);
  const versions = await response.json();
  if (!versions.length) throw new Error('No Fabric release found for this Minecraft version. Try another version or loader.');
  const file = versions[0].files.find(f => f.primary) || versions[0].files[0];
  const s = readSettings();
  const folder = path.join(s.gameDir || defaultGameDir(), type === 'resourcepack' ? 'resourcepacks' : type === 'modpack' ? 'modpacks' : 'mods');
  fs.mkdirSync(folder, { recursive: true });
  const target = path.join(folder, file.filename);
  await new Promise((resolve, reject) => {
    const req = https.get(file.url, res => {
      if (res.statusCode !== 200) return reject(new Error(`Download failed (${res.statusCode})`));
      const out = fs.createWriteStream(target); res.pipe(out); out.on('finish', () => out.close(resolve));
    });
    req.on('error', reject);
  });
  return { filename: file.filename, path: target, version: versions[0].version_number };
});
const DEFAULT_MINECRAFT_VERSION = '1.21.4';

function findFabricProfile(gameDir, minecraftVersion) {
  const versionsDir = path.join(gameDir, 'versions');
  if (!fs.existsSync(versionsDir)) return null;
  let entries;
  try { entries = fs.readdirSync(versionsDir, { withFileTypes: true }); }
  catch { return null; }
  const candidates = entries
    .filter(entry => entry.isDirectory() && entry.name.startsWith('fabric-loader-'))
    .map(entry => entry.name)
    .sort((a, b) => b.localeCompare(a, undefined, { numeric: true }));
  for (const id of candidates) {
    const metadataPath = path.join(versionsDir, id, `${id}.json`);
    try {
      const metadata = JSON.parse(fs.readFileSync(metadataPath, 'utf8'));
      if (metadata.id === id && String(metadata.inheritsFrom || '') === minecraftVersion) return id;
    } catch { /* Ignore incomplete or unrelated version folders. */ }
  }
  return null;
}

function getJavaExecutable(settings) {
  if (!settings.javaPath) return 'java';
  const configured = settings.javaPath;
  if (process.platform === 'win32' && /\\javaw?\.exe$/i.test(configured)) {
    return configured.replace(/javaw\.exe$/i, 'java.exe');
  }
  return configured;
}

function javaExecutableFromHome(home) {
  if (!home) return null;
  return path.join(home, 'bin', process.platform === 'win32' ? 'java.exe' : 'java');
}

function collectJavaCandidates(settings) {
  const candidates = [];
  const add = value => {
    if (!value) return;
    const normalized = getJavaExecutable({ javaPath: String(value) });
    if (!candidates.includes(normalized)) candidates.push(normalized);
  };
  add(settings.javaPath);

  const homeKeys = [
    'JAVA_HOME_8_X64', 'JAVA_HOME_17_X64', 'JAVA_HOME_21_X64', 'JAVA_HOME_25_X64',
    'JAVA8_HOME', 'JAVA17_HOME', 'JAVA21_HOME', 'JAVA25_HOME', 'JAVA_HOME'
  ];
  for (const key of homeKeys) add(javaExecutableFromHome(process.env[key]));

  for (const entry of String(process.env.PATH || '').split(path.delimiter)) {
    if (entry) add(path.join(entry, process.platform === 'win32' ? 'java.exe' : 'java'));
  }

  if (process.platform === 'win32') {
    const roots = [process.env.ProgramFiles, process.env['ProgramFiles(x86)'], process.env.ProgramW6432]
      .filter(Boolean);
    const vendors = ['Eclipse Adoptium', 'Microsoft', 'Java', 'Amazon Corretto', 'Zulu', 'BellSoft', 'Temurin'];
    for (const root of roots) {
      for (const vendor of vendors) {
        const folder = path.join(root, vendor);
        try {
          for (const name of fs.readdirSync(folder).sort((a, b) => b.localeCompare(a, undefined, { numeric: true }))) {
            add(javaExecutableFromHome(path.join(folder, name)));
          }
        } catch { /* Runtime vendor is not installed in this location. */ }
      }
    }
  }

  // Last resort: resolve Java from PATH using the normal platform lookup.
  add('java');
  return candidates.filter(candidate => candidate === 'java' || fs.existsSync(candidate));
}

function parseJavaMajor(output) {
  const match = output.match(/version\s+"([^"]+)"/i) || output.match(/openjdk\s+([0-9][^\s]*)/i);
  if (!match) return null;
  const text = match[1];
  const major = text.startsWith('1.') ? Number(text.split('.')[1]) : Number(text.split(/[.+-]/)[0]);
  return Number.isFinite(major) ? { major, version: text } : null;
}

async function verifyJavaRuntime(settings, minimumMajor = 21) {
  const failures = [];
  const valid = [];
  for (const executable of collectJavaCandidates(settings)) {
    try {
      const result = await runProcess(executable, ['-version']);
      const output = `${result.stderr || ''}\n${result.stdout || ''}`;
      const parsed = parseJavaMajor(output);
      if (!parsed) {
        failures.push(`${executable}: could not identify Java version`);
        continue;
      }
      if (parsed.major >= minimumMajor) valid.push({ executable, ...parsed });
      else failures.push(`${executable}: Java ${parsed.version} is older than ${minimumMajor}`);
    } catch (error) {
      failures.push(`${executable}: ${error.message}`);
    }
  }
  if (!valid.length) {
    const detail = failures.slice(0, 4).join('; ');
    throw new Error(`Minecraft ${settings.requestedVersion || ''} needs Java ${minimumMajor} or newer. MergeClient checked the selected Java, JAVA_HOME and PATH but found no compatible runtime. Install Java ${minimumMajor}+ and reopen MergeClient.${detail ? ` Details: ${detail}` : ''}`);
  }
  // Prefer the lowest usable major so older Minecraft versions do not get an unnecessarily new runtime.
  valid.sort((a, b) => a.major - b.major);
  return valid[0];
}

function runProcess(executable, args, options = {}) {
  return new Promise((resolve, reject) => {
    const child = spawn(executable, args, { windowsHide: true, ...options });
    let stdout = '', stderr = '';
    child.stdout?.on('data', chunk => { stdout += chunk.toString(); });
    child.stderr?.on('data', chunk => { stderr += chunk.toString(); });
    child.on('error', reject);
    child.on('close', code => code === 0
      ? resolve({ stdout, stderr })
      : reject(new Error((stderr || stdout || `Process exited with code ${code}`).trim())));
  });
}

async function downloadToFile(url, destination) {
  const response = await fetch(url, { headers: { 'User-Agent': 'MergeClient/0.9.0' } });
  if (!response.ok) throw new Error(`Download failed (${response.status}): ${url}`);
  const buffer = Buffer.from(await response.arrayBuffer());
  fs.mkdirSync(path.dirname(destination), { recursive: true });
  fs.writeFileSync(destination, buffer);
}

async function installFabricForVersion(gameDir, minecraftVersion, settings) {
  fs.mkdirSync(gameDir, { recursive: true });
  const existing = findFabricProfile(gameDir, minecraftVersion);
  if (existing) return existing;

  const toolsDir = path.join(dataDir(), 'tools');
  fs.mkdirSync(toolsDir, { recursive: true });
  const installerPath = path.join(toolsDir, 'fabric-installer.jar');
  if (!fs.existsSync(installerPath)) {
    const metadataResponse = await fetch('https://meta.fabricmc.net/v2/versions/installer', {
      headers: { 'User-Agent': 'MergeClient/0.9.0' }
    });
    if (!metadataResponse.ok) throw new Error(`Could not retrieve Fabric installer metadata (${metadataResponse.status}).`);
    const installers = await metadataResponse.json();
    const installer = installers.find(item => item.stable) || installers[0];
    if (!installer?.url) throw new Error('Fabric did not provide a downloadable installer URL.');
    await downloadToFile(installer.url, installerPath);
  }

  try {
    await runProcess(getJavaExecutable(settings), [
      '-jar', installerPath, 'client', '-dir', gameDir,
      '-mcversion', minecraftVersion, '-loader', 'latest', '-noprofile'
    ], { cwd: gameDir });
  } catch (error) {
    throw new Error(`Automatic Fabric installation for Minecraft ${minecraftVersion} failed. Make sure Java is installed and try again. Details: ${error.message}`);
  }

  const installed = findFabricProfile(gameDir, minecraftVersion);
  if (!installed) throw new Error(`Fabric installer finished, but no Fabric ${minecraftVersion} profile was created in ${path.join(gameDir, 'versions')}.`);
  return installed;
}


async function prepareFabricLaunchMetadata(gameDir, minecraftVersion, fabricProfile) {
  const fabricJsonPath = path.join(gameDir, 'versions', fabricProfile, `${fabricProfile}.json`);
  let fabricJson;
  try { fabricJson = JSON.parse(fs.readFileSync(fabricJsonPath, 'utf8')); }
  catch (error) { throw new Error(`Could not read Fabric profile metadata (${fabricJsonPath}): ${error.message}`); }

  // Always resolve the parent from Mojang's official metadata. A previous
  // broken install may have put Fabric metadata in the vanilla version folder.
  const vanillaLaunch = await ensureVanillaVersionMetadata(gameDir, minecraftVersion);
  const vanillaJson = vanillaLaunch.metadata;
  const vanillaJarPath = vanillaLaunch.minecraftJar;

  if (!fabricJson.mainClass) throw new Error(`Fabric profile ${fabricProfile} is missing its mainClass.`);

  // A version folder can exist even when its client JAR is missing or truncated.
  const expectedJarSize = Number(vanillaJson.downloads.client.size || 0);
  let actualJarSize = 0;
  try { actualJarSize = fs.statSync(vanillaJarPath).size; } catch { /* Download below. */ }
  if (!actualJarSize || (expectedJarSize && actualJarSize !== expectedJarSize)) {
    await downloadToFile(vanillaJson.downloads.client.url, vanillaJarPath);
    actualJarSize = fs.statSync(vanillaJarPath).size;
    if (expectedJarSize && actualJarSize !== expectedJarSize) {
      throw new Error(`Minecraft ${minecraftVersion} client JAR download is incomplete (${actualJarSize}/${expectedJarSize} bytes).`);
    }
  }

  // MCLC 3.x does not reliably resolve Fabric's inheritsFrom profile.
  // Supply a complete merged JSON through its versionJson override instead.
  const merged = mergeFabricMetadata(vanillaJson, fabricJson, fabricProfile);

  const preparedDir = path.join(dataDir(), 'launch-profiles');
  fs.mkdirSync(preparedDir, { recursive: true });
  const preparedJsonPath = path.join(preparedDir, `${fabricProfile}.json`);
  fs.writeFileSync(preparedJsonPath, JSON.stringify(merged, null, 2));
  return { versionJson: preparedJsonPath, minecraftJar: vanillaJarPath, metadata: merged };
}

async function ensureVanillaVersionMetadata(gameDir, minecraftVersion) {
  const versionsDir = path.join(gameDir, 'versions');
  const versionDir = path.join(versionsDir, minecraftVersion);
  const jsonPath = path.join(versionDir, `${minecraftVersion}.json`);
  const jarPath = path.join(versionDir, `${minecraftVersion}.jar`);
  let metadata = null;
  try { metadata = JSON.parse(fs.readFileSync(jsonPath, 'utf8')); } catch { /* Restore below. */ }

  // A previous Fabric install/launch can leave Fabric's KnotClient metadata
  // under the vanilla version ID. MCLC then launches KnotClient without the
  // Fabric libraries. Restore the official Mojang profile before vanilla play.
  if (!isVanillaMetadata(metadata, minecraftVersion)) {
    const manifestResponse = await fetch('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json', {
      headers: { 'User-Agent': 'MergeClient/1.1.10' }
    });
    if (!manifestResponse.ok) throw new Error(`Could not retrieve Minecraft version manifest (${manifestResponse.status}).`);
    const manifest = await manifestResponse.json();
    const entry = manifest.versions?.find(item => item.id === minecraftVersion);
    if (!entry?.url) throw new Error(`Minecraft ${minecraftVersion} was not found in the official version manifest.`);
    const versionResponse = await fetch(entry.url, { headers: { 'User-Agent': 'MergeClient/1.1.10' } });
    if (!versionResponse.ok) throw new Error(`Could not retrieve official Minecraft ${minecraftVersion} metadata (${versionResponse.status}).`);
    metadata = await versionResponse.json();
    if (!isVanillaMetadata(metadata, minecraftVersion)) {
      throw new Error(`Official Minecraft ${minecraftVersion} metadata did not contain a valid vanilla client profile.`);
    }
    fs.mkdirSync(versionDir, { recursive: true });
    fs.writeFileSync(jsonPath, JSON.stringify(metadata, null, 2));
  }

  const client = metadata.downloads.client;
  let jarValid = false;
  try {
    if (fs.statSync(jarPath).size > 0) {
      const expectedSha1 = String(client.sha1 || '').toLowerCase();
      jarValid = !expectedSha1 || crypto.createHash('sha1').update(fs.readFileSync(jarPath)).digest('hex') === expectedSha1;
    }
  } catch { /* Download below. */ }
  if (!jarValid) {
    await downloadToFile(client.url, jarPath);
    const expectedSha1 = String(client.sha1 || '').toLowerCase();
    if (expectedSha1 && crypto.createHash('sha1').update(fs.readFileSync(jarPath)).digest('hex') !== expectedSha1) {
      throw new Error(`Official Minecraft ${minecraftVersion} client JAR failed SHA-1 verification.`);
    }
  }
  return { versionJson: jsonPath, minecraftJar: jarPath, metadata };
}

async function ensureFabricApi(gameDir, minecraftVersion) {
  const modsDir = path.join(gameDir, 'mods');
  fs.mkdirSync(modsDir, { recursive: true });
  const endpoint = `https://api.modrinth.com/v2/project/fabric-api/version?game_versions=${encodeURIComponent(JSON.stringify([minecraftVersion]))}&loaders=${encodeURIComponent(JSON.stringify(['fabric']))}`;
  const response = await fetch(endpoint, { headers: { 'User-Agent': 'MergeClient/1.0.0' } });
  if (!response.ok) throw new Error(`Could not find Fabric API for Minecraft ${minecraftVersion} (${response.status}).`);
  const versions = await response.json();
  const selectedApi = versions.find(item => item.version_type === 'release') || versions[0];
  const file = selectedApi?.files?.find(item => item.primary) || selectedApi?.files?.[0];
  if (!file?.url || !file.filename) throw new Error(`No Fabric API release is available for Minecraft ${minecraftVersion}.`);

  const target = path.join(modsDir, file.filename);
  const disabledDir = path.join(modsDir, '.mergeclient-disabled', 'fabric-api');
  const deactivateOtherApis = () => {
    for (const name of fs.readdirSync(modsDir)) {
      if (!/^fabric-api-.*\.jar$/i.test(name) || name === file.filename) continue;
      fs.mkdirSync(disabledDir, { recursive: true });
      const from = path.join(modsDir, name);
      let to = path.join(disabledDir, name);
      if (fs.existsSync(to)) to = path.join(disabledDir, `${Date.now()}-${name}`);
      fs.renameSync(from, to);
    }
  };
  if (fs.existsSync(target) && fs.statSync(target).size > 0) {
    deactivateOtherApis();
    return target;
  }
  const temp = `${target}.mergeclient-download`;
  await downloadToFile(file.url, temp);
  if (!fs.statSync(temp).size) {
    fs.rmSync(temp, { force: true });
    throw new Error(`Fabric API download for Minecraft ${minecraftVersion} was empty.`);
  }

  // Keep only the API build matching the selected game version active. Older API
  // jars are preserved in a non-scanned backup folder so switching versions is safe.
  deactivateOtherApis();
  fs.renameSync(temp, target);
  return target;
}

function getBundledPvpJar(target) {
  const root = getArtifactRoot(app.isPackaged, process.resourcesPath, path.join(__dirname, '..'));
  return findBundledPvpJar(root, target);
}

function getPvpTargetStatus(minecraftVersion) {
  const target = resolveTarget(minecraftVersion);
  return targetAvailability(minecraftVersion, Boolean(getBundledPvpJar(target)));
}

async function preparePvpForVersion(gameDir, minecraftVersion, settings, target) {
  if (target.loader === 'legacy-fabric') {
    throw new Error('The dedicated Legacy Fabric 1.8.9 PvP port is not packaged yet.');
  }
  const fabricProfile = await installFabricForVersion(gameDir, minecraftVersion, settings);
  await ensureFabricApi(gameDir, minecraftVersion);
  const root = getArtifactRoot(app.isPackaged, process.resourcesPath, path.join(__dirname, '..'));
  installBundledPvpMod(root, gameDir, target);
  return fabricProfile;
}

function pvpEnabledMetadata(fabricMetadata, vanillaMetadata) {
  return fabricMetadata || vanillaMetadata || null;
}

ipcMain.handle('game:launch', async (_, payload) => {
  const s = readSettings();
  const gameDir = s.gameDir || defaultGameDir();
  const requestedVersion = payload.version || s.version || DEFAULT_MINECRAFT_VERSION;
  let launchVersion = requestedVersion;
  let pvpModEnabled = false;
  let fabricLaunchMetadata = null;
  let vanillaLaunchMetadata = null;
  const pvpStatus = requirePvpTargetAvailable(
    requestedVersion,
    Boolean(getBundledPvpJar(resolveTarget(requestedVersion)))
  );
  const target = pvpStatus.target;
  const javaRuntime = await verifyJavaRuntime({ ...s, requestedVersion }, minimumJavaForVersion(requestedVersion));
  const launchSettings = { ...s, javaPath: javaRuntime.executable };

  if (shouldEnablePvpLaunch(s, pvpStatus)) {
    const fabricProfile = await preparePvpForVersion(gameDir, requestedVersion, launchSettings, target);
    fabricLaunchMetadata = await prepareFabricLaunchMetadata(gameDir, requestedVersion, fabricProfile);
    launchVersion = fabricProfile;
    pvpModEnabled = true;
  } else {
    // Stable gameplay is the default: launch the requested vanilla profile and
    // move MergeClient's own PvP JAR out of the active mods folder. The custom
    // Fabric mixins are opt-in until each version has passed real gameplay tests.
    disableManagedPvpMods(gameDir);
    vanillaLaunchMetadata = await ensureVanillaVersionMetadata(gameDir, requestedVersion);
  }

  const accountName = payload.account || s.selectedAccount || 'Player';
  const account = (s.accounts || []).find(item => item.name === accountName) || { name: accountName, type: 'offline' };
  // The in-game picker can switch the selected saved identity for the NEXT launch.
  // Only public profile names/types cross into the game directory; Microsoft tokens stay in safeStorage.
  writeAccountsSnapshot(gameDir, s.accounts || [account], account.name);
  const authorization = account.type === 'microsoft'
    ? await getMicrosoftAuthorization(account)
    : Authenticator.getAuth(accountName);
  const opts = {
    authorization,
    window: { width: s.width || 1280, height: s.height || 720 },
    root: gameDir,
    version: pvpModEnabled
      ? { number: requestedVersion, type: 'release', custom: launchVersion }
      : { number: launchVersion, type: 'release' },
    memory: { max: `${s.maxRam || 4}G`, min: `${s.minRam || 2}G` }
  };
  // MCLC's `version.custom` selects the installed Fabric profile JSON/JAR while
  // `version.number` stays the base Minecraft version. This lets MCLC resolve
  // the profile's inherited vanilla metadata and Fabric libraries together.
  opts.javaPath = javaRuntime.executable;
  if (pvpModEnabled && fabricLaunchMetadata) {
    opts.overrides = {
      versionJson: fabricLaunchMetadata.versionJson,
      minecraftJar: fabricLaunchMetadata.minecraftJar
    };
  }

  // Replace only MergeClient's own listeners; leave any launcher-core listeners intact.
  for (const [event, handler] of Object.entries(launchListeners)) client.off(event, handler);
  return new Promise((resolve, reject) => {
    lastLaunchDiagnostics = [];
    activeLaunchLogPath = path.join(dataDir(), 'logs', 'launch-latest.log');
    const launchStartedAt = Date.now();
    try {
      fs.mkdirSync(path.dirname(activeLaunchLogPath), { recursive: true });
      const selectedMetadata = pvpEnabledMetadata(fabricLaunchMetadata, vanillaLaunchMetadata);
      fs.writeFileSync(activeLaunchLogPath, `MergeClient launch ${new Date().toISOString()}\nGame directory: ${gameDir}\nMinecraft: ${requestedVersion}\nLaunch profile: ${launchVersion}\nProfile JSON: ${selectedMetadata?.versionJson || 'MCLC default version metadata'}\nMain class: ${selectedMetadata?.metadata?.mainClass || (pvpModEnabled ? 'Fabric profile' : 'vanilla profile')}\nFabric libraries: ${pvpModEnabled ? (selectedMetadata?.metadata?.libraries || []).filter(item => /fabric-loader/.test(item.name || '')).map(item => item.name).join(', ') : 'not required'}\nJava: ${javaRuntime.version} (${javaRuntime.executable})\nPvP target: ${target?.id || 'none'}\nPvP mod requested: ${s.enablePvpMod !== false}\n` , 'utf8');
    } catch { /* Continue launch even if diagnostics cannot be written. */ }
    let settled = false;
    let childProcess = null;
    const fail = error => {
      if (settled) return;
      settled = true;
      reject(error instanceof Error ? error.message : String(error));
    };
    launchListeners = {
      debug: line => rememberLaunchDiagnostic(line),
      data: line => rememberLaunchDiagnostic(line),
      close: code => { win?.webContents.send('game:closed', code); tray?.setToolTip('MergeClient — Minecraft closed'); },
      error: err => fail(err?.message || err || 'Minecraft launcher reported an unknown error')
    };
    for (const [event, handler] of Object.entries(launchListeners)) client.on(event, handler);

    // minecraft-launcher-core resolves launch() with the spawned ChildProcess.
    // Do not report success merely because its preparation promise resolved.
    client.launch(opts).then(async child => {
      childProcess = child;
      if (!child || typeof child.pid !== 'number') {
        fail(`Minecraft launcher finished preparation but did not create a Java process.\n\nLaunch diagnostics:\n${getLaunchFailureDetails()}`);
        return;
      }
      if (child.exitCode !== null || child.signalCode !== null) {
        fail(`Java started but exited immediately (code: ${child.exitCode}, signal: ${child.signalCode || 'none'}).\n\nLaunch diagnostics:\n${getLaunchFailureDetails()}\n\nFull log: ${activeLaunchLogPath}`);
        return;
      }
      child.stdout?.on('data', chunk => rememberLaunchDiagnostic(`[JAVA stdout] ${chunk.toString().trimEnd()}`));
      child.stderr?.on('data', chunk => rememberLaunchDiagnostic(`[JAVA stderr] ${chunk.toString().trimEnd()}`));
      child.once('error', error => fail(`Could not start Java: ${error.message}\n\nFull log: ${activeLaunchLogPath}`));
      child.once('exit', (code, signal) => {
        win?.webContents.send('game:closed', code);
        tray?.setToolTip('MergeClient — Minecraft closed');
        rememberLaunchDiagnostic(`[JAVA exit] code=${code}; signal=${signal || 'none'}`);
        try {
          const crashDetails = collectMinecraftCrashDiagnostics(gameDir, launchStartedAt - 2000);
          rememberLaunchDiagnostic(`\n===== MINECRAFT EXIT DIAGNOSTICS =====\n${crashDetails}\n===== END MINECRAFT EXIT DIAGNOSTICS =====`);
        } catch (error) {
          rememberLaunchDiagnostic(`[Crash report collection failed] ${error.message || error}`);
        }
        if (!settled) fail(`Minecraft's Java process exited during startup (code: ${code}, signal: ${signal || 'none'}).\n\nLaunch diagnostics:\n${getLaunchFailureDetails()}\n\nFull log: ${activeLaunchLogPath}`);
      });

      // Catch processes that spawn and die immediately (for example, invalid Java arguments).
      await new Promise(resolveSpawnCheck => setTimeout(resolveSpawnCheck, 750));
      if (settled) return;
      if (child.exitCode !== null || child.signalCode !== null) {
        fail(`Minecraft's Java process closed during startup (code: ${child.exitCode}, signal: ${child.signalCode || 'none'}).\n\nLaunch diagnostics:\n${getLaunchFailureDetails()}\n\nFull log: ${activeLaunchLogPath}`);
        return;
      }
      settled = true;
      // Keep the launcher alive in the Windows notification area while Minecraft runs.
      if (process.platform === 'win32' && win && !win.isDestroyed()) {
        win.hide();
        tray?.setToolTip(`MergeClient — Minecraft ${requestedVersion} is running`);
      }
      resolve({ started: true, pid: child.pid, version: requestedVersion, profile: pvpModEnabled ? launchVersion : requestedVersion, pvpMod: pvpModEnabled, pvpMessage: pvpModEnabled ? `MergeClient PvP is enabled for ${requestedVersion}.` : 'Minecraft launched in stable vanilla mode. The MergeClient PvP mod is disabled.', javaMajor: javaRuntime.major });
    }).catch(fail);
  });
});

ipcMain.handle('file:toggle', async (_, filePath, enabled, type = 'mod') => {
  const folder = path.dirname(filePath);
  const disabledDir = path.join(folder, '.mergeclient-disabled');
  fs.mkdirSync(disabledDir, { recursive: true });
  const target = enabled ? path.join(folder, path.basename(filePath)) : path.join(disabledDir, path.basename(filePath));
  if (!fs.existsSync(filePath)) throw new Error('File not found. It may have been moved or deleted outside MergeClient.');
  fs.renameSync(filePath, target);
  return target;
});
ipcMain.handle('file:remove', async (_, filePath) => {
  if (filePath && fs.existsSync(filePath)) fs.unlinkSync(filePath);
  return true;
});
ipcMain.handle('external:open', (_, url) => shell.openExternal(url));


ipcMain.handle('pvp:status', (_, version) => getPvpTargetStatus(version || readSettings().version || DEFAULT_MINECRAFT_VERSION));
ipcMain.handle('pvp:install', async () => {
  const s = readSettings();
  const gameDir = s.gameDir || defaultGameDir();
  const minecraftVersion = s.version || DEFAULT_MINECRAFT_VERSION;
  const status = getPvpTargetStatus(minecraftVersion);
  if (!status.target || !status.available) throw new Error(status.reason);
  if (status.target.loader !== 'fabric') throw new Error(`${status.target.label} requires its dedicated loader-specific build, which is not included yet.`);
  const javaRuntime = await verifyJavaRuntime({ ...s, requestedVersion: minecraftVersion }, minimumJavaForVersion(minecraftVersion));
  const launchSettings = { ...s, javaPath: javaRuntime.executable };
  await preparePvpForVersion(gameDir, minecraftVersion, launchSettings, status.target);
  const modTag = status.target.minecraftVersion || status.target.id;
  return { path: path.join(gameDir, 'mods', `mergeclient-pvp-${modTag}.jar`), message: `MergeClient PvP installed for Minecraft ${minecraftVersion}.` };
});
ipcMain.handle('pvp:open-source', () => shell.openPath(path.join(__dirname, '..', 'game-mod')));
