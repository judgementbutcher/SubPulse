import { LATEST_RELEASE_API, parseLatestWebRelease, parseRelease, RELEASES_LIST_API, type ReleaseInfo } from './version.ts';

/** Public GitHub reads only. Failure preserves the caller's last successful cache. */
export async function fetchLatestWebRelease(fetcher: typeof fetch = fetch): Promise<ReleaseInfo> {
  const options: RequestInit = { headers: { accept: 'application/vnd.github+json' }, credentials: 'omit', cache: 'no-store' };
  const latestResponse = await fetcher(LATEST_RELEASE_API, { ...options, signal: AbortSignal.timeout(10_000) });
  if (!latestResponse.ok) throw new Error(String(latestResponse.status));
  const latest = parseRelease(await latestResponse.json());
  if (latest && latest.webApplicable !== false) return latest;
  for (let page = 1; page <= 3; page++) {
    const response = await fetcher(`${RELEASES_LIST_API}&page=${page}`, { ...options, signal: AbortSignal.timeout(10_000) });
    if (!response.ok) throw new Error(String(response.status));
    const list: unknown = await response.json();
    if (!Array.isArray(list)) throw new Error('bad releases');
    const web = parseLatestWebRelease(list);
    if (web) return web;
    if (list.length < 100) break;
  }
  throw new Error('no Web release found');
}
