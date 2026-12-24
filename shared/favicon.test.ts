import assert from 'node:assert/strict';
import { test } from 'node:test';
import { siteFaviconOf } from './icon.ts';
import { extractIconCandidates, extractManifestIcons } from '../worker/favicon.ts';

test('siteFaviconOf builds /api/favicon URL only for valid web domains', () => {
  assert.equal(siteFaviconOf('https://go.bbqaq.com/'), '/api/favicon?u=https%3A%2F%2Fgo.bbqaq.com%2F');
  assert.equal(siteFaviconOf('m.vistart.art/app'), '/api/favicon?u=https%3A%2F%2Fm.vistart.art%2Fapp');
  assert.equal(siteFaviconOf('http://go.bbqaq.com/'), '/api/favicon?u=https%3A%2F%2Fgo.bbqaq.com%2F');
  assert.equal(siteFaviconOf(''), undefined);
  assert.equal(siteFaviconOf('https://g'), undefined);
  assert.equal(siteFaviconOf('javascript:alert(1)'), undefined);
});

test('extractIconCandidates prioritizes SVG and apple-touch-icon over favicon.ico', () => {
  const html = `
    <html><head>
      <link rel="shortcut icon" href="/old.ico" />
      <link rel="apple-touch-icon" sizes="180x180" href="/apple-180.png" />
      <link rel="icon" type="image/svg+xml" href="/assets/bbcloud.svg" />
      <link rel="manifest" href="/site.webmanifest" />
    </head></html>`;
  const parsed = extractIconCandidates(html, 'https://go.bbqaq.com/');
  assert.equal(parsed.icons[0], 'https://go.bbqaq.com/assets/bbcloud.svg');
  assert.equal(parsed.icons[1], 'https://go.bbqaq.com/apple-180.png');
  assert.equal(parsed.manifest, 'https://go.bbqaq.com/site.webmanifest');
  assert.ok(parsed.icons.includes('https://go.bbqaq.com/favicon.ico'));
});

test('extractIconCandidates parses m.vistart.art style SVG icon tag', () => {
  const html = '<head><link rel="icon" type="image/svg+xml" href="/logo.svg" /></head>';
  const parsed = extractIconCandidates(html, 'https://m.vistart.art/app');
  assert.equal(parsed.icons[0], 'https://m.vistart.art/logo.svg');
});

test('extractManifestIcons resolves relative paths and orders by size/SVG', () => {
  const manifest = JSON.stringify({
    icons: [
      { src: 'icon-192.png', sizes: '192x192', type: 'image/png' },
      { src: 'icon-512.png', sizes: '512x512', type: 'image/png' },
      { src: 'logo.svg', sizes: 'any', type: 'image/svg+xml' },
    ],
  });
  const out = extractManifestIcons(manifest, 'https://example.test/app/manifest.json');
  assert.deepEqual(out, [
    'https://example.test/app/logo.svg',
    'https://example.test/app/icon-512.png',
    'https://example.test/app/icon-192.png',
  ]);
});
