// 注册表的类型与查询：宿主界面（侧栏、手机导航、命令面板、设置里的模块列表、路由与高亮）只问这里「此处有什么」。
// 核心模块登记在 modules.tsx。
import type { ReactNode } from 'react';
import { t } from '../../shared/i18n.ts';
import type { AppState, Settings, Subscription } from '../../shared/types.ts';
import { sortNav } from './router.ts';

/** 路由页面能用到的 App 级数据与弹窗入口 */
export interface AppContext {
  route: string;
  state: AppState;
  today: string;
  readonly: boolean;
  onOpen: (s: Subscription) => void;
  onAdd: () => void;
  onIcs: () => void;
  onReview: (year: string) => void;
  switcher: ReactNode;
}

export interface RouteDef {
  /** 完整路由；以 * 结尾时按前缀匹配 */
  match: string;
  /** true：随首屏打包；false：页面组件是 lazy 的，用到才加载 */
  eager: boolean;
  render: (app: AppContext) => ReactNode;
}

export interface SectionProps {
  state: AppState;
  today: string;
  onOpen: (s: Subscription) => void;
}

/** 页面里的一个独立区块，按 order 排列 */
export interface SectionDef {
  slot: 'overview.section';
  order: number;
  component: (props: SectionProps) => ReactNode;
}

export const sectionsFor = (modules: ModuleDef[], slot: SectionDef['slot']) =>
  modules
    .flatMap((m) => m.sections ?? [])
    .filter((s) => s.slot === slot)
    .sort((a, b) => a.order - b.order);

/** 核心模块：id 同时是入口路由和设置里 hiddenNav / navOrder 的键 */
export interface ModuleDef {
  id: string;
  nav: {
    icon: string;
    /** app.nav.* 与 app.navShort.* 的键，取用时再翻译 */
    label: string;
    /** 设置里给不给显隐开关 */
    hideable: boolean;
    /** 设置里可选为启动页 */
    startOption?: boolean;
    /** 返回 false 时入口不出现（设置里的模块列表除外） */
    when?: (st: Settings) => boolean;
    /** 只读时手机导航不放这个入口（桌面侧栏与命令面板照常） */
    phoneNeedsWrite?: boolean;
  };
  routes: RouteDef[];
  sections?: SectionDef[];
}

/** 一个可见的导航入口。 */
export interface NavEntry {
  group: 'core';
  path: string;
  label: string;
  icon: string;
}

const matches = (route: string, pattern: string) => (pattern.endsWith('*') ? route.startsWith(pattern.slice(0, -1)) : route === pattern);
export const routeFor = (routes: RouteDef[], route: string) => routes.find((r) => matches(route, r.match));
/** 当前路由属于哪个模块：高亮据此判断 */
export const moduleFor = <M extends { routes: RouteDef[] }>(modules: M[], route: string) => modules.find((m) => routeFor(m.routes, route));

/** 全部核心模块，按设置里拖出的顺序；不看显隐 */
export const orderedModules = (modules: ModuleDef[], navOrder: string[] | undefined) => sortNav(modules, (m) => m.id, navOrder);

/** 实际显示的核心入口：去掉设置里隐藏的和当前不可用的 */
export function coreNav(modules: ModuleDef[], st: Settings): Array<NavEntry & { labelKey: string; phoneNeedsWrite?: boolean }> {
  const hidden = st.hiddenNav ?? [];
  return orderedModules(modules, st.navOrder)
    .filter((m) => !hidden.includes(m.id) && (m.nav.when?.(st) ?? true))
    .map((m) => ({
      group: 'core',
      path: m.id,
      label: t(`app.nav.${m.nav.label}`),
      labelKey: m.nav.label,
      icon: m.nav.icon,
      phoneNeedsWrite: m.nav.phoneNeedsWrite,
    }));
}
