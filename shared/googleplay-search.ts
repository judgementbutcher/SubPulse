// Google Play Store search & link-paste helpers shared by Worker and tests.
import { storeCountry } from './appstore-search.ts';

export interface PlayStoreHit {
  id: string;
  name: string;
  icon: string;
  url: string;
  seller: string;
  genre: string;
  source: 'googleplay';
}

const PACKAGE_RE = /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$/;

const PLAY_CATEGORY_MAP: Record<string, string> = {
  MUSIC_AND_AUDIO: 'Music',
  ENTERTAINMENT: 'Entertainment',
  VIDEO_PLAYERS: 'Entertainment',
  PHOTOGRAPHY: 'Photo & Video',
  PRODUCTIVITY: 'Productivity',
  BUSINESS: 'Business',
  TOOLS: 'Utilities',
  DEVELOPER: 'Developer Tools',
  ART_AND_DESIGN: 'Graphics & Design',
  SOCIAL: 'Social Networking',
  COMMUNICATION: 'Social Networking',
  EDUCATION: 'Education',
  SHOPPING: 'Shopping',
  LIFESTYLE: 'Lifestyle',
  FINANCE: 'Finance',
  HEALTH_AND_FITNESS: 'Health & Fitness',
  MEDICAL: 'Medical',
  BOOKS_AND_REFERENCE: 'Books',
  NEWS_AND_MAGAZINES: 'News',
};

/** Extract package id from a Google Play details URL (e.g. play.google.com/store/apps/details?id=com.example.app). */
export function parsePlayPackageId(query: string): string | undefined {
  const trimmed = query.trim();
  if (/play\.google\.com\/store\/apps\/details/i.test(trimmed)) {
    const id = trimmed.match(/[?&]id=([a-zA-Z0-9_.]+)/)?.[1];
    if (id && PACKAGE_RE.test(id)) return id;
  }
  return undefined;
}

/** Extract `gl=xx` country code from a Google Play URL when present. */
export function parsePlayCountry(query: string): string | undefined {
  if (!/play\.google\.com\//i.test(query)) return undefined;
  const gl = query.match(/[?&]gl=([a-zA-Z]{2})\b/)?.[1];
  return gl ? storeCountry(gl) : undefined;
}

/** Build the Google Play search or detail URL for a query. */
export function googlePlaySearchUrl(query: string, country = 'us'): string | undefined {
  const cc = storeCountry(country);
  const pkg = parsePlayPackageId(query);
  if (pkg) return `https://play.google.com/store/apps/details?id=${encodeURIComponent(pkg)}&hl=en&gl=${cc}`;
  const term = query.trim().slice(0, 80);
  if (!term) return undefined;
  return `https://play.google.com/store/search?q=${encodeURIComponent(term)}&c=apps&hl=en&gl=${cc}`;
}

/** Extract deduplicated app package IDs from a Google Play search results page HTML. */
export function extractPlayPackageIds(html: string, limit = 5): string[] {
  const out: string[] = [];
  const seen = new Set<string>();
  for (const m of html.matchAll(/\/store\/apps\/details\?id=([a-zA-Z0-9_.]+)/g)) {
    const id = m[1];
    if (!PACKAGE_RE.test(id) || seen.has(id)) continue;
    seen.add(id);
    out.push(id);
    if (out.length >= limit) break;
  }
  return out;
}

function mapPlayCategory(raw: unknown): string {
  const s = typeof raw === 'string' ? raw.toUpperCase() : '';
  if (!s) return '';
  if (s.startsWith('GAME')) return 'Games';
  return (
    PLAY_CATEGORY_MAP[s] ??
    s
      .replace(/_/g, ' ')
      .toLowerCase()
      .replace(/\b\w/g, (c) => c.toUpperCase())
  );
}

function normalizePlayIcon(raw: unknown): string {
  if (typeof raw !== 'string') return '';
  const url = raw.trim();
  if (!url.startsWith('https://')) return '';
  // Normalize play-lh icon sizing to crisp 128px square without extra blur suffixes.
  if (url.includes('play-lh.googleusercontent.com/')) {
    return `${url.replace(/=[a-zA-Z0-9_-]+$/, '')}=s128`;
  }
  return url;
}

function decodeHtmlEntity(s: string): string {
  return s
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>');
}

/** Parse a Google Play app detail page HTML into a normalized store hit using JSON-LD first, then OG tags. */
export function parsePlayAppDetail(html: string, pkg: string, country = 'us'): PlayStoreHit | null {
  const cc = storeCountry(country);
  let name = '';
  let icon = '';
  let seller = '';
  let genre = '';

  const ldMatch = html.match(/<script[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/i);
  if (ldMatch?.[1]) {
    try {
      const ld = JSON.parse(ldMatch[1]) as Record<string, unknown>;
      if (typeof ld.name === 'string') name = ld.name.trim();
      icon = normalizePlayIcon(ld.image);
      const author = ld.author as { name?: unknown } | undefined;
      if (typeof author?.name === 'string') seller = author.name.trim();
      genre = mapPlayCategory(ld.applicationCategory);
    } catch {
      /* Fall back to OG metadata below */
    }
  }

  if (!name) {
    const ogTitle = html.match(/<meta[^>]*property=["']og:title["'][^>]*content=["']([^"']+)["']/i)?.[1];
    if (ogTitle)
      name = decodeHtmlEntity(ogTitle)
        .replace(/\s*-\s*Apps on Google Play$/i, '')
        .trim();
  }
  if (!icon) {
    const ogImage = html.match(/<meta[^>]*property=["']og:image["'][^>]*content=["']([^"']+)["']/i)?.[1];
    if (ogImage) icon = normalizePlayIcon(decodeHtmlEntity(ogImage));
  }

  if (!name || !icon) return null;
  return {
    id: pkg,
    name,
    icon,
    url: `https://play.google.com/store/apps/details?id=${encodeURIComponent(pkg)}&gl=${cc}`,
    seller,
    genre,
    source: 'googleplay',
  };
}
