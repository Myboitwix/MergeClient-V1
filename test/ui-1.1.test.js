'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const renderer = fs.readFileSync(path.join(root, 'src/renderer.js'), 'utf8');
const html = fs.readFileSync(path.join(root, 'src/index.html'), 'utf8');
const css = fs.readFileSync(path.join(root, 'src/style.css'), 'utf8');
const navbar = fs.readFileSync(path.join(root, 'src/navbar.css'), 'utf8');
const main = fs.readFileSync(path.join(root, 'src/main.js'), 'utf8');
const packageJson = JSON.parse(fs.readFileSync(path.join(root, 'package.json'), 'utf8'));

test('1.21.x and 26.x versions are expandable families with exact patch entries', () => {
  assert.match(renderer, /familyMarkup\('1\.21\.x'/);
  assert.match(renderer, /familyMarkup\('26\.x'/);
  assert.match(renderer, /Array\.from\(\{length:11\}/);
  assert.match(renderer, /patch26Versions = \['26\.3','26\.2','26\.1'\]/);
  assert.match(renderer, /getMinecraftVersions\(\)/);
});

test('home layout puts equal compact Recent Activities and Patch Notes cards above the player', () => {
  const hero = html.indexOf('<div class="hero">');
  const middle = html.indexOf('<div class="middle-stack">');
  const activities = html.indexOf('class="glass mini-card activity-card"');
  const notes = html.indexOf('class="glass mini-card patch-notes-card"');
  assert.ok(middle >= 0 && middle < activities && activities < notes && notes < hero);
  assert.match(css, /middle-stack \.activity-card,.middle-stack \.patch-notes-card\{height:clamp\(170px,27vh,235px\)/);
  assert.doesNotMatch(html, /friends-card|profile-card|friend-name|friends-list/);
  assert.doesNotMatch(html, /<aside class="right-stack"/);
  assert.match(html, /id="profile-edit-name"/);
});

test('Modpacks discovery stays inside Mods and downloads Modrinth modpack archives', () => {
  assert.match(html, /id="modpacks-toggle"/);
  assert.match(html, /id="modpacks-panel"/);
  assert.doesNotMatch(html.match(/<nav class="tabs">([\s\S]*?)<\/nav>/)?.[1] || '', /Modpacks/i);
  assert.match(renderer, /window\.merge\.search\(query,'modpack'\)/);
  assert.match(main, /project_type:\$\{projectType\}/);
  assert.match(main, /type === 'modpack' \? 'modpacks'/);
});

test('3D player preview rotates as a complete model using drag controls', () => {
  assert.match(renderer, /viewer\.controls\.enableRotate=true/);
  assert.match(renderer, /viewer\.controls\.enablePan=false/);
  assert.doesNotMatch(renderer, /viewer\.controls\.enableRotate=false/);
});

test('launcher backgrounds rotate on every launcher start and avoid immediate repeats', () => {
  assert.match(renderer, /const previousWallpaper=Number\(settings\.shaderWallpaperIndex\)/);
  assert.match(renderer, /nextWallpaper===previousWallpaper/);
  assert.match(renderer, /applyShaderWallpaper\(nextWallpaper\)/);
  assert.doesNotMatch(renderer, /successfulGameLaunches%5/);
});

test('Modrinth loads popular results without a search term', () => {
  assert.match(main, /const index = cleanQuery \? 'relevance' : 'downloads'/);
  assert.match(renderer, /search\('mod'\);search\('resourcepack'\)/);
  assert.doesNotMatch(renderer, /if\(!q\)return toast\('Enter a search term/);
});

test('patch notes and app version have safe local fallbacks', () => {
  assert.match(renderer, /FALLBACK_APP_VERSION='1\.1\.15'/);
  assert.match(renderer, /renderPatchNotes\(fallbackNotes,FALLBACK_APP_VERSION\)/);
  assert.match(main, /require\('\.\.\/package\.json'\)\.version/);
});

test('player preview is resized proportionally with ResizeObserver', () => {
  assert.match(renderer, /new ResizeObserver/);
  assert.match(renderer, /viewer\.setSize\(/);
  assert.match(css, /height:clamp\(220px,38vh,340px\)/);
});

test('Recent Activities stores only world/server play sessions and duration', () => {
  assert.match(renderer, /Connecting to\|Connected to/);
  assert.match(renderer, /Starting integrated minecraft server/);
  assert.match(renderer, /finishServerSession\('game closed'\)/);
  assert.match(renderer, /Date\.now\(\)-activeServerSession\.startedAt/);
  assert.match(renderer, /filter\(item=>item&&item\.sessionId&&item\.startedAt\)/);
  assert.doesNotMatch(renderer, /addActivity\('Minecraft launch/);
  assert.doesNotMatch(renderer, /addActivity\('Friend added/);
});

test('Microsoft sign-in uses MSMC and encrypts saved account tokens in Electron safeStorage', () => {
  assert.match(main, /new Auth\('select_account'\)/);
  assert.match(main, /auth\.launch\('electron'/);
  assert.match(main, /minecraft\.mclc\(\)/);
  assert.match(main, /safeStorage\.encryptString/);
  assert.match(main, /safeStorage\.decryptString/);
});

test('version footer is runtime-driven and patch notes have a dynamic container', () => {
  assert.match(html, /id="footer-version"/);
  assert.match(html, /id="patch-notes-content"/);
  assert.doesNotMatch(html, /MERGECLIENT\s*<b>0\.9\.0<\/b>/);
  assert.match(renderer, /window\.merge\.getAppInfo\(\)/);
});

test('home layout remains responsive at smaller launcher widths', () => {
  assert.match(css, /@media\(max-width:850px\)/);
  assert.match(css, /\.middle-stack/);
});

test('small launcher navbar reserves a full window-control column even when updates are hidden', () => {
  assert.match(navbar, /@media \(max-width: 760px\)[\s\S]*?\.update-button \{\s*grid-column: 3;/);
  assert.match(navbar, /@media \(max-width: 760px\)[\s\S]*?\.window-controls \{\s*grid-column: 4;/);
  assert.match(navbar, /@media \(max-width: 420px\)[\s\S]*?\.update-button \{ grid-column: 3;/);
  assert.match(navbar, /@media \(max-width: 420px\)[\s\S]*?\.window-controls \{ grid-column: 4;/);
  assert.match(navbar, /\.window-controls button \{[\s\S]*?flex: 0 0 28px/);
});

test('launcher navbar uses responsive SVG navigation and packaged Inter typography', () => {
  assert.match(html, /href="navbar\.css"/);
  assert.match(navbar, /font-family: Inter/);
  assert.match(navbar, /font-display: swap/);
  assert.match(navbar, /mask-image: url\("data:image\/svg\+xml/);
  for (const page of ['play', 'mods', 'packs', 'versions', 'accounts', 'settings']) {
    assert.match(navbar, new RegExp(`\\.tab\\[data-page="${page}"\\]::before`));
  }
  assert.match(navbar, /@media \(max-width: 850px\)/);
  assert.match(navbar, /grid-template-columns: minmax\(120px, auto\) minmax\(0, 1fr\) 34px auto/);
  assert.match(navbar, /grid-template-columns: minmax\(0, auto\) minmax\(0, 1fr\) auto auto/);
  assert.match(navbar, /\.tab\.active::after/);
  assert.match(navbar, /\.tab:focus-visible/);
  const nav = html.match(/<nav class="tabs"[^>]*>([\s\S]*?)<\/nav>/)?.[1];
  assert.ok(nav, 'Main navigation must exist');
  const buttons = [...nav.matchAll(/<button\b[^>]*>([\s\S]*?)<\/button>/g)];
  assert.equal(buttons.length, 6, 'Each remaining navigation page must have one button');
  for (const [, contents] of buttons) {
    assert.match(contents, /^<span>[^<]+<\/span>$/, 'Navigation item must contain only its text label; CSS supplies its sole icon');
  }
  assert.doesNotMatch(nav, /[◈⚔▦▧⬡♙⚙]/, 'Unicode glyphs must not duplicate the SVG icons');
  assert.match(navbar, /grid-template-columns: minmax\(120px, auto\) minmax\(0, 1fr\) 34px auto/);
  assert.match(navbar, /@media \(max-width: 640px\)/);
  assert.doesNotMatch(navbar, /\.tab\s*\{[^}]*font-size:\s*11px/s, 'Parent tab font-size must not expose direct icon text nodes');
  assert.doesNotMatch(css, /@import url\('https:\/\/fonts\.googleapis\.com/);
  for (const asset of [
    'game-mod/src/main/resources/assets/mergeclient_pvp/font/inter_medium.ttf',
    'game-mod/src/main/resources/assets/mergeclient_pvp/font/inter_bold.ttf',
    'game-mod/src/main/resources/assets/mergeclient_pvp/font/INTER-LICENSE.txt'
  ]) {
    assert.ok(packageJson.build.files.includes(asset), `${asset} must ship with the launcher`);
    assert.ok(fs.existsSync(path.join(root, asset)), `${asset} must exist`);
  }
});

test('1.1.10 retains the top-right update button wired to verified update installation', () => {
  assert.match(html, /id=\"update-button\"/);
  assert.match(renderer, /status\?\.status==='available'/);
  assert.match(renderer, /window\.merge\.installUpdate\(\)/);
  assert.match(main, /ipcMain\.handle\('updates:install'/);
  assert.match(main, /actualHash !== expectedHash/);
});
