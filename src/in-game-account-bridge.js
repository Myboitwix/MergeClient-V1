'use strict';

const fs = require('node:fs');
const path = require('node:path');

function encode(value) { return Buffer.from(String(value ?? ''), 'utf8').toString('base64'); }

function writeAccountsSnapshot(gameDir, accounts, selectedAccount) {
  if (!gameDir) throw new TypeError('A Minecraft game directory is required.');
  const safeAccounts = (Array.isArray(accounts) ? accounts : [])
    .filter(account => account && typeof account.name === 'string' && account.name.trim())
    .slice(0, 32);
  const lines = [`selectedB64=${encode(selectedAccount || '')}`, `account.count=${safeAccounts.length}`];
  safeAccounts.forEach((account, index) => {
    lines.push(`account.${index}.nameB64=${encode(account.name)}`);
    lines.push(`account.${index}.type=${account.type === 'microsoft' ? 'microsoft' : 'offline'}`);
  });
  const configDir = path.join(gameDir, 'config');
  fs.mkdirSync(configDir, { recursive: true });
  fs.writeFileSync(path.join(configDir, 'mergeclient-accounts.properties'), lines.join('\n') + '\n', 'utf8');
  return path.join(configDir, 'mergeclient-accounts.properties');
}

function consumeSwitchRequest(gameDir, accounts) {
  if (!gameDir) return null;
  const request = path.join(gameDir, 'config', 'mergeclient-account-switch-request.txt');
  let requested;
  try { requested = fs.readFileSync(request, 'utf8').trim(); }
  catch { return null; }
  try { fs.unlinkSync(request); } catch { /* The request is still validated below. */ }
  if (!requested || !Array.isArray(accounts)) return null;
  return accounts.find(account => account?.name === requested) || null;
}

module.exports = { writeAccountsSnapshot, consumeSwitchRequest };
