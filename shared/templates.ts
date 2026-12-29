import { t } from './i18n.ts';
import { REMIND_SCHEDULE_PRESETS } from './reminders.ts';
import type { Cycle, Subscription } from './types.ts';

export type SubTemplateId = 'regular' | 'vps' | 'domain' | 'sim';

export interface SubTemplate {
  id: SubTemplateId;
  /** 对应 core.category.* 的内置分类键 */
  categoryKey: 'tools' | 'cloud' | 'domains' | 'phone';
  /** 兼容中英文及常见别名的分类匹配表 */
  categoryAliases: readonly string[];
  cycle: Cycle;
  renewal?: 'manual';
  remindSchedule?: readonly number[];
  /** 是否在基础计费区展开资产轻属性（机房/运营商、管理页、计划放生） */
  showAssetFields: boolean;
}

export const SUB_TEMPLATES: readonly SubTemplate[] = [
  {
    id: 'regular',
    categoryKey: 'tools',
    categoryAliases: ['工具', 'Tools'],
    cycle: { unit: 'month', every: 1 },
    showAssetFields: false,
  },
  {
    id: 'vps',
    categoryKey: 'cloud',
    categoryAliases: ['服务器', 'Cloud & Servers', 'VPS', '云服务'],
    cycle: { unit: 'year', every: 1 },
    renewal: 'manual',
    remindSchedule: REMIND_SCHEDULE_PRESETS.vpsDomain,
    showAssetFields: true,
  },
  {
    id: 'domain',
    categoryKey: 'domains',
    categoryAliases: ['域名', 'Domains'],
    cycle: { unit: 'year', every: 1 },
    renewal: 'manual',
    remindSchedule: REMIND_SCHEDULE_PRESETS.vpsDomain,
    showAssetFields: true,
  },
  {
    id: 'sim',
    categoryKey: 'phone',
    categoryAliases: ['通信', 'Phone & Mobile', '手机卡', '保活'],
    cycle: { unit: 'day', every: 90 },
    renewal: 'manual',
    remindSchedule: REMIND_SCHEDULE_PRESETS.keepAlive,
    showAssetFields: true,
  },
];

export function templateById(id: SubTemplateId): SubTemplate {
  return SUB_TEMPLATES.find((x) => x.id === id) ?? SUB_TEMPLATES[0];
}

/** 根据模板优先匹配账本已有分类，匹配不到时回落到当前分类 */
export function resolveTemplateCategory(id: SubTemplateId, availableCategories: readonly string[], fallback: string): string {
  const tpl = templateById(id);
  const localized = t(`core.category.${tpl.categoryKey}`);
  const candidates = [localized, ...tpl.categoryAliases];
  for (const cand of candidates) {
    const exact = availableCategories.find((c) => c === cand);
    if (exact) return exact;
  }
  for (const cand of candidates) {
    const ci = availableCategories.find((c) => c.toLowerCase() === cand.toLowerCase());
    if (ci) return ci;
  }
  return fallback;
}

/** 判断已有订阅是否属于资产类（VPS / 域名 / 通信或已填写机房/管理页/计划放生） */
export function isAssetLikeSub(s: Pick<Subscription, 'category' | 'datacenter' | 'planToDrop'>): boolean {
  if (s.datacenter?.trim() || s.planToDrop) return true;
  const cat = s.category.trim().toLowerCase();
  return SUB_TEMPLATES.some((tpl) => {
    if (!tpl.showAssetFields) return false;
    return [t(`core.category.${tpl.categoryKey}`), ...tpl.categoryAliases].some((a) => a.toLowerCase() === cat);
  });
}

/** 将快速模板应用到新建表单草稿，保留用户已输入的名称、价格、币种与开始日期 */
export function applySubTemplate(current: Subscription, id: SubTemplateId, availableCategories: readonly string[]): Subscription {
  const tpl = templateById(id);
  const category = resolveTemplateCategory(id, availableCategories, current.category);
  const next: Subscription = {
    ...current,
    category,
    cycle: { ...tpl.cycle },
    renewal: tpl.renewal,
    remindSchedule: tpl.remindSchedule ? [...tpl.remindSchedule] : undefined,
    remindDays: tpl.remindSchedule ? undefined : current.remindDays,
  };
  if (tpl.renewal !== 'manual') {
    delete next.renewal;
    delete next.nextDue;
  }
  if (!tpl.remindSchedule) delete next.remindSchedule;
  return next;
}
