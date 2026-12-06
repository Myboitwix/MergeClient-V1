'use strict';

const OWNER = 'Myboitwix';
const REPOSITORY = 'MergeClient-V1';
const API_URL = `https://api.github.com/repos/${OWNER}/${REPOSITORY}/releases/latest`;
const LATEST_URL = `https://github.com/${OWNER}/${REPOSITORY}/releases/latest`;
const ATOM_URL = `https://github.com/${OWNER}/${REPOSITORY}/releases.atom`;

function decodeEntities(value) {
  return String(value || '')
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&#x([\da-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)));
}

function htmlToText(html) {
  return decodeEntities(String(html || '')
    .replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, ' ')
    .replace(/<style\b[^>]*>[\s\S]*?<\/style>/gi, ' ')
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<h[1-6]\b[^>]*>/gi, '\n## ')
    .replace(/<\/(?:p|div|li|h[1-6]|ul|ol|blockquote)>/gi, '\n')
    .replace(/<[^>]+>/g, ' '))
    .replace(/[\t\u00a0 ]+/g, ' ')
    .replace(/\s+([.,!?;:])/g, '$1')
    .replace(/ *\n */g, '\n')
    .replace(/\n{3,}/g, '\n\n')
    .trim();
}

function extractTagFromUrl(url) {
  const match = String(url || '').match(/\/releases\/tag\/([^/?#]+)/i);
  return match ? decodeURIComponent(match[1]) : null;
}

function extractReleaseBody(html) {
  const candidates = [
    /<div\b[^>]*class="[^"]*markdown-body[^\"]*"[^>]*>([\s\S]*?)<\/div>\s*<\/div>/i,
    /<div\b[^>]*class="[^"]*release-body[^\"]*"[^>]*>([\s\S]*?)<\/div>/i
  ];
  for (const pattern of candidates) {
    const match = String(html || '').match(pattern);
    if (match) {
      const body = htmlToText(match[1]);
      if (body) return body;
    }
  }
  const description = String(html || '').match(/<meta\s+property="og:description"\s+content="([^"]*)"/i);
  return description ? decodeEntities(description[1]) : '';
}

function parseExpandedAssets(html, baseUrl = `https://github.com/${OWNER}/${REPOSITORY}`) {
  const assets = [];
  const seen = new Set();
  const pattern = /<a\b([^>]*?)href="([^"]+)"([^>]*)>([\s\S]*?)<\/a>/gi;
  let match;
  while ((match = pattern.exec(String(html || '')))) {
    const href = decodeEntities(match[2]);
    if (!/\/releases\/download\//i.test(href)) continue;
    const url = new URL(href, baseUrl).toString();
    const innerText = htmlToText(match[4]);
    const name = innerText || decodeURIComponent(url.split('/').pop().split('?')[0]);
    if (!name || seen.has(name)) continue;
    seen.add(name);
    assets.push({ name, browser_download_url: url });
  }
  return assets;
}

function releaseFromHtml(pageHtml, expandedHtml, pageUrl) {
  const tag = extractTagFromUrl(pageUrl);
  if (!tag) throw new Error('GitHub release page did not redirect to a version tag.');
  const titleMatch = String(pageHtml || '').match(/<meta\s+property="og:title"\s+content="([^"]+)"/i)
    || String(pageHtml || '').match(/<title>([^<]+)<\/title>/i);
  const name = titleMatch ? decodeEntities(titleMatch[1]).replace(/\s+[·|]\s+GitHub.*$/i, '').trim() : `MergeClient ${tag}`;
  const dateMatch = String(pageHtml || '').match(/<relative-time[^>]*datetime="([^"]+)"/i);
  return {
    tag_name: tag,
    name,
    body: extractReleaseBody(pageHtml),
    published_at: dateMatch ? dateMatch[1] : null,
    html_url: pageUrl,
    assets: parseExpandedAssets(expandedHtml, pageUrl),
    prerelease: /\b(?:alpha|beta|rc)\b/i.test(tag),
    draft: false,
    source: 'github-release-page'
  };
}

function normalizeApiRelease(release) {
  if (!release || typeof release.tag_name !== 'string') throw new Error('GitHub returned an incomplete release record.');
  return {
    tag_name: release.tag_name,
    name: release.name || `MergeClient ${release.tag_name}`,
    body: release.body || '',
    published_at: release.published_at || null,
    html_url: release.html_url || `https://github.com/${OWNER}/${REPOSITORY}/releases/tag/${release.tag_name}`,
    assets: Array.isArray(release.assets) ? release.assets.map(asset => ({
      name: asset.name,
      browser_download_url: asset.browser_download_url
    })) : [],
    prerelease: Boolean(release.prerelease),
    draft: Boolean(release.draft),
    source: 'github-api'
  };
}

async function requestText(url, fetchImpl, timeoutMs = 7000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetchImpl(url, {
      redirect: 'follow',
      signal: controller.signal,
      headers: {
        'Accept': 'application/vnd.github+json, text/html;q=0.9, application/atom+xml;q=0.8',
        'User-Agent': 'MergeClient-Updater'
      }
    });
  } finally {
    clearTimeout(timer);
  }
}

function describeHttpFailure(response, body = '') {
  const status = response?.status;
  if (status === 403 || status === 429) {
    const remaining = response.headers?.get?.('x-ratelimit-remaining');
    const reset = Number(response.headers?.get?.('x-ratelimit-reset'));
    const resetText = reset ? ` GitHub says the API limit may reset at ${new Date(reset * 1000).toLocaleTimeString()}.` : '';
    const rateLimited = remaining === '0' || /rate limit/i.test(body);
    return rateLimited
      ? `GitHub's API rate limit was reached (HTTP ${status}).${resetText} The launcher will try the public Releases page instead.`
      : `GitHub denied the API request (HTTP ${status}). This is an API access response, not proof that your internet is disconnected. The launcher will try the public Releases page instead.`;
  }
  return `GitHub returned HTTP ${status || 'unknown'}${body ? `: ${body.slice(0, 180)}` : ''}`;
}

async function getLatestRelease(options = {}) {
  const fetchImpl = options.fetchImpl || globalThis.fetch;
  if (typeof fetchImpl !== 'function') throw new Error('This Node.js runtime does not provide fetch().');
  const failures = [];

  try {
    const response = await requestText(API_URL, fetchImpl);
    if (response.ok) return normalizeApiRelease(await response.json());
    let detail = '';
    try { detail = await response.text(); } catch { /* no response body */ }
    failures.push(`REST API: ${describeHttpFailure(response, detail)}`);
  } catch (error) {
    failures.push(`REST API: ${error.name === 'AbortError' ? 'request timed out' : error.message}`);
  }

  try {
    const pageResponse = await requestText(LATEST_URL, fetchImpl);
    if (!pageResponse.ok) throw new Error(describeHttpFailure(pageResponse));
    const pageHtml = await pageResponse.text();
    const pageUrl = pageResponse.url || LATEST_URL;
    const tag = extractTagFromUrl(pageUrl);
    if (!tag) throw new Error('The latest release page did not provide a release tag.');
    let expandedHtml = '';
    try {
      const assetsResponse = await requestText(`https://github.com/${OWNER}/${REPOSITORY}/releases/expanded_assets/${encodeURIComponent(tag)}`, fetchImpl);
      if (assetsResponse.ok) expandedHtml = await assetsResponse.text();
      else failures.push(`Release assets: ${describeHttpFailure(assetsResponse)}`);
    } catch (error) {
      failures.push(`Release assets: ${error.message}`);
    }
    const release = releaseFromHtml(pageHtml, expandedHtml, pageUrl);
    if (!release.assets.length) failures.push('The public release page did not expose downloadable assets.');
    return release;
  } catch (error) {
    failures.push(`Releases page: ${error.name === 'AbortError' ? 'request timed out' : error.message}`);
  }

  try {
    const response = await requestText(ATOM_URL, fetchImpl);
    if (!response.ok) throw new Error(describeHttpFailure(response));
    const atom = await response.text();
    const entry = atom.match(/<entry>([\s\S]*?)<\/entry>/i);
    const title = entry?.[1].match(/<title[^>]*>([\s\S]*?)<\/title>/i)?.[1];
    const link = entry?.[1].match(/<link[^>]*href="([^"]+)"/i)?.[1];
    const tag = extractTagFromUrl(link);
    if (!tag) throw new Error('The Releases feed did not contain a latest release tag.');
    return {
      tag_name: tag,
      name: decodeEntities(title || `MergeClient ${tag}`),
      body: '',
      published_at: entry?.[1].match(/<updated>([^<]+)/i)?.[1] || null,
      html_url: link,
      assets: [],
      prerelease: /\b(?:alpha|beta|rc)\b/i.test(tag),
      draft: false,
      source: 'github-atom'
    };
  } catch (error) {
    failures.push(`Releases feed: ${error.name === 'AbortError' ? 'request timed out' : error.message}`);
  }

  throw new Error(`Could not read the latest GitHub release. ${failures.join(' | ')}`);
}

module.exports = {
  API_URL,
  LATEST_URL,
  decodeEntities,
  htmlToText,
  extractTagFromUrl,
  extractReleaseBody,
  parseExpandedAssets,
  releaseFromHtml,
  normalizeApiRelease,
  getLatestRelease
};
