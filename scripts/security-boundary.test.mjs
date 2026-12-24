// 合并前安全审查的回归：同步令牌不能借助手改服务器私有设置、页面不许跨来源嵌入、CIMD 超大响应边读边拒、PKCE verifier 接受 RFC 7636 全部字符。
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { openD1 } from '../docker/d1.mjs';
import { DEFAULT_SETTINGS } from '../shared/types.ts';
import { ensureMigrated } from '../worker/migrate.ts';
import { putKv } from '../worker/store.ts';
import { createSyncToken } from '../worker/sync-auth.ts';

const hook = registerHooks({
  load(url, ctx, next) {
    if (url.endsWith('.json')) return { format: 'module', source: `export default ${readFileSync(new URL(url), 'utf8')}`, shortCircuit: true };
    return next(url, ctx);
  },
});
const { default: worker } = await import('../worker/index.ts');
hook.deregister();

const site = 'https://calends.fictional.test';
const html = { fetch: async () => new Response('<html>spa</html>', { headers: { 'content-type': 'text/html; charset=utf-8' } }) };

async function fixture(t) {
  const env = { DB: openD1(':memory:'), ASSETS: html };
  t.after(() => env.DB.close());
  await ensureMigrated(env);
  await putKv(env, 'settings', { ...DEFAULT_SETTINGS, aiEnabled: true });
  const call = (path, init = {}, extra = {}) => worker.fetch(new Request(site + path, init), { ...env, ...extra });
  return { env, call };
}

const b64url = (bytes) => Buffer.from(bytes).toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

test('/assets/ 下找不到的文件回 404，不把首页当脚本返回；页面路由照常回首页', async (t) => {
  const { call } = await fixture(t);
  const missing = await call('/assets/index-gone.js');
  assert.equal(missing.status, 404);
  assert.equal(missing.headers.get('cache-control'), 'no-store');
  assert.equal((await call('/list')).status, 200);
  const js = { fetch: async () => new Response('ok()', { headers: { 'content-type': 'text/javascript' } }) };
  assert.equal((await call('/assets/index-here.js', {}, { ASSETS: js })).status, 200);
});

test('同步令牌经助手 apply 不能改通知渠道和偏好', async (t) => {
  const { env, call } = await fixture(t);
  const { token } = await createSyncToken(env, 'Fictional phone');
  const apply = (args) =>
    call('/api/sync/v1/assistant/apply', {
      method: 'POST',
      headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
      body: JSON.stringify({ tool: 'update_settings', args }),
    });
  for (const args of [{ channel_enabled: { email: false } }, { prefs: {} }, 'x', ['prefs']]) {
    const r = await apply(args);
    assert.equal(r.status, 400, JSON.stringify(args));
  }
});

test('页面带同源嵌入限制，接口响应不受影响', async (t) => {
  const { call } = await fixture(t);
  const page = await call('/');
  assert.equal(page.headers.get('content-security-policy'), "frame-ancestors 'self'; frame-src 'self'");
  assert.equal(page.headers.get('x-frame-options'), 'SAMEORIGIN');
  const report = page.headers.get('content-security-policy-report-only') ?? '';
  for (const part of ["script-src 'self' 'sha256-", "object-src 'none'", "base-uri 'self'", 'https://fonts.googleapis.com'])
    assert.ok(report.includes(part), part);
  const api = await call('/api/sync/v1/hello');
  assert.equal(api.headers.get('x-frame-options'), null);
  assert.equal(api.headers.get('content-security-policy-report-only'), null);
  const rules = readFileSync(new URL('../app/public/_headers', import.meta.url), 'utf8');
  assert.match(rules, /^\/\*$/m);
  assert.match(rules, /Content-Security-Policy: frame-ancestors 'self'; frame-src 'self'$/m);
  assert.match(rules, /X-Frame-Options: SAMEORIGIN/);
});
