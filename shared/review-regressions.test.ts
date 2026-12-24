import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { openD1 } from '../docker/d1.mjs';
import type { Env } from '../worker/env.ts';
import { ensureMigrated } from '../worker/migrate.ts';
import { createSyncToken } from '../worker/sync-auth.ts';
import { listChats, saveChat } from '../worker/ai/assistant.ts';
import { putKv } from '../worker/store.ts';
import { parseLatestWebRelease, parseRelease } from './version.ts';
import { fetchLatestWebRelease } from './release-fetch.ts';

const hook = registerHooks({
  load(url, ctx, next) {
    if (url.endsWith('.json')) return { format: 'module', source: `export default ${readFileSync(new URL(url), 'utf8')}`, shortCircuit: true };
    return next(url, ctx);
  },
});
const { default: worker } = await import('../worker/index.ts');
hook.deregister();

const release = (tag: string, body = '', assets = [{ name: 'calends-1.2.0.tar.gz' }]) => ({
  tag_name: tag,
  html_url: `https://github.com/judgementbutcher/SubPulse/releases/tag/${tag}`,
  body,
  assets,
});

test('a sync token owns only its own assistant history, including delete and overwrite', async () => {
  const env = { DB: openD1(':memory:'), DEV_BYPASS_AUTH: '1' } as unknown as Env;
  await ensureMigrated(env);
  const a = await createSyncToken(env, 'device a');
  const b = await createSyncToken(env, 'device b');
  const body = { turns: [{ text: 'fictional private receipt' }], history: [] };
  await saveChat(env, 'web-chat', body);
  const request = (token: string, path: string, method = 'GET', data?: unknown) =>
    worker.fetch(
      new Request(`https://review.test/api/sync/v1/assistant/${path}`, {
        method,
        headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
        ...(data ? { body: JSON.stringify(data) } : {}),
      }),
      env,
    );
  assert.equal((await request(a.token, 'chats/web-chat', 'PUT', { turns: [], history: [] })).status, 200);
  assert.equal((await request(b.token, 'chats/other', 'PUT', body)).status, 200);
  assert.deepEqual(
    ((await (await request(a.token, 'chats')).json()) as Array<{ id: string }>).map((x) => x.id),
    ['web-chat'],
  );
  assert.equal((await request(a.token, 'chats', 'DELETE')).status, 200);
  assert.deepEqual(await (await request(a.token, 'chats')).json(), []);
  assert.equal(((await (await request(b.token, 'chats')).json()) as unknown[]).length, 1);
  const web = (await listChats(env)) as Array<{ id: string; turns: unknown[] }>;
  assert.equal(web.length, 1);
  assert.equal(web[0].id, 'web-chat');
  assert.deepEqual(web[0].turns, body.turns);
  assert.equal((await request('invalid', 'chats', 'DELETE')).status, 401);
});

test('paired devices receive assistant capability without key hints or private provider URL', async () => {
  const env = { DB: openD1(':memory:'), DEV_BYPASS_AUTH: '1' } as unknown as Env;
  await ensureMigrated(env);
  const { token } = await createSyncToken(env, 'device');
  await putKv(env, 'assistant', { provider: 'openai', apiKey: 'fictional-review-secret', baseUrl: 'https://private-provider.test/v1', model: 'fixture-model' });
  const response = await worker.fetch(new Request('https://review.test/api/sync/v1/assistant/config', { headers: { authorization: `Bearer ${token}` } }), env);
  assert.equal(response.status, 200);
  assert.deepEqual(Object.keys((await response.json()) as object).sort(), ['configured', 'model', 'provider']);
});

test('Android-prefixed tags remain mobile-only even if metadata claims Web support', () => {
  const parsed = parseRelease(release('android-v1.3.0', '<!-- subpulse-web: yes -->'));
  assert.equal(parsed?.version, '1.3.0');
  assert.equal(parsed?.webApplicable, false);
  const picked = parseLatestWebRelease([release('v1.1.0'), release('android-v2.0.0'), release('v1.2.0')]);
  assert.equal(picked?.version, '1.2.0');
});

test('Web update lookup follows a mobile latest into paginated stable Web releases', async () => {
  const urls: string[] = [];
  const fetcher = (async (url, options) => {
    urls.push(String(url));
    assert.equal(options?.credentials, 'omit');
    if (urls.length === 1) return Response.json(release('android-v2.0.0'));
    if (urls.length === 2) return Response.json(Array.from({ length: 100 }, () => release('android-v1.9.0')));
    return Response.json([release('v1.2.0')]);
  }) as typeof fetch;
  assert.equal((await fetchLatestWebRelease(fetcher)).version, '1.2.0');
  assert.equal(urls.length, 3);
  assert.ok(urls[2].endsWith('&page=2'));
});

test('failed Web fallback lookup does not turn mobile-only data into a successful cache', async () => {
  let calls = 0;
  const fetcher = (async () =>
    ++calls === 1 ? Response.json(release('v2.0.0', '<!-- subpulse-web: none -->')) : new Response('', { status: 503 })) as typeof fetch;
  await assert.rejects(fetchLatestWebRelease(fetcher), /503/);
});
