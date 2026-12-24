import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  extractPlayPackageIds,
  googlePlaySearchUrl,
  parsePlayAppDetail,
  parsePlayCountry,
  parsePlayPackageId,
} from './googleplay-search.ts';

test('parsePlayPackageId & parsePlayCountry extract id and gl from Google Play URLs', () => {
  const url = 'https://play.google.com/store/apps/details?id=com.google.android.apps.bard&hl=zh_CN&gl=JP';
  assert.equal(parsePlayPackageId(url), 'com.google.android.apps.bard');
  assert.equal(parsePlayCountry(url), 'jp');
  assert.equal(parsePlayPackageId('https://apps.apple.com/us/app/id123456'), undefined);
  assert.equal(parsePlayCountry('Gemini'), undefined);
  assert.equal(
    googlePlaySearchUrl('Gemini', 'us'),
    'https://play.google.com/store/search?q=Gemini&c=apps&hl=en&gl=us',
  );
  assert.equal(
    googlePlaySearchUrl(url, 'us'),
    'https://play.google.com/store/apps/details?id=com.google.android.apps.bard&hl=en&gl=us',
  );
});

test('extractPlayPackageIds deduplicates and respects limit', () => {
  const html = [
    '<a href="/store/apps/details?id=com.google.android.apps.bard">A</a>',
    '<a href="/store/apps/details?id=com.google.android.apps.bard">dup</a>',
    '<a href="/store/apps/details?id=com.openai.chatgpt">B</a>',
    '<a href="/store/apps/details?id=invalid">bad</a>',
    '<a href="/store/apps/details?id=com.anthropic.claude">C</a>',
  ].join('\n');
  assert.deepEqual(extractPlayPackageIds(html, 2), ['com.google.android.apps.bard', 'com.openai.chatgpt']);
});

test('parsePlayAppDetail extracts JSON-LD metadata and normalizes play-lh icon to s128', () => {
  const html = `
    <html><head>
      <script type="application/ld+json">${JSON.stringify({
        name: 'Google Gemini',
        applicationCategory: 'PRODUCTIVITY',
        author: { name: 'Google LLC' },
        image: 'https://play-lh.googleusercontent.com/abc123=s0-br30',
      })}</script>
    </head></html>`;
  const hit = parsePlayAppDetail(html, 'com.google.android.apps.bard', 'us');
  assert.deepEqual(hit, {
    id: 'com.google.android.apps.bard',
    name: 'Google Gemini',
    icon: 'https://play-lh.googleusercontent.com/abc123=s128',
    url: 'https://play.google.com/store/apps/details?id=com.google.android.apps.bard&gl=us',
    seller: 'Google LLC',
    genre: 'Productivity',
    source: 'googleplay',
  });
});

test('parsePlayAppDetail falls back to Open Graph metadata when JSON-LD is missing', () => {
  const html = `
    <html><head>
      <meta property="og:title" content="Spotify: Music &amp; Podcasts - Apps on Google Play" />
      <meta property="og:image" content="https://play-lh.googleusercontent.com/spot999" />
    </head></html>`;
  const hit = parsePlayAppDetail(html, 'com.spotify.music', 'gb');
  assert.equal(hit?.name, 'Spotify: Music & Podcasts');
  assert.equal(hit?.icon, 'https://play-lh.googleusercontent.com/spot999=s128');
  assert.equal(hit?.source, 'googleplay');
  assert.equal(hit?.url, 'https://play.google.com/store/apps/details?id=com.spotify.music&gl=gb');
});
