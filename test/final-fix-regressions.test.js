'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const PORTS = [
  {
    id: '1.21',
    root: 'game-mod/src/main/java/com/mergeclient/pvp',
    mixinMethod: ['isGlowing', 'getTeamColorValue'],
    client: 'net.minecraft.client.MinecraftClient',
  },
  ...['26.1', '26.2', '26.3'].map(version => ({
    id: version,
    root: `compatibility/${version}/java/com/mergeclient/pvp`,
    sharedRoot: 'compatibility/26-common/java/com/mergeclient/pvp',
    mixinMethod: ['isCurrentlyGlowing', 'getTeamColor'],
    client: 'net.minecraft.client.Minecraft',
  })),
];

function read(relative) {
  return fs.readFileSync(path.join(ROOT, relative), 'utf8');
}

test('Hit Color targets the last hit living entity instead of flashing the screen', () => {
  for (const port of PORTS) {
    const shared = port.sharedRoot || port.root;
    const mixin = read(`${shared}/mixin/HitColorMixin.java`);
    const client = read(`${port.root}/MergeClientPvP.java`);
    const menu = read(`${port.root}/MergeMenuScreen.java`);
    const config = JSON.parse(read(port.id === '1.21'
      ? 'game-mod/src/main/resources/mergeclient-pvp.mixins.json'
      : 'game-mod-26/src/main/resources/mergeclient-pvp.mixins.json'));
    assert.ok(config.client.includes('HitColorMixin'), `${port.id}: mixin not registered`);
    assert.match(mixin, new RegExp(`method = "${port.mixinMethod[0]}"`));
    assert.match(mixin, new RegExp(`method = "${port.mixinMethod[1]}"`));
    assert.match(mixin, /MergeClientPvP\.isHitColorTarget/);
    assert.match(mixin, /MergeClientPvP\.hitColor\(\)/);
    assert.match(client, /target instanceof LivingEntity/);
    assert.match(client, /lastHitEntityAge/);
    assert.match(menu, /visual\.hit_color_value/);
    assert.doesNotMatch(read(`${port.root}/PvPHud.java`), /screenFlash|hitFlash|screen.*hit.*flash/i);
  }
});

test('In-game account switcher is wired in all Minecraft ports and validates through the launcher', () => {
  for (const port of PORTS) {
    const shared = port.sharedRoot || port.root;
    const screen = read(`${shared}/AccountSwitcherScreen.java`);
    const menu = read(`${port.root}/MergeMenuScreen.java`);
    assert.match(screen, /mergeclient-accounts\.properties/);
    assert.match(screen, /mergeclient-account-switch-request\.txt/);
    assert.match(menu, /new AccountSwitcherScreen\(\)/);
  }
  const bridge = read('src/in-game-account-bridge.js');
  const main = read('src/main.js');
  assert.match(bridge, /consumeSwitchRequest/);
  assert.match(bridge, /accounts\.find\(account => account\?\.name === requested\)/);
  assert.match(main, /pollInGameAccountSwitchRequest/);
  assert.match(main, /writeAccountsSnapshot\(gameDir/);
  assert.match(main, /settings\.selectedAccount = account\.name/);
});

test('HUD defaults are stacked down the left edge so the editor inspector cannot cover them', () => {
  for (const port of PORTS) {
    const hud = read(`${port.root}/PvPHud.java`);
    assert.match(hud, /int x = 8;/);
    assert.match(hud, /defaultStackY\(out\)/);
    assert.match(hud, /hud\.pos\.potions\.y", defaultStackY\(out\)/);
    assert.match(hud, /Positions are stored per module/);
  }
  const editor = read('game-mod/src/main/java/com/mergeclient/pvp/HudEditorScreen.java');
  assert.match(editor, /width - panelWidth - 8/);
  assert.doesNotMatch(editor, /HUD STUDIO|MERGECLIENT HUD STUDIO/);
});

test('Launcher removes only the PvP navigation page and keeps the Play launch action', () => {
  const html = read('src/index.html');
  const renderer = read('src/renderer.js');
  assert.doesNotMatch(html, /data-page="pvp"|id="page-pvp"/);
  assert.match(html, /data-page="play"/);
  assert.match(html, /class="play-button" id="launch"/);
  assert.match(renderer, /window\.merge\.launch\(/);
});
