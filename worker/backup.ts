import { validatePeopleAvatars } from '../shared/avatar.ts';
// 完整备份与恢复：导出的文件导入到一个全新的部署（CF Workers ↔ Docker）后，账本与原来完全一致。
// 包含：订阅、支付方式、人的名册、全部设置（含通知渠道、日历订阅令牌、分类表）、当前汇率、历史汇率。
// 不包含：登录会话、同步令牌（属于凭据，新部署应重新生成）、提醒发送记录。
import { DEFAULT_SETTINGS, type FxTable, type PaymentMethod, type Person, type Settings, type Subscription } from '../shared/types.ts';
import type { Env } from './env.ts';
import { migrateRenewalRules } from '../shared/billing.ts';
import { t } from '../shared/i18n.ts';
import { getFx, getPeople, getRev, getSettings, restoreLedger } from './store.ts';
import { WriteConflict } from './write-guard.ts';

const BACKUP_FORMAT = 'subpulse-backup';
/** 改名前的备份格式名（兼容 calends / subscription-ledger 备份无缝导入） */
const LEGACY_FORMATS = ['calends-backup', 'subscription-ledger-backup'];
const BACKUP_VERSION = 4;
const MAX_ACCEPTED_VERSION = 6;

export interface Backup {
  format: typeof BACKUP_FORMAT;
  version: number;
  exportedAt: string;
  subscriptions: Subscription[];
  methods: PaymentMethod[];
  people: Person[];
  settings: Settings;
  fx: FxTable;
  fxDaily: Array<{ date: string; rates: Record<string, number>; source: string }>;
}

/** 导出期间账本被改时最多重读几次 */
const EXPORT_ATTEMPTS = 4;

/** 导出整本，前后核对版本号避免混入中途写入的状态 */
export async function exportAll(env: Env): Promise<Backup> {
  for (let attempt = 0; attempt < EXPORT_ATTEMPTS; attempt++) {
    const rev = await getRev(env);
    const out = await readAll(env);
    if ((await getRev(env)) === rev) return out;
  }
  throw new WriteConflict();
}

async function readAll(env: Env): Promise<Backup> {
  const [subs, methods, fxDaily] = (await env.DB.batch([
    env.DB.prepare('SELECT data FROM subscriptions ORDER BY id'),
    env.DB.prepare('SELECT data FROM methods ORDER BY id'),
    env.DB.prepare('SELECT date, rates, source FROM fx_daily ORDER BY date'),
  ])) as [D1Result<{ data: string }>, D1Result<{ data: string }>, D1Result<{ date: string; rates: string; source: string }>];
  return {
    format: BACKUP_FORMAT,
    version: BACKUP_VERSION,
    exportedAt: new Date().toISOString(),
    subscriptions: subs.results.map((r) => JSON.parse(r.data) as Subscription),
    methods: methods.results.map((r) => JSON.parse(r.data) as PaymentMethod),
    people: await getPeople(env),
    settings: await getSettings(env),
    fx: await getFx(env),
    fxDaily: fxDaily.results.map((r) => ({ date: r.date, rates: JSON.parse(r.rates) as Record<string, number>, source: r.source })),
  };
}

function restorableSettings(raw: unknown): Settings {
  const settings = { ...((raw ?? {}) as Record<string, unknown>) };
  delete settings.publicView;
  delete settings.publicHidden;
  delete settings.publicTitle;
  delete settings.publicPage;
  return settings as unknown as Settings;
}

/** 读取任意版本的备份（兼容 SubPulse 与上游 Calends v1-v6 备份） */
export function parseBackup(raw: unknown): Backup {
  const b = raw as Partial<Backup>;
  if (!b || !Array.isArray(b.subscriptions)) throw new Error(t('server.backup.notBackup'));
  if (b.format && b.format !== BACKUP_FORMAT && !LEGACY_FORMATS.includes(b.format))
    throw new Error(t('server.backup.unknownFormat', { format: String(b.format) }));
  if ((b.version ?? 1) > MAX_ACCEPTED_VERSION) throw new Error(t('server.backup.newerVersion', { version: b.version }));
  const people = Array.isArray(b.people) ? b.people.filter((p) => p && typeof p.id === 'string' && typeof p.name === 'string') : [];
  validatePeopleAvatars(people);
  return {
    format: BACKUP_FORMAT,
    version: b.version ?? 1,
    exportedAt: b.exportedAt ?? '',
    subscriptions: b.subscriptions.map(migrateRenewalRules),
    methods: b.methods ?? [],
    people,
    settings: restorableSettings(b.settings),
    fx: b.fx as FxTable,
    fxDaily: b.fxDaily ?? [],
  };
}

/** 整体替换为备份里的内容；历史汇率按日期合并（同一天以备份为准）。一个事务：失败时原账本不变 */
export async function restoreAll(
  env: Env,
  b: Backup,
): Promise<{
  subscriptions: number;
  methods: number;
  people: number;
  fxDays: number;
}> {
  await restoreLedger(env, {
    subscriptions: b.subscriptions,
    methods: b.methods,
    people: b.people,
    settings: b.settings && Object.keys(b.settings).length ? { ...DEFAULT_SETTINGS, ...b.settings } : undefined,
    fx: b.fx?.rates ? b.fx : undefined,
    fxDaily: b.fxDaily,
  });
  return {
    subscriptions: b.subscriptions.length,
    methods: b.methods.length,
    people: b.people.length,
    fxDays: b.fxDaily.length,
  };
}
