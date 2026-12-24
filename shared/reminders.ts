import { t } from './i18n.ts';
import type { Settings, Subscription } from './types.ts';

export const MAX_REMIND_SCHEDULE_LEN = 8;
export const MAX_REMIND_DAY = 365;

/** 场景化多节点提醒预设（从远到近降序） */
export const REMIND_SCHEDULE_PRESETS = {
  vpsDomain: [30, 7, 3, 0] as readonly number[],
  keepAlive: [14, 7, 3, 0] as readonly number[],
  standard: [7, 3, 1, 0] as readonly number[],
} as const;

export type RemindSchedulePresetId = keyof typeof REMIND_SCHEDULE_PRESETS;

/** 校验多节点提醒数组：最多 8 个节点，每个节点为 0..365 的整数；空数组表示明确关闭 */
export function remindScheduleError(value: unknown): string | undefined {
  if (value == null) return undefined;
  if (!Array.isArray(value) || value.length > MAX_REMIND_SCHEDULE_LEN) return t('core.subError.remindSchedule');
  for (const n of value) {
    if (typeof n !== 'number' || !Number.isInteger(n) || n < 0 || n > MAX_REMIND_DAY) return t('core.subError.remindSchedule');
  }
  return undefined;
}

/** 归一化多节点提醒：去重、降序排列；空数组保留（表示显式关闭） */
export function normalizeRemindSchedule(value: unknown): number[] | undefined {
  if (value == null) return undefined;
  if (!Array.isArray(value)) return undefined;
  const set = new Set<number>();
  for (const raw of value) {
    const n = Number(raw);
    if (Number.isInteger(n) && n >= 0 && n <= MAX_REMIND_DAY) set.add(n);
  }
  return [...set].sort((a, b) => b - a).slice(0, MAX_REMIND_SCHEDULE_LEN);
}

export interface EffectiveReminder {
  mode: 'off' | 'schedule' | 'legacy';
  /** 生效的提前提醒天数列表（降序） */
  days: number[];
  /** 旧单节点模式下的原始提前天数（用于兼容 remind > 1 时附带提前 1 天提醒与单 VALARM） */
  legacyLead?: number;
}

/**
 * 计算某订阅最终生效的提醒策略：
 * 1. 订阅自身的 remindSchedule（最高优先级，[] 表示明确关闭）
 * 2. 订阅自身的 remindDays（-1 表示明确关闭）
 * 3. 全局设置的 remindSchedule（[] 表示全局默认关闭）
 * 4. 全局设置的 remindDays（兼容既有默认行为）
 */
export function effectiveRemindSchedule(
  sub: Pick<Subscription, 'remindDays' | 'remindSchedule'>,
  settings: Pick<Settings, 'remindDays' | 'remindSchedule'>,
): EffectiveReminder {
  if (sub.remindSchedule !== undefined) {
    const days = normalizeRemindSchedule(sub.remindSchedule) ?? [];
    return days.length ? { mode: 'schedule', days } : { mode: 'off', days: [] };
  }
  if (sub.remindDays !== undefined) {
    if (sub.remindDays < 0) return { mode: 'off', days: [] };
    const lead = sub.remindDays;
    return { mode: 'legacy', days: lead > 1 ? [lead, 1] : [lead], legacyLead: lead };
  }
  if (settings.remindSchedule !== undefined) {
    const days = normalizeRemindSchedule(settings.remindSchedule) ?? [];
    return days.length ? { mode: 'schedule', days } : { mode: 'off', days: [] };
  }
  if (settings.remindDays < 0) return { mode: 'off', days: [] };
  const lead = settings.remindDays;
  return { mode: 'legacy', days: lead > 1 ? [lead, 1] : [lead], legacyLead: lead };
}

/**
 * 判断距离目标日 `daysUntil` 天时是否应该触发提醒。
 * - schedule 模式：精确命中配置的每个节点（如 [30, 7, 3, 0]）
 * - legacy 模式：保持既有行为（remind 天前 + 若 remind > 1 则前 1 天 + 手动到期等 includeZero 场景下当天）
 */
export function matchesRemindDay(
  daysUntil: number,
  sub: Pick<Subscription, 'remindDays' | 'remindSchedule'>,
  settings: Pick<Settings, 'remindDays' | 'remindSchedule'>,
  opts?: { includeZero?: boolean },
): boolean {
  if (!Number.isInteger(daysUntil) || daysUntil < 0) return false;
  const eff = effectiveRemindSchedule(sub, settings);
  if (eff.mode === 'off') return false;
  if (eff.mode === 'schedule') return eff.days.includes(daysUntil);
  const lead = eff.legacyLead!;
  return daysUntil === lead || (lead > 1 && daysUntil === 1) || (!!opts?.includeZero && daysUntil === 0);
}

/** 供 ICS 生成 VALARM 使用的提前天数列表（旧单节点模式只产 1 个 VALARM，保持既有行为；多节点模式为每个节点各产 1 个 VALARM） */
export function icsRemindDays(
  sub: Pick<Subscription, 'remindDays' | 'remindSchedule'>,
  settings: Pick<Settings, 'remindDays' | 'remindSchedule'>,
): number[] {
  const eff = effectiveRemindSchedule(sub, settings);
  if (eff.mode === 'off') return [];
  if (eff.mode === 'schedule') return eff.days;
  return [eff.legacyLead!];
}

/** 简洁展示多节点数组，如 [30, 7, 3, 0] → "30 / 7 / 3 / 0" */
export function formatRemindNodes(days: readonly number[]): string {
  return [...days].sort((a, b) => b - a).join(' / ');
}
