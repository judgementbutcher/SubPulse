// 匿名使用统计：SubPulse 已彻底移除上游统计上报端点，默认且强制关闭，不累计且不向任何第三方发请求。
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, beforeEach, test } from 'node:test';
import { openD1 } from '../docker/d1.mjs';
import { cleanCounts, telemetryForcedOff, telemetryPage, TELEMETRY_APP, TELEMETRY_ENDPOINT } from '../shared/telemetry.ts';
import { countServer, countUsage, pendingDays, reportTelemetry, saveTelemetry, viewTelemetry } from '../worker/telemetry.ts';
import { exportAll } from '../worker/backup.ts';
import { ensureMigrated } from '../worker/migrate.ts';

const DAY = 86_400_000;
const NOW = Date.parse('2026-11-18T08:00:00Z');
let dir;
let env;
const counts = async () => JSON.parse((await env.DB.prepare("SELECT value FROM kv WHERE key = 'telemetryCounts'").first())?.value ?? '{}');

before(async () => {
  dir = mkdtempSync(join(tmpdir(), 'subpulse-telemetry-'));
  env = { DB: openD1(join(dir, 'test.sqlite')) };
  await ensureMigrated(env);
});
after(() => {
  env?.DB?.close?.();
  try {
    rmSync(dir, { recursive: true, force: true });
  } catch {
    /* Windows SQLite WAL cleanup best-effort */
  }
});
beforeEach(async () => {
  for (const k of ['CALENDS_TELEMETRY', 'DO_NOT_TRACK', 'DEV_BYPASS_AUTH']) delete env[k];
  await env.DB.prepare("DELETE FROM kv WHERE key IN ('telemetry', 'telemetryCounts')").run();
});

test('页面归类、浏览器计数白名单与强制关闭', () => {
  assert.equal(TELEMETRY_ENDPOINT, '');
  assert.equal(TELEMETRY_APP, 'subpulse');
  assert.equal(telemetryPage('cat/AI'), 'list');
  assert.equal(telemetryPage('family/people'), 'family');
  assert.equal(telemetryPage('settings/public'), 'settings');
  assert.equal(telemetryPage('login'), undefined);
  assert.equal(telemetryPage(''), undefined);
  assert.deepEqual(
    cleanCounts({ opens: 2, 'page.list': 1e9, 'page.nope': 1, 'mcp.calls': 5, 'assistant.messages': 1, x: 'y', 'page.report': -1, 'page.wallet': 1.5 }),
    {
      opens: 2,
      'page.list': 1000,
    },
  );
  assert.deepEqual(cleanCounts(null), {});
  assert.equal(telemetryForcedOff({}), true);
  assert.equal(telemetryForcedOff({ CALENDS_TELEMETRY: '1' }), true);
  assert.equal(telemetryForcedOff({ DO_NOT_TRACK: '0' }), true);
});

test('始终强制关闭：不累计、不可开启、不写入备份', async () => {
  assert.deepEqual(await viewTelemetry(env), { enabled: false, forcedOff: true });
  assert.deepEqual(await saveTelemetry(env, true), { enabled: false, forcedOff: true });
  await countUsage(env, { opens: 2, 'page.list': 3 }, NOW);
  await countServer(env, 'assistant.messages');
  assert.deepEqual(await counts(), {});
  const dump = JSON.stringify(await exportAll(env));
  assert.ok(!dump.includes('telemetry'));
});

test('pendingDays 仍按 UTC 过滤过期键', () => {
  const { days, stale } = pendingDays(
    {
      '2026-11-18|opens': 1,
      '2026-11-17|opens': 2,
      '2026-11-17|page.list': 1,
      '2026-11-16|opens': 4,
      '2026-11-15|opens': 9,
      bad: 1,
      '2026-11-17|mcp.calls': 0,
    },
    NOW,
  );
  assert.deepEqual(Object.fromEntries(days), { '2026-11-17': { opens: 2, 'page.list': 1 }, '2026-11-16': { opens: 4 } });
  assert.deepEqual(stale.sort(), ['2026-11-15|opens', '2026-11-17|mcp.calls']);
});

test('reportTelemetry 从不对外发送请求并清理残留计数', async () => {
  await env.DB.prepare("INSERT INTO kv (key, value, updated_at) VALUES ('telemetryCounts', ?1, datetime('now'))")
    .bind(JSON.stringify({ '2026-11-17|opens': 3 }))
    .run();
  let calls = 0;
  await reportTelemetry(env, NOW + DAY, async () => {
    calls++;
    return new Response('{}', { status: 202 });
  });
  assert.equal(calls, 0);
  assert.deepEqual(await counts(), {});
});
