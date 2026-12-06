'use strict';

const fs = require('node:fs');
const path = require('node:path');

const MAX_REPORT_BYTES = 256 * 1024;
const MAX_LATEST_LOG_BYTES = 96 * 1024;

function readTail(filePath, maxBytes) {
  try {
    const stat = fs.statSync(filePath);
    const fd = fs.openSync(filePath, 'r');
    try {
      const length = Math.min(stat.size, maxBytes);
      const buffer = Buffer.alloc(length);
      fs.readSync(fd, buffer, 0, length, Math.max(0, stat.size - length));
      return buffer.toString('utf8');
    } finally {
      fs.closeSync(fd);
    }
  } catch {
    return null;
  }
}

function collectMinecraftCrashDiagnostics(gameDir, launchStartedAt = 0) {
  const sections = [];
  const crashDir = path.join(gameDir, 'crash-reports');
  let reports = [];
  try {
    reports = fs.readdirSync(crashDir, { withFileTypes: true })
      .filter(entry => entry.isFile() && /^crash-.*\.txt$/i.test(entry.name))
      .map(entry => {
        const filePath = path.join(crashDir, entry.name);
        return { filePath, mtimeMs: fs.statSync(filePath).mtimeMs };
      })
      .filter(report => report.mtimeMs >= launchStartedAt)
      .sort((a, b) => b.mtimeMs - a.mtimeMs);
  } catch { /* A missing crash-reports folder is normal. */ }

  if (reports.length) {
    const report = reports[0];
    const content = readTail(report.filePath, MAX_REPORT_BYTES);
    if (content) sections.push(`Minecraft crash report (${report.filePath}):\n${content}`);
  }

  const latestLogPath = path.join(gameDir, 'logs', 'latest.log');
  try {
    if (fs.statSync(latestLogPath).mtimeMs >= launchStartedAt) {
      const content = readTail(latestLogPath, MAX_LATEST_LOG_BYTES);
      if (content) sections.push(`Minecraft latest.log (${latestLogPath}; tail):\n${content}`);
    }
  } catch { /* A latest.log may not have been created yet. */ }

  return sections.join('\n\n') || 'No new Minecraft crash report or latest.log was found for this launch.';
}

module.exports = { collectMinecraftCrashDiagnostics };
