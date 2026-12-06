'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const {
  extractTagFromUrl,
  htmlToText,
  parseExpandedAssets,
  releaseFromHtml,
  getLatestRelease
} = require('../src/github-releases');

test('extracts the release tag from a redirected GitHub release URL', () => {
  assert.equal(extractTagFromUrl('https://github.com/Myboitwix/MergeClient-V1/releases/tag/v1.2.3'), 'v1.2.3');
});

test('converts release HTML into safe plain text', () => {
  assert.equal(htmlToText('<p>Added <strong>sessions</strong>.</p><h3>Fixed</h3><ul><li>World history</li></ul>'), 'Added sessions.\n\n## Fixed\nWorld history');
});

test('extracts downloadable release assets from GitHub expanded-assets HTML', () => {
  const html = '<a href="/Myboitwix/MergeClient-V1/releases/download/v1.2.0/MergeClient-Setup-1.2.0.exe">MergeClient-Setup-1.2.0.exe</a>';
  const assets = parseExpandedAssets(html);
  assert.equal(assets.length, 1);
  assert.equal(assets[0].name, 'MergeClient-Setup-1.2.0.exe');
  assert.equal(assets[0].browser_download_url, 'https://github.com/Myboitwix/MergeClient-V1/releases/download/v1.2.0/MergeClient-Setup-1.2.0.exe');
});

test('parses release tag, notes and assets from the public release page', () => {
  const html = '<meta property="og:title" content="MergeClient 1.2.0 · GitHub"><div class="markdown-body">### Fixed<ul><li>Updater retry</li></ul></div></div>';
  const release = releaseFromHtml(html, '<a href="/Myboitwix/MergeClient-V1/releases/download/v1.2.0/MergeClient-Setup-1.2.0.exe">MergeClient-Setup-1.2.0.exe</a>', 'https://github.com/Myboitwix/MergeClient-V1/releases/tag/v1.2.0');
  assert.equal(release.tag_name, 'v1.2.0');
  assert.match(release.name, /MergeClient 1\.2\.0/);
  assert.equal(release.assets[0].name, 'MergeClient-Setup-1.2.0.exe');
});

test('falls back to the public Releases page when the GitHub API returns HTTP 403', async () => {
  const calls = [];
  const fetchImpl = async url => {
    calls.push(url);
    if (url.includes('/releases/latest') && url.includes('api.github.com')) {
      return { ok: false, status: 403, headers: { get: name => name === 'x-ratelimit-remaining' ? '0' : null }, text: async () => 'API rate limit exceeded' };
    }
    if (url.endsWith('/releases/latest')) {
      return { ok: true, status: 200, url: 'https://github.com/Myboitwix/MergeClient-V1/releases/tag/v1.2.0', text: async () => '<meta property="og:title" content="MergeClient 1.2.0 · GitHub"><div class="markdown-body">### Fixed<ul><li>Updater retry</li></ul></div></div>' };
    }
    if (url.includes('/releases/expanded_assets/')) {
      return { ok: true, status: 200, url, text: async () => '<a href="/Myboitwix/MergeClient-V1/releases/download/v1.2.0/MergeClient-Setup-1.2.0.exe">MergeClient-Setup-1.2.0.exe</a>' };
    }
    throw new Error(`Unexpected URL ${url}`);
  };
  const release = await getLatestRelease({ fetchImpl });
  assert.equal(release.tag_name, 'v1.2.0');
  assert.equal(release.assets.length, 1);
  assert.ok(calls.some(url => url.includes('/releases/expanded_assets/')));
});
