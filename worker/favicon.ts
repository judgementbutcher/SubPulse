// Multi-strategy automatic website favicon resolver (CF-BookMarks style):
// 1. Parse target HTML <link rel="icon" / "apple-touch-icon" / "shortcut icon" / "mask-icon">
//    (preferring crisp SVGs and highest-resolution apple-touch-icons)
// 2. Parse <link rel="manifest"> icons if HTML had no direct valid icon
// 3. Probe origin /favicon.svg and /favicon.ico (validated via sniffImageType to reject SPA HTML!)
// 4. Fall back to Google s2 / DuckDuckGo / icon.horse
import { domainOf } from '../shared/icon.ts';
import { edgeCache } from './http.ts';
import { proxyImage, raceDeadline, readBounded } from './img.ts';
import { fetchPublic, isPublicHttpsUrl } from './url-guard.ts';

const PAGE_MAX_BYTES = 512 * 1024;
const MANIFEST_MAX_BYTES = 128 * 1024;
const ICON_MAX_BYTES = 512 * 1024;
const TOTAL_TIMEOUT_MS = 10_000;

const BROWSER_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36';

interface ScoredIcon {
  url: string;
  score: number;
}

function getAttr(tag: string, name: string): string | undefined {
  const re = new RegExp(`\\b${name}\\s*=\\s*(?:"([^"]*)"|'([^']*)'|([^\\s"'=<>\`]+))`, 'i');
  const m = tag.match(re);
  const val = m?.[1] ?? m?.[2] ?? m?.[3];
  return val?.trim().replace(/&amp;/g, '&');
}

function maxSizeScore(sizes?: string): number {
  if (!sizes) return 0;
  if (/\bany\b/i.test(sizes)) return 512;
  let max = 0;
  for (const m of sizes.matchAll(/(\d+)\s*x\s*(\d+)/gi)) {
    max = Math.max(max, Math.min(Number(m[1]), Number(m[2])));
  }
  return Math.min(max, 512);
}

function resolveHttps(href: string | undefined, baseUrl: string): string | undefined {
  if (!href) return undefined;
  const trimmed = href.trim();
  if (!trimmed || /^data:|^javascript:/i.test(trimmed)) return undefined;
  try {
    const resolved = new URL(trimmed, baseUrl);
    if (resolved.protocol === 'http:') resolved.protocol = 'https:';
    if (!isPublicHttpsUrl(resolved.href)) return undefined;
    return resolved.href;
  } catch {
    return undefined;
  }
}

/** Pure HTML parser: extract prioritized icon candidate URLs and optional manifest URL. */
export function extractIconCandidates(html: string, baseUrl: string): { icons: string[]; manifest?: string } {
  const scored: ScoredIcon[] = [];
  let manifest: string | undefined;

  for (const m of html.matchAll(/<link\b[^>]*>/gi)) {
    const tag = m[0];
    const rel = (getAttr(tag, 'rel') ?? '').toLowerCase();
    const href = getAttr(tag, 'href');
    if (!rel || !href) continue;

    if (/\bmanifest\b/.test(rel) && !manifest) {
      manifest = resolveHttps(href, baseUrl);
      continue;
    }

    const isApple = /\bapple-touch-icon(?:-precomposed)?\b/.test(rel);
    const isIcon = /\b(?:shortcut\s+)?icon\b|\bmask-icon\b|\bfluid-icon\b/.test(rel);
    if (!isApple && !isIcon) continue;

    const url = resolveHttps(href, baseUrl);
    if (!url) continue;

    const type = (getAttr(tag, 'type') ?? '').toLowerCase();
    const sizes = getAttr(tag, 'sizes');
    const isSvg = type.includes('svg') || /\.svg(?:[?#]|$)/i.test(url);
    const size = maxSizeScore(sizes);

    let score = 0;
    if (isSvg) score = 1000 + size;
    else if (isApple) score = 600 + size;
    else if (/\.png(?:[?#]|$)/i.test(url) || type.includes('png')) score = 400 + size;
    else if (/\.webp(?:[?#]|$)/i.test(url) || type.includes('webp')) score = 380 + size;
    else score = 200 + size;

    scored.push({ url, score });
  }

  scored.sort((a, b) => b.score - a.score);
  const seen = new Set<string>();
  const icons: string[] = [];
  for (const item of scored) {
    if (seen.has(item.url)) continue;
    seen.add(item.url);
    icons.push(item.url);
  }

  // Always append origin /favicon.svg and /favicon.ico as probes after declared tags.
  try {
    const origin = new URL(baseUrl).origin;
    for (const path of ['/favicon.svg', '/favicon.ico']) {
      const u = `${origin}${path}`;
      if (!seen.has(u)) {
        seen.add(u);
        icons.push(u);
      }
    }
  } catch {
    /* ignore */
  }

  return { icons, manifest };
}

/** Extract prioritized icon URLs from a Web App Manifest JSON string. */
export function extractManifestIcons(rawJson: string, manifestUrl: string): string[] {
  try {
    const data = JSON.parse(rawJson) as { icons?: Array<{ src?: string; sizes?: string; type?: string }> };
    if (!Array.isArray(data.icons)) return [];
    const scored: ScoredIcon[] = [];
    for (const ico of data.icons) {
      const url = resolveHttps(ico?.src, manifestUrl);
      if (!url) continue;
      const isSvg = (ico.type ?? '').toLowerCase().includes('svg') || /\.svg(?:[?#]|$)/i.test(url);
      scored.push({ url, score: (isSvg ? 1000 : 500) + maxSizeScore(ico.sizes) });
    }
    return scored.sort((a, b) => b.score - a.score).map((x) => x.url);
  } catch {
    return [];
  }
}

function normalizeTargetUrl(raw: string): string | undefined {
  const trimmed = raw.trim();
  if (!trimmed) return undefined;
  let parsed: URL;
  try {
    parsed = new URL(/^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`);
  } catch {
    return undefined;
  }
  if (parsed.protocol === 'http:') parsed.protocol = 'https:';
  if (!isPublicHttpsUrl(parsed.href)) return undefined;
  return parsed.href;
}

async function tryCandidates(candidates: string[], deadline: number, signal?: AbortSignal): Promise<Response | undefined> {
  for (const url of candidates) {
    const left = deadline - Date.now();
    if (left <= 400) break;
    const res = await proxyImage(url, {
      maxBytes: ICON_MAX_BYTES,
      timeoutMs: Math.min(left, 4500),
      signal,
    });
    if (res.ok) {
      const headers = new Headers(res.headers);
      headers.set('cache-control', 'private, max-age=604800');
      return new Response(res.body, { status: 200, headers });
    }
  }
  return undefined;
}

/** Resolve and serve the best verified favicon for a website URL, or HTTP 404 if none exists. */
export async function fetchSiteFavicon(rawUrl: string, signal?: AbortSignal): Promise<Response> {
  const target = normalizeTargetUrl(rawUrl);
  if (!target) {
    return Response.json({ error: 'bad url' }, { status: 400, headers: { 'cache-control': 'no-store' } });
  }
  const deadline = Date.now() + TOTAL_TIMEOUT_MS;
  const domain = domainOf(target);
  const directCandidates: string[] = [];
  let manifestUrl: string | undefined;

  // 1. Fetch target HTML and extract declared icons.
  try {
    const pending = fetchPublic(target, {
      ...edgeCache(86400, true),
      headers: { 'user-agent': BROWSER_UA, accept: 'text/html,application/xhtml+xml;q=0.9,*/*;q=0.1' },
      ...(signal ? { signal } : {}),
    });
    const fetched = await raceDeadline(pending, Math.min(deadline, Date.now() + 5500));
    if (!fetched.timedOut && fetched.value?.ok) {
      const ct = (fetched.value.headers.get('content-type') ?? '').toLowerCase();
      if (ct.includes('html') || ct === '') {
        const read = await readBounded(fetched.value, PAGE_MAX_BYTES, Math.min(deadline, Date.now() + 3000));
        if (read.status === 'ok') {
          const html = new TextDecoder('utf-8', { fatal: false }).decode(read.bytes);
          const parsed = extractIconCandidates(html, fetched.value.url || target);
          directCandidates.push(...parsed.icons);
          manifestUrl = parsed.manifest;
        }
      } else {
        void fetched.value.body?.cancel().catch(() => {});
      }
    } else if (!fetched.timedOut) {
      void fetched.value?.body?.cancel().catch(() => {});
    }
  } catch {
    /* Fall through to origin probes & aggregators */
  }

  // Ensure origin probes exist even if HTML fetch failed or was blocked.
  if (!directCandidates.length) {
    const origin = new URL(target).origin;
    directCandidates.push(`${origin}/favicon.svg`, `${origin}/favicon.ico`);
  }

  const directHit = await tryCandidates(directCandidates.slice(0, 8), deadline, signal);
  if (directHit) return directHit;

  // 2. Try Web App Manifest icons if declared.
  if (manifestUrl && deadline - Date.now() > 800) {
    try {
      const mRes = await fetchPublic(manifestUrl, {
        ...edgeCache(86400, true),
        headers: { 'user-agent': BROWSER_UA },
        ...(signal ? { signal } : {}),
      });
      if (mRes?.ok) {
        const read = await readBounded(mRes, MANIFEST_MAX_BYTES, Math.min(deadline, Date.now() + 2500));
        if (read.status === 'ok') {
          const mIcons = extractManifestIcons(new TextDecoder('utf-8').decode(read.bytes), mRes.url || manifestUrl);
          const mHit = await tryCandidates(mIcons.slice(0, 4), deadline, signal);
          if (mHit) return mHit;
        }
      }
    } catch {
      /* Fall through to external aggregators */
    }
  }

  // 3. External favicon aggregators fallback (only accept real verified images).
  if (domain) {
    const fallbacks = [
      `https://www.google.com/s2/favicons?domain=${encodeURIComponent(domain)}&sz=128`,
      `https://icons.duckduckgo.com/ip3/${encodeURIComponent(domain)}.ico`,
      `https://icon.horse/icon/${encodeURIComponent(domain)}`,
    ];
    const extHit = await tryCandidates(fallbacks, deadline, signal);
    if (extHit) return extHit;
  }

  return new Response(null, { status: 404, headers: { 'cache-control': 'private, max-age=300' } });
}
