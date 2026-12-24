import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { registerHooks } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { openD1 } from '../docker/d1.mjs';
import {
  addDays,
  chargesBetween,
  cycleDays,
  cycleLabel,
  FALLBACK_FX,
  monthlyGross,
  nextCharge,
  nthCharge,
  perLabel,
  subError,
  todayIn,
} from './billing.ts';
import { exportSubscriptionsCsv, importSubscriptionsCsv } from './csv.ts';
import { flatten, setLocale } from './i18n.ts';
import { listHaystack } from './list-scope.ts';
import {
  effectiveRemindSchedule,
  icsRemindDays,
  matchesRemindDay,
  normalizeRemindSchedule,
  REMIND_SCHEDULE_PRESETS,
  remindScheduleError,
} from './reminders.ts';
import { prepareSubWrite } from './sub-write.ts';
import { applySubTemplate, isAssetLikeSub } from './templates.ts';
import { DEFAULT_SETTINGS, type AppState, type Subscription } from './types.ts';
import type { Env } from '../worker/env.ts';
import { ensureMigrated } from '../worker/migrate.ts';
import { exportAll, parseBackup, restoreAll } from '../worker/backup.ts';
import { loadState } from '../worker/store.ts';
import { createSyncToken } from '../worker/sync-auth.ts';
import { buildDaily, sendDigest } from '../worker/notify.ts';
import { buildIcs } from '../worker/ics.ts';

const hook = registerHooks({
  load(url, ctx, next) {
    if (url.endsWith('.json')) return { format: 'module', source: `export default ${readFileSync(new URL(url), 'utf8')}`, shortCircuit: true };
    return next(url, ctx);
  },
});
const { runSync, parseSyncRequest } = await import('../worker/sync.ts');
hook.deregister();

function useLocale(code: 'en' | 'zh-CN') {
  const messages = {};
  for (const ns of ['core', 'common', 'editor', 'list', 'detail', 'notify', 'report', 'server', 'mcp']) {
    flatten(ns, JSON.parse(readFileSync(new URL(`./locales/${code}/${ns}.json`, import.meta.url), 'utf8')), messages);
  }
  setLocale(code, [messages]);
}

const baseSub = (over: Partial<Subscription> = {}): Subscription => ({
  id: 'sub-1',
  name: 'Example VPS',
  category: 'Cloud & Servers',
  tags: [],
  price: 24,
  currency: 'USD',
  cycle: { unit: 'year', every: 1 },
  start: '2026-01-01',
  status: 'active',
  ...over,
});

test('M2-1: keep-alive every-N-days (d90, d180, custom) and multi-year (y2/y3/y5/y10) cycles compute accurately', () => {
  useLocale('zh-CN');
  const d90 = baseSub({ id: 'sim-90', name: 'Giffgaff', cycle: { unit: 'day', every: 90 }, start: '2026-01-01', price: 10, currency: 'GBP' });
  assert.equal(nthCharge(d90.start, d90.cycle, 1), '2026-04-01');
  assert.equal(nthCharge(d90.start, d90.cycle, 2), '2026-06-30');
  assert.equal(nextCharge(d90, '2026-01-10'), '2026-04-01');
  assert.equal(cycleDays(d90.cycle), 90);
  assert.equal(cycleLabel(d90.cycle), '每 90 天');
  assert.equal(perLabel(d90), ' 90 天');
  assert.equal(subError(d90), undefined);

  const d180 = baseSub({ id: 'sim-180', cycle: { unit: 'day', every: 180 }, start: '2026-01-01', price: 6 });
  assert.equal(nthCharge(d180.start, d180.cycle, 1), '2026-06-30');
  assert.equal(nextCharge(d180, '2026-02-01'), '2026-06-30');

  for (const years of [2, 3, 5, 10]) {
    const multi = baseSub({ id: `y-${years}`, cycle: { unit: 'year', every: years }, start: '2026-01-15', price: years * 12 });
    const next = nextCharge(multi, '2026-06-01');
    assert.equal(next, `${2026 + years}-01-15`);
    const charges = chargesBetween(multi, '2026-01-01', `${2026 + years}-12-31`, '2026-06-01');
    assert.equal(charges.length, 2);
    assert.ok(Math.abs(monthlyGross(multi, '2026-06-01', FALLBACK_FX) - 1) < 0.02);
    assert.equal(subError(multi), undefined);
  }
});

test('M2-2: quick entry templates apply category, cycle, renewal mode, and tiered schedule cleanly', () => {
  useLocale('zh-CN');
  const cats = ['工具', '服务器', '域名', '通信'];
  const draft = baseSub({ name: 'Tokyo Node', category: '工具', price: 15, cycle: { unit: 'month', every: 1 } });

  const vps = applySubTemplate(draft, 'vps', cats);
  assert.equal(vps.name, 'Tokyo Node');
  assert.equal(vps.price, 15);
  assert.equal(vps.category, '服务器');
  assert.deepEqual(vps.cycle, { unit: 'year', every: 1 });
  assert.equal(vps.renewal, 'manual');
  assert.deepEqual(vps.remindSchedule, [30, 7, 3, 0]);
  assert.equal(isAssetLikeSub(vps), true);

  const domain = applySubTemplate(draft, 'domain', cats);
  assert.equal(domain.category, '域名');
  assert.deepEqual(domain.cycle, { unit: 'year', every: 1 });
  assert.equal(domain.renewal, 'manual');
  assert.deepEqual(domain.remindSchedule, [30, 7, 3, 0]);

  const sim = applySubTemplate(draft, 'sim', cats);
  assert.equal(sim.category, '通信');
  assert.deepEqual(sim.cycle, { unit: 'day', every: 90 });
  assert.equal(sim.renewal, 'manual');
  assert.deepEqual(sim.remindSchedule, [14, 7, 3, 0]);

  const regular = applySubTemplate(sim, 'regular', cats);
  assert.equal(regular.category, '工具');
  assert.deepEqual(regular.cycle, { unit: 'month', every: 1 });
  assert.equal(regular.renewal, undefined);
  assert.equal(regular.remindSchedule, undefined);
  assert.equal(isAssetLikeSub(regular), false);
});

test('M2-3: datacenter, manageUrl, planToDrop validation, search haystack, notify warning, ICS & CSV round-trip', () => {
  useLocale('zh-CN');
  const today = '2026-05-01';
  const dropSub = baseSub({
    id: 'vps-drop',
    name: 'Bandwagon',
    category: '服务器',
    datacenter: '  Tokyo IIJ  ',
    manageUrl: 'https://bwh.example.test/renew',
    planToDrop: true,
    cycle: { unit: 'year', every: 1 },
    start: '2025-05-08',
    remindSchedule: [30, 7, 3, 0],
  });

  const prepared = prepareSubWrite(undefined, dropSub, today, { subscriptions: [], methods: [], fx: FALLBACK_FX });
  assert.equal(prepared.error, undefined);
  assert.equal(prepared.sub!.datacenter, 'Tokyo IIJ');
  assert.equal(prepared.sub!.planToDrop, true);
  assert.deepEqual(prepared.sub!.remindSchedule, [30, 7, 3, 0]);

  const state: AppState = {
    subscriptions: [prepared.sub!],
    methods: [],
    settings: DEFAULT_SETTINGS,
    fx: FALLBACK_FX,
  };
  assert.ok(listHaystack(state, prepared.sub!, today).includes('tokyo iij'));
  assert.ok(listHaystack(state, prepared.sub!, today).includes('bwh.example.test/renew'));

  // 7 days before 2026-05-08 -> 2026-05-01 triggers planToDrop warning copy
  const digest = buildDaily(state, today);
  assert.ok(digest);
  assert.match(digest.subject, /放生提醒/);
  assert.equal(digest.sections[0].rows[0].tone, 'warn');
  assert.match(digest.sections[0].rows[0].sub ?? '', /Tokyo IIJ/);
  assert.match(digest.sections[0].rows[0].sub ?? '', /计划放生/);

  // ICS contains [计划放生] summary prefix, datacenter & manageUrl in DESCRIPTION, and 4 VALARMs per projected VEVENT
  const todayUtc = todayIn('UTC');
  const icsSub = { ...prepared.sub!, start: addDays(todayUtc, 10) };
  const ics = buildIcs({ ...state, subscriptions: [icsSub] }, 'https://subpulse.example.test');
  const unfolded = ics.replace(/\r\n /g, '');
  assert.ok(unfolded.includes('[计划放生]'));
  assert.ok(unfolded.includes('Tokyo IIJ'));
  assert.ok(unfolded.includes('https://bwh.example.test/renew'));
  const eventCount = (unfolded.match(/BEGIN:VEVENT/g) ?? []).length;
  assert.ok(eventCount >= 1);
  assert.equal((unfolded.match(/BEGIN:VALARM/g) ?? []).length, eventCount * 4);
  assert.ok(unfolded.includes('TRIGGER:-P29DT15H'));
  assert.ok(unfolded.includes('TRIGGER:-P6DT15H'));
  assert.ok(unfolded.includes('TRIGGER:-P2DT15H'));
  assert.ok(unfolded.includes('TRIGGER:PT9H'));

  // CSV round-trip preserves datacenter, manageUrl, planToDrop, remindSchedule
  const csv = exportSubscriptionsCsv({ subscriptions: [prepared.sub!], methods: [] });
  const imported = importSubscriptionsCsv(csv, [], today);
  assert.equal(imported.subscriptions.length, 1);
  assert.equal(imported.subscriptions[0].datacenter, 'Tokyo IIJ');
  assert.equal(imported.subscriptions[0].manageUrl, 'https://bwh.example.test/renew');
  assert.equal(imported.subscriptions[0].planToDrop, true);
  assert.deepEqual(imported.subscriptions[0].remindSchedule, [30, 7, 3, 0]);
});

test('M2-4: multi-node tiered reminder schedule, legacy fallback, validation, and cron daily deduplication', async () => {
  useLocale('en');
  assert.deepEqual(normalizeRemindSchedule([0, 30, 7, 3, 7]), [30, 7, 3, 0]);
  assert.deepEqual(normalizeRemindSchedule([]), []);
  assert.ok(remindScheduleError([-1]));
  assert.ok(remindScheduleError([366]));
  assert.ok(remindScheduleError([1, 2, 3, 4, 5, 6, 7, 8, 9]));
  assert.equal(remindScheduleError(REMIND_SCHEDULE_PRESETS.vpsDomain), undefined);

  const sub = baseSub({ start: '2025-06-01', remindSchedule: [30, 7, 3, 0] });
  const settings = { ...DEFAULT_SETTINGS, remindDays: 5 };
  assert.deepEqual(effectiveRemindSchedule(sub, settings), { mode: 'schedule', days: [30, 7, 3, 0] });
  for (const d of [30, 7, 3, 0]) assert.equal(matchesRemindDay(d, sub, settings), true, `should fire on d=${d}`);
  for (const d of [31, 29, 8, 6, 5, 2, 1]) assert.equal(matchesRemindDay(d, sub, settings), false, `should not fire on d=${d}`);
  assert.deepEqual(icsRemindDays(sub, settings), [30, 7, 3, 0]);

  // Explicit empty schedule [] disables reminders even if global has remindDays=5
  const muted = baseSub({ remindSchedule: [] });
  assert.equal(effectiveRemindSchedule(muted, settings).mode, 'off');
  assert.equal(matchesRemindDay(5, muted, settings), false);
  assert.deepEqual(icsRemindDays(muted, settings), []);

  // Legacy remindDays stays 100% compatible (fires on lead and day 1; single VALARM)
  const legacy = baseSub({ remindDays: 5 });
  assert.equal(matchesRemindDay(5, legacy, DEFAULT_SETTINGS), true);
  assert.equal(matchesRemindDay(1, legacy, DEFAULT_SETTINGS), true);
  assert.equal(matchesRemindDay(3, legacy, DEFAULT_SETTINGS), false);
  assert.deepEqual(icsRemindDays(legacy, DEFAULT_SETTINGS), [5]);

  // Cron daily digest deduplication: sending twice for the same day only delivers once
  const db = openD1(':memory:');
  const env = { DB: db, DEV_BYPASS_AUTH: '1' } as unknown as Env;
  await ensureMigrated(env);
  const webhookCalls: number[] = [];
  const origFetch = globalThis.fetch;
  globalThis.fetch = (async () => {
    webhookCalls.push(1);
    return new Response('ok', { status: 200 });
  }) as typeof fetch;
  try {
    const notifyState: AppState = {
      subscriptions: [sub],
      methods: [],
      settings: {
        ...DEFAULT_SETTINGS,
        channels: [{ id: 'wh', kind: 'webhook', name: 'Hook', enabled: true, config: { url: 'https://hook.example.test/subpulse' } }],
      },
      fx: FALLBACK_FX,
    };
    const digest = buildDaily(notifyState, '2026-05-02')!; // 30 days before 2026-06-01
    assert.ok(digest);
    const first = await sendDigest(env, notifyState, digest);
    assert.equal(first.sent, true);
    assert.equal(webhookCalls.length, 1);
    const second = await sendDigest(env, notifyState, digest);
    assert.equal(second.sent, false);
    assert.equal(webhookCalls.length, 1);
  } finally {
    globalThis.fetch = origFetch;
    db.close();
  }
});

test('M2-5: Sync API v1 round-trips all M2 fields & D1 <-> Docker SQLite backup/restore is lossless', async () => {
  useLocale('en');
  const tmpDir = mkdtempSync(join(tmpdir(), 'subpulse-m2-'));
  const d1Memory = openD1(':memory:');
  const dockerSqlite = openD1(join(tmpDir, 'docker.sqlite'));
  try {
    const cfEnv = { DB: d1Memory, DEV_BYPASS_AUTH: '1' } as unknown as Env;
    const dockerEnv = { DB: dockerSqlite, DEV_BYPASS_AUTH: '1' } as unknown as Env;
    await ensureMigrated(cfEnv);
    await ensureMigrated(dockerEnv);
    await loadState(cfEnv);
    await createSyncToken(cfEnv, 'Android Test');

    // Sync device registers and pushes M2 subscription + settings + patch + manual renewal
    let ledgerId: string | null = null;
    let drEpoch: string | null = null;
    let cookie: unknown = null;
    let mid = 0;
    const syncPush = async (body: Record<string, unknown>) => {
      const res = await runSync(cfEnv, parseSyncRequest({ protocol: 1, reqId: `r${mid}`, installId: 'android-1', ledgerId, drEpoch, cookie, ...body }));
      assert.equal(res.status, 200);
      const b = res.body as Record<string, unknown>;
      ledgerId = b.ledgerId as string;
      drEpoch = b.drEpoch as string;
      cookie = b.cookie;
      return b;
    };

    await syncPush({ register: true });
    const pushRes = await syncPush({
      ackedMid: 0,
      mutations: [
        {
          mid: ++mid,
          op: {
            name: 'create_subscription@1',
            at: { date: '2026-05-01' },
            args: {
              id: 'vps-m2',
              name: 'DMIT Tokyo',
              price: 39.9,
              currency: 'USD',
              cycle: { unit: 'year', every: 3 },
              start: '2026-05-01',
              renewal: 'manual',
              datacenter: 'Tokyo Pro',
              manage_url: 'https://dmit.example.test/clientarea',
              plan_to_drop: false,
              remind_schedule: [30, 7, 3, 0],
              intro: { price: 29.9, until: '2029-05-01' },
              force: true,
            },
          },
        },
        {
          mid: ++mid,
          op: {
            name: 'patch@1',
            target: 'sub/vps-m2',
            at: { date: '2026-05-01' },
            fields: {
              datacenter: { from: 'Tokyo Pro', to: 'Tokyo EB' },
              planToDrop: { from: null, to: true },
              remindSchedule: { from: [30, 7, 3, 0], to: [60, 30, 7, 0] },
            },
          },
        },
        {
          mid: ++mid,
          op: {
            name: 'update_settings@1',
            target: 'kv/settings',
            at: { date: '2026-05-01' },
            expect: { remindSchedule: null },
            args: { set: { remindSchedule: [30, 7, 3, 0] } },
          },
        },
      ],
    });
    assert.deepEqual(pushRes.rejections, []);

    const cfState = await loadState(cfEnv);
    const cfSub = cfState.subscriptions.find((s) => s.id === 'vps-m2')!;
    assert.equal(cfSub.datacenter, 'Tokyo EB');
    assert.equal(cfSub.manageUrl, 'https://dmit.example.test/clientarea');
    assert.equal(cfSub.planToDrop, true);
    assert.deepEqual(cfSub.remindSchedule, [60, 30, 7, 0]);
    assert.deepEqual(cfSub.cycle, { unit: 'year', every: 3 });
    assert.deepEqual(cfSub.intro, { price: 29.9, until: '2029-05-01' });
    assert.deepEqual(cfState.settings.remindSchedule, [30, 7, 3, 0]);

    // Export JSON backup from CF D1 -> Restore into file-backed Docker SQLite -> Verify 100% lossless
    const backupJson = JSON.stringify(await exportAll(cfEnv));
    const parsed = parseBackup(JSON.parse(backupJson));
    assert.equal(parsed.format, 'subpulse-backup');
    const restored = await restoreAll(dockerEnv, parsed);
    assert.equal(restored.subscriptions, 1);

    const dockerState = await loadState(dockerEnv);
    const dockerSub = dockerState.subscriptions.find((s) => s.id === 'vps-m2')!;
    assert.deepEqual(dockerSub, cfSub);
    assert.deepEqual(dockerState.settings.remindSchedule, [30, 7, 3, 0]);
  } finally {
    d1Memory.close();
    dockerSqlite.close();
    try {
      rmSync(tmpDir, { recursive: true, force: true });
    } catch {
      // Best-effort cleanup on Windows
    }
  }
});
