// Google Play Store search: read-only helper for editor name/icon autocomplete.
import {
  extractPlayPackageIds,
  googlePlaySearchUrl,
  parsePlayAppDetail,
  parsePlayPackageId,
  type PlayStoreHit,
} from '../shared/googleplay-search.ts';
import { storeCountry } from '../shared/appstore-search.ts';
import { edgeCache, HttpError } from './http.ts';

const PLAY_HEADERS = {
  'user-agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36',
  'accept-language': 'en-US,en;q=0.9',
};

async function fetchPlayDetail(pkg: string, country: string): Promise<PlayStoreHit | null> {
  const cc = storeCountry(country);
  const res = await fetch(`https://play.google.com/store/apps/details?id=${encodeURIComponent(pkg)}&hl=en&gl=${cc}`, {
    ...edgeCache(86400),
    headers: PLAY_HEADERS,
  }).catch(() => null);
  if (!res || !res.ok) return null;
  return parsePlayAppDetail(await res.text(), pkg, cc);
}

/** Search Google Play apps (also accepts a pasted play.google.com/store/apps/details?id=... link). */
export async function searchGooglePlay(query: string, country = 'us'): Promise<PlayStoreHit[]> {
  const cc = storeCountry(country);
  const directPkg = parsePlayPackageId(query);
  if (directPkg) {
    const hit = await fetchPlayDetail(directPkg, cc);
    return hit ? [hit] : [];
  }
  const url = googlePlaySearchUrl(query, cc);
  if (!url) return [];
  const res = await fetch(url, { ...edgeCache(86400), headers: PLAY_HEADERS });
  if (!res.ok) throw new HttpError(502, `Google Play ${res.status}`);
  const pkgs = extractPlayPackageIds(await res.text(), 5);
  if (!pkgs.length) return [];
  const details = await Promise.all(pkgs.map((pkg) => fetchPlayDetail(pkg, cc)));
  return details.filter((h): h is PlayStoreHit => h !== null);
}
