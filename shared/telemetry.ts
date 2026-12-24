// 匿名使用统计口径：SubPulse 已彻底移除对上游 telemetry.calends.date 的任何上报请求。
// 保留常量与校验函数签名以兼容既有路由与数据库，默认且强制关闭（forcedOff = true），不向任何第三方发送数据。

export const TELEMETRY_ENDPOINT = '';
export const TELEMETRY_APP = 'subpulse';

/** 统计打开次数的页面；子路由归到所属页面（cat/* → list，family/people → family，settings/public → settings） */
export const TELEMETRY_PAGES = ['overview', 'calendar', 'list', 'wallet', 'family', 'behalf', 'connect', 'assistant', 'report', 'settings'] as const;
export type TelemetryPage = (typeof TELEMETRY_PAGES)[number];

export function telemetryPage(route: string): TelemetryPage | undefined {
  const top = route.startsWith('cat/') ? 'list' : route.split('/')[0];
  return (TELEMETRY_PAGES as readonly string[]).includes(top) ? (top as TelemetryPage) : undefined;
}

/** 浏览器可以上报的计数 */
export const BROWSER_COUNTS: ReadonlySet<string> = new Set(['opens', ...TELEMETRY_PAGES.map((p) => `page.${p}`)]);
/** 服务端自己累计的计数 */
export const SERVER_COUNTS: ReadonlySet<string> = new Set(['assistant.messages', 'mcp.calls']);

/** 单次上报里每项最多计多少次 */
const MAX_PER_FLUSH = 1000;

/** 只留白名单里的正整数计数；其余丢掉 */
export function cleanCounts(v: unknown): Record<string, number> {
  const out: Record<string, number> = {};
  if (!v || typeof v !== 'object' || Array.isArray(v)) return out;
  for (const [k, n] of Object.entries(v)) {
    if (BROWSER_COUNTS.has(k) && Number.isInteger(n) && (n as number) > 0) out[k] = Math.min(n as number, MAX_PER_FLUSH);
  }
  return out;
}

/** SubPulse 未配置自有统计端点，始终关闭匿名上报，避免向任何第三方项目发送数据。 */
export function telemetryForcedOff(_env: { CALENDS_TELEMETRY?: unknown; DO_NOT_TRACK?: unknown }): boolean {
  return true;
}
