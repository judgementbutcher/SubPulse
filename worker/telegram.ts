// Telegram Bot 助手：直接复用通知渠道里的原 Bot（settings.channels 中的 telegram 渠道），
// 同时支持结构化命令 + Inline 按钮 + 内置 AI 助手（自然语言与账单截图识别，写操作经 dry_run 预览确认后落库）。
import {
  addDays,
  addMonths,
  chargesBetween,
  convert,
  currentPhase,
  currentPrice,
  cycleLabel,
  diffDays,
  effectiveStatus,
  isManual,
  isPostpaid,
  manualDue,
  memberAboard,
  memberBillMonths,
  memberCollection,
  memberUnpaidFrom,
  nextCharge,
  priceAt,
  runwayFor,
  todayIn,
  totals,
} from '../shared/billing.ts';
import { isConfigured } from '../shared/ai-providers.ts';
import { resolveState } from '../shared/bundle.ts';
import { dropOldImages, type ApiMessage } from '../shared/deepseek.ts';
import { cnDate, esc, money, monthLabel, relDays } from '../shared/format.ts';
import { toBaseOrNaN } from '../shared/fx.ts';
import { locale, t } from '../shared/i18n.ts';
import { listHaystack } from '../shared/list-scope.ts';
import { channelsOf, type AppState, type Channel, type PaymentMethod, type Subscription } from '../shared/types.ts';
import { apply, applyErrorStatus, getConfig, runAssistantTurn, type AssistantProposal } from './ai/assistant.ts';
import { toolTitle } from './ai/mcp-tools.ts';
import { monthReportOut } from './ai/report-tools.ts';
import { constantEqual, randomToken } from './auth.ts';
import { egressFirstParty } from './egress.ts';
import type { Env } from './env.ts';
import { refreshFx } from './fx.ts';
import { applyLocale, settingsLocale } from './i18n.ts';
import { dockerLiveHub } from './live.ts';
import { getKv, getSettings, loadState, putKv } from './store.ts';
import {
  TELEGRAM_BOT_KV_KEY,
  buildDigestKeyboard,
  encodeCallback,
  getTelegramBotState,
  pruneExpiredTokens,
  resolveCallbackRaw,
  safeSiteOrigin,
  utf8ByteLength,
  webAppUrl,
  type InlineButton,
  type TelegramBotState,
} from './telegram-digest.ts';
import { WriteConflict, withWriteGuard } from './write-guard.ts';

export { TELEGRAM_BOT_KV_KEY, buildDigestKeyboard, getTelegramBotState, utf8ByteLength, type InlineButton, type TelegramBotState };

const TELEGRAM_API_BASE = 'https://api.telegram.org';
const TELEGRAM_TIMEOUT_MS = 12_000;
const PAGE_SIZE = 5;
const MAX_TEXT_LENGTH = 3900;
const MAX_PHOTO_BYTES = 4 * 1024 * 1024;
const MAX_HISTORY_MESSAGES = 16;
const DRAFT_TTL_MS = 15 * 60_000;

const DRAFT_PREFIX = 'tg-draft:';

export interface TelegramBotStatus {
  enabled: boolean;
  channelId: string | null;
  boundToChannel: boolean;
  webhookUrl: string | null;
  registeredAt: string | null;
  botUsername: string | null;
  botName: string | null;
  aiConfigured: boolean;
  commandsCount: number;
}

export interface TelegramUser {
  id: number;
  username?: string;
  first_name?: string;
}

export interface TelegramChat {
  id: number;
  type?: string;
}

export interface TelegramPhotoSize {
  file_id: string;
  width: number;
  height: number;
  file_size?: number;
}

export interface TelegramMessage {
  message_id: number;
  chat: TelegramChat;
  from?: TelegramUser;
  text?: string;
  caption?: string;
  photo?: TelegramPhotoSize[];
}

export interface TelegramCallbackQuery {
  id: string;
  from: TelegramUser;
  message?: TelegramMessage;
  data?: string;
}

export interface TelegramUpdate {
  update_id: number;
  message?: TelegramMessage;
  callback_query?: TelegramCallbackQuery;
}

export interface ParsedCommand {
  command: string;
  args: string;
}

interface PendingDraftBatch {
  chatId: number;
  proposals: AssistantProposal[];
  summaryHtml: string;
  createdAt: number;
  exp: number;
  applied?: boolean;
}

interface TelegramChatRecord {
  createdAt: string;
  history: ApiMessage[];
}

export function telegramCommands(zh = isZh()): Array<{ command: string; description: string }> {
  return zh
    ? [
        { command: 'overview', description: '账本概览与月度支出' },
        { command: 'upcoming', description: '即将扣款与到期（可加天数）' },
        { command: 'list', description: '订阅列表（支持状态筛选）' },
        { command: 'find', description: '搜索订阅：/find 关键词' },
        { command: 'sub', description: '查看与管理订阅：/sub 名称或ID' },
        { command: 'wallet', description: '钱包余额与续航预警' },
        { command: 'carpool', description: '合租与代付待收款项' },
        { command: 'month', description: '月度账单：/month YYYY-MM' },
        { command: 'topup', description: '钱包充值：/topup 钱包 金额 [备注]' },
        { command: 'balance', description: '校准余额：/balance 钱包 余额' },
        { command: 'fx', description: '汇率状态与手动刷新' },
        { command: 'new', description: '清空当前 AI 对话上下文' },
        { command: 'help', description: '使用帮助与会话 ID' },
      ]
    : [
        { command: 'overview', description: 'Ledger overview & monthly spend' },
        { command: 'upcoming', description: 'Upcoming charges & renewals' },
        { command: 'list', description: 'List subscriptions (optional filter)' },
        { command: 'find', description: 'Search subscriptions: /find query' },
        { command: 'sub', description: 'Inspect & manage: /sub name or id' },
        { command: 'wallet', description: 'Wallets, balances & runway' },
        { command: 'carpool', description: 'Shared plan & proxy receivables' },
        { command: 'month', description: 'Monthly bill: /month YYYY-MM' },
        { command: 'topup', description: 'Wallet top-up: /topup wallet amount' },
        { command: 'balance', description: 'Set wallet balance: /balance wallet amt' },
        { command: 'fx', description: 'Exchange rates & refresh' },
        { command: 'new', description: 'Reset AI conversation context' },
        { command: 'help', description: 'Help & chat ID' },
      ];
}

/* ---------------------------------------------------------------- helpers -- */

const isZh = () => locale().startsWith('zh');

function L(zh: string, en: string): string {
  return isZh() ? zh : en;
}

function truncate(value: string, max: number): string {
  if (value.length <= max) return value;
  return `${value.slice(0, Math.max(0, max - 1))}…`;
}

export function parseChatIdList(raw: string | undefined): Set<string> {
  const ids = new Set<string>();
  if (!raw) return ids;
  for (const token of raw.split(/[\s,;]+/u)) {
    const trimmed = token.trim();
    if (/^-?\d+$/u.test(trimmed)) ids.add(trimmed);
  }
  return ids;
}

export function allowedChatIdsFor(channel: Channel): Set<string> {
  const ids = parseChatIdList(channel.config.chatId);
  for (const extra of parseChatIdList(channel.config.allowedChatIds)) ids.add(extra);
  return ids;
}

export function parseTelegramCommand(text: string): ParsedCommand | null {
  const trimmed = text.trim();
  const match = /^\/([a-zA-Z0-9_]{1,32})(?:@[a-zA-Z0-9_]+)?(?:\s+([\s\S]*))?$/u.exec(trimmed);
  if (match === null) return null;
  return {
    command: (match[1] ?? '').toLowerCase(),
    args: (match[2] ?? '').trim(),
  };
}

/** 将 AI 回复中的常用 Markdown 安全转为 Telegram HTML 子集 */
export function markdownToTelegramHtml(raw: string): string {
  const text = raw.trim();
  if (!text) return '';
  const sentinel = `TGCODE${Math.random().toString(36).slice(2, 10)}`;
  const codeBlocks: string[] = [];
  let work = text.replace(/```(?:[\w+-]*)\n?([\s\S]*?)```/gu, (_m, body: string) => {
    const idx = codeBlocks.length;
    codeBlocks.push(`<pre>${esc(body.replace(/\n$/, ''))}</pre>`);
    return `${sentinel}CB${idx}END`;
  });
  const inlineCodes: string[] = [];
  work = work.replace(/`([^`\n]+)`/gu, (_m, body: string) => {
    const idx = inlineCodes.length;
    inlineCodes.push(`<code>${esc(body)}</code>`);
    return `${sentinel}IC${idx}END`;
  });
  work = esc(work);
  // Markdown links [label](https://...)
  work = work.replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/gu, (_m, label: string, url: string) => `<a href="${url}">${label}</a>`);
  // Headings -> bold line
  work = work.replace(/^#{1,6}\s+(.+)$/gmu, '<b>$1</b>');
  // Bold **text**
  work = work.replace(/\*\*([^*\n]+)\*\*/gu, '<b>$1</b>');
  // Italic *text* (only when non-space inside)
  work = work.replace(/(^|[\s(（])\*([^*\s][^*\n]*?)\*(?=[\s.,!?;:)）]|$)/gmu, '$1<i>$2</i>');
  // Restore code spans and blocks
  const icRe = new RegExp(`${sentinel}IC(\\d+)END`, 'gu');
  const cbRe = new RegExp(`${sentinel}CB(\\d+)END`, 'gu');
  work = work.replace(icRe, (_m, i: string) => inlineCodes[Number(i)] ?? '');
  work = work.replace(cbRe, (_m, i: string) => codeBlocks[Number(i)] ?? '');
  return work;
}

function notifyLiveNode(env: Env): void {
  if (env.RUNTIME && env.RUNTIME !== 'cloudflare' && dockerLiveHub.size) {
    void dockerLiveHub.notifyIfChanged(env).catch((e) => console.error('[live]', e));
  }
}

/* ----------------------------------------------------------- Telegram API -- */

interface TelegramApiResult {
  ok: boolean;
  description?: string;
  result?: unknown;
}

async function callTelegram(token: string, method: string, payload: Record<string, unknown>): Promise<TelegramApiResult> {
  const res = await egressFirstParty(
    `${TELEGRAM_API_BASE}/bot${token}/${method}`,
    {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify(payload),
    },
    TELEGRAM_TIMEOUT_MS,
  );
  const raw = await res.text();
  try {
    return JSON.parse(raw) as TelegramApiResult;
  } catch {
    return { ok: false, description: `HTTP ${res.status}` };
  }
}

async function sendMessage(token: string, chatId: number, text: string, keyboard?: InlineButton[][], replyToMessageId?: number): Promise<number | undefined> {
  const payload: Record<string, unknown> = {
    chat_id: chatId,
    text: truncate(text, MAX_TEXT_LENGTH),
    parse_mode: 'HTML',
    link_preview_options: { is_disabled: true },
  };
  if (keyboard && keyboard.length > 0) payload.reply_markup = { inline_keyboard: keyboard };
  if (replyToMessageId !== undefined) payload.reply_parameters = { message_id: replyToMessageId, allow_sending_without_reply: true };
  let res = await callTelegram(token, 'sendMessage', payload);
  if (!res.ok && res.description?.toLowerCase().includes('parse entities')) {
    // 兜底：若 HTML 解析失败则去掉 parse_mode 纯文本重发，避免静默丢失回复
    delete payload.parse_mode;
    payload.text = truncate(text.replace(/<[^>]+>/gu, ''), MAX_TEXT_LENGTH);
    res = await callTelegram(token, 'sendMessage', payload);
  }
  if (!res.ok) {
    console.error('[telegram] sendMessage failed:', res.description);
    return undefined;
  }
  const msg = res.result as { message_id?: number } | undefined;
  return typeof msg?.message_id === 'number' ? msg.message_id : undefined;
}

async function editMessage(token: string, chatId: number, messageId: number, text: string, keyboard?: InlineButton[][]): Promise<void> {
  const payload: Record<string, unknown> = {
    chat_id: chatId,
    message_id: messageId,
    text: truncate(text, MAX_TEXT_LENGTH),
    parse_mode: 'HTML',
    link_preview_options: { is_disabled: true },
    reply_markup: { inline_keyboard: keyboard ?? [] },
  };
  let res = await callTelegram(token, 'editMessageText', payload);
  if (!res.ok && res.description?.toLowerCase().includes('parse entities')) {
    delete payload.parse_mode;
    payload.text = truncate(text.replace(/<[^>]+>/gu, ''), MAX_TEXT_LENGTH);
    res = await callTelegram(token, 'editMessageText', payload);
  }
  if (!res.ok && !res.description?.includes('message is not modified')) {
    console.error('[telegram] editMessageText failed:', res.description);
  }
}

async function answerCallback(token: string, callbackQueryId: string, text?: string): Promise<void> {
  const payload: Record<string, unknown> = { callback_query_id: callbackQueryId };
  if (text) payload.text = truncate(text, 180);
  await callTelegram(token, 'answerCallbackQuery', payload).catch(() => {});
}

async function sendTyping(token: string, chatId: number): Promise<void> {
  await callTelegram(token, 'sendChatAction', { chat_id: chatId, action: 'typing' }).catch(() => {});
}

/* ----------------------------------------------------- bot config & setup -- */

export async function resolveBoundTelegramChannel(env: Env): Promise<{ bot: TelegramBotState; channel: Channel; token: string } | null> {
  const bot = await getTelegramBotState(env);
  if (!bot?.enabled || !bot.secret || !bot.channelId) return null;
  const settings = await getSettings(env);
  const channel = channelsOf(settings).find((c) => c.id === bot.channelId && c.kind === 'telegram');
  const token = channel?.config.token?.trim();
  if (!channel || !token) return null;
  return { bot, channel, token };
}

export async function getTelegramStatus(env: Env, channelId?: string): Promise<TelegramBotStatus> {
  const [bot, settings, aiCfg] = await Promise.all([getTelegramBotState(env), getSettings(env), getConfig(env)]);
  const channelExists = !!(bot?.channelId && channelsOf(settings).some((c) => c.id === bot.channelId && c.kind === 'telegram'));
  const enabled = !!(bot?.enabled && channelExists);
  return {
    enabled,
    channelId: enabled ? bot!.channelId : null,
    boundToChannel: enabled && (!channelId || bot!.channelId === channelId),
    webhookUrl: enabled ? (bot!.webhookUrl ?? null) : null,
    registeredAt: enabled ? (bot!.registeredAt ?? null) : null,
    botUsername: enabled ? (bot!.botUsername ?? null) : null,
    botName: enabled ? (bot!.botName ?? null) : null,
    aiConfigured: !!(aiCfg && isConfigured(aiCfg)),
    commandsCount: telegramCommands().length,
  };
}

export async function setupTelegramBot(env: Env, channelId: string): Promise<TelegramBotStatus> {
  const settings = await getSettings(env);
  const channel = channelsOf(settings).find((c) => c.id === channelId && c.kind === 'telegram');
  if (!channel) throw new Error(t('server.telegram.channelNotFound'));
  const token = channel.config.token?.trim();
  if (!token) throw new Error(t('server.telegram.missingToken'));
  if (allowedChatIdsFor(channel).size === 0) throw new Error(t('server.telegram.missingChatId'));

  const base = safeSiteOrigin(env.SITE_URL || settings.siteUrl);
  if (!base || !base.startsWith('https://')) {
    throw new Error(t('server.telegram.httpsRequired'));
  }
  const webhookUrl = `${base}/api/integrations/telegram/webhook`;
  const existing = await getTelegramBotState(env);
  const secret = existing?.secret && existing.channelId === channel.id ? existing.secret : randomToken(24);

  const meRes = await callTelegram(token, 'getMe', {});
  if (!meRes.ok) throw new Error(t('server.telegram.apiError', { error: meRes.description ?? 'getMe failed' }));
  const me = (meRes.result ?? {}) as { username?: string; first_name?: string };

  const whRes = await callTelegram(token, 'setWebhook', {
    url: webhookUrl,
    secret_token: secret,
    allowed_updates: ['message', 'callback_query'],
  });
  if (!whRes.ok) throw new Error(t('server.telegram.apiError', { error: whRes.description ?? 'setWebhook failed' }));

  applyLocale(settingsLocale(settings));
  await callTelegram(token, 'setMyCommands', { commands: telegramCommands() }).catch(() => {});

  const next: TelegramBotState = {
    enabled: true,
    channelId: channel.id,
    secret,
    webhookUrl,
    registeredAt: new Date().toISOString(),
    botUsername: me.username,
    botName: me.first_name,
  };
  await putKv(env, TELEGRAM_BOT_KV_KEY, next);
  return getTelegramStatus(env, channel.id);
}

export async function teardownTelegramBot(env: Env): Promise<{ ok: true }> {
  const bound = await resolveBoundTelegramChannel(env);
  if (bound) {
    await callTelegram(bound.token, 'deleteWebhook', {}).catch(() => {});
  }
  const cur = await getTelegramBotState(env);
  if (cur) {
    await putKv(env, TELEGRAM_BOT_KV_KEY, { ...cur, enabled: false } satisfies TelegramBotState);
  }
  return { ok: true };
}

/** 渠道列表保存后检查：如果绑定的 Telegram 渠道被删除了，自动停用助手绑定 */
export async function syncTelegramBotBinding(env: Env, channels: readonly Channel[] | undefined): Promise<void> {
  const cur = await getTelegramBotState(env);
  if (!cur?.enabled) return;
  const stillThere = (channels ?? []).some((c) => c.id === cur.channelId && c.kind === 'telegram' && !!c.config.token?.trim());
  if (!stillThere) {
    await putKv(env, TELEGRAM_BOT_KV_KEY, { ...cur, enabled: false } satisfies TelegramBotState);
  }
}

/* ------------------------------------------------------------- view helpers -- */

function statusBadge(st: string): string {
  switch (st) {
    case 'active':
      return L('🟢 在用', '🟢 Active');
    case 'trial':
      return L('🧪 试用中', '🧪 Trial');
    case 'ending':
      return L('⏳ 即将到期', '⏳ Ending');
    case 'paused':
      return L('⏸ 已暂停', '⏸ Paused');
    case 'ended':
      return L('⏹ 已结束', '⏹ Ended');
    case 'terminated':
      return L('⛔ 已停用', '⛔ Terminated');
    case 'lifetime':
      return L('♾️ 买断', '♾️ Lifetime');
    case 'upcoming':
      return L('🗓 未开始', '🗓 Upcoming');
    default:
      return st;
  }
}

function findSubscriptionLoose(st: AppState, query: string, today: string): { match?: Subscription; candidates: Subscription[] } {
  const q = query.trim();
  if (!q) return { candidates: [] };
  const byId = st.subscriptions.find((s) => s.id === q);
  if (byId) return { match: byId, candidates: [byId] };
  const lower = q.toLowerCase();
  const exact = st.subscriptions.filter((s) => s.name.toLowerCase() === lower);
  if (exact.length === 1) return { match: exact[0], candidates: exact };
  if (exact.length > 1) return { candidates: exact };
  const partial = st.subscriptions.filter((s) => s.name.toLowerCase().includes(lower));
  if (partial.length === 1) return { match: partial[0], candidates: partial };
  if (partial.length > 1) return { candidates: partial };
  const hay = st.subscriptions.filter((s) => listHaystack(st, s, today).includes(lower));
  if (hay.length === 1) return { match: hay[0], candidates: hay };
  return { candidates: hay };
}

function findMethodLoose(st: AppState, query: string): { match?: PaymentMethod; candidates: PaymentMethod[] } {
  const q = query.trim();
  if (!q) return { candidates: [] };
  const byId = st.methods.find((m) => m.id === q);
  if (byId) return { match: byId, candidates: [byId] };
  const lower = q.toLowerCase();
  const exact = st.methods.filter((m) => m.name.toLowerCase() === lower);
  if (exact.length === 1) return { match: exact[0], candidates: exact };
  const partial = st.methods.filter((m) => m.name.toLowerCase().includes(lower));
  if (partial.length === 1) return { match: partial[0], candidates: partial };
  return { candidates: exact.length > 1 ? exact : partial };
}

interface PendingReceivableItem {
  kind: 'share' | 'proxy';
  sub: Subscription;
  memberId: string; // '_' for proxy
  who: string;
  contact: string;
  dueDate: string;
  days: number;
  amount: string;
  billText: string;
}

function collectPendingReceivables(state: AppState, today: string, onlySubId?: string): PendingReceivableItem[] {
  const resolved = resolveState(state);
  const base = resolved.settings.baseCurrency;
  const collect = resolved.settings.collectCurrency ?? base;
  const items: PendingReceivableItem[] = [];

  for (const s of resolved.subscriptions) {
    if (onlySubId && s.id !== onlySubId) continue;
    if (s.share?.role === 'owner') {
      const st = effectiveStatus(s, today);
      if (!['active', 'ending', 'paused'].includes(st)) continue;
      for (const m of s.share.members) {
        if (m.exempt || !memberAboard(m, today)) continue;
        const due = memberUnpaidFrom(s, m);
        if ((s.end && due > s.end) || (m.left && due >= m.left)) continue;
        const days = diffDays(today, due);
        if (days > 14 && !onlySubId) continue;
        const every = memberBillMonths(s, m, due);
        const period = memberCollection(s, m, due, collect);
        const fee = money(toBaseOrNaN(resolved, period.amount, period.currency, undefined, collect), collect);
        const contact = (m.contactVia && m.contact ? `${m.contactVia} ${m.contact}` : (m.contact ?? m.tg)) ?? '';
        items.push({
          kind: 'share',
          sub: s,
          memberId: m.id,
          who: m.name,
          contact,
          dueDate: due,
          days,
          amount: fee,
          billText: L(`每 ${every} 个月`, `every ${every} mo`),
        });
      }
    }
  }
  return items.sort((a, b) => a.days - b.days || a.sub.name.localeCompare(b.sub.name));
}

/* --------------------------------------------------------------- renderers -- */

function quoteBlock(lines: readonly string[]): string {
  return `<blockquote>${lines.filter(Boolean).join('\n')}</blockquote>`;
}

function dueCountdown(days: number): string {
  if (days < 0) return L(`已逾期 ${-days} 天`, `${-days}d overdue`);
  return relDays(days);
}

function urgencyDot(days: number): string {
  if (days <= 0) return '🔴';
  if (days <= 3) return '🟠';
  return '🟢';
}

function formatUpdatedAt(iso: string | undefined): string {
  if (!iso) return '—';
  const m = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})/.exec(iso);
  return m ? `${m[1]} ${m[2]} UTC` : iso;
}

function renderHelp(chatId: number, aiConfigured: boolean): string {
  if (isZh()) {
    const blocks = [
      '<b>SubPulse 订阅助手</b>',
      quoteBlock([
        '<b>常用查询</b>',
        '<code>/overview</code>　账本概览与支出汇总',
        '<code>/upcoming [天数]</code>　即将扣款与到期（默认 30 天）',
        '<code>/list [状态]</code>　订阅列表（active / manual / drop / paused / ended）',
        '<code>/find 关键词</code>　搜索订阅（别名 <code>/s</code>）',
        '<code>/sub 名称</code>　单条订阅详情与快捷管理',
        '<code>/wallet</code>　钱包余额与续航预警',
        '<code>/carpool</code>　合租待收款项',
        '<code>/month [YYYY-MM]</code>　月度账单明细',
        '<code>/fx</code>　当前汇率与刷新',
      ]),
      quoteBlock(['<b>快捷记账</b>', '<code>/topup 钱包名 金额 [备注]</code>　钱包充值并校准余额', '<code>/balance 钱包名 新余额</code>　直接校准钱包余额']),
      quoteBlock(
        aiConfigured
          ? [
              '<b>🤖 AI 助手（已就绪）</b>',
              '直接发自然语言（如「刚续了 Claude Pro 20刀月付」「本月一共花了多少」）或<b>收据/账单截图</b>。',
              '所有写入都会先展示草稿，点按钮确认后才入账。发送 <code>/new</code> 清空上下文。',
            ]
          : ['<b>🤖 AI 助手（未配置）</b>', '在网页端配置 AI 模型后，即可直接在此用自然语言或截图记账。'],
      ),
      `当前会话 ID：<code>${chatId}</code>`,
    ];
    return blocks.join('\n\n');
  }
  const blocks = [
    '<b>SubPulse Assistant</b>',
    quoteBlock([
      '<b>Queries</b>',
      '<code>/overview</code>  Ledger summary & spend',
      '<code>/upcoming [days]</code>  Upcoming renewals (default 30d)',
      '<code>/list [filter]</code>  Subscriptions (active / manual / drop / paused / ended)',
      '<code>/find query</code>  Search subscriptions (alias <code>/s</code>)',
      '<code>/sub name</code>  Subscription detail & quick actions',
      '<code>/wallet</code>  Wallets & balance runway',
      '<code>/carpool</code>  Shared plan receivables',
      '<code>/month [YYYY-MM]</code>  Monthly bill',
      '<code>/fx</code>  Exchange rates & refresh',
    ]),
    quoteBlock([
      '<b>Quick Actions</b>',
      '<code>/topup wallet amount [note]</code>  Record wallet top-up',
      '<code>/balance wallet amount</code>  Calibrate wallet balance',
    ]),
    quoteBlock(
      aiConfigured
        ? [
            '<b>🤖 AI Assistant (Ready)</b>',
            'Send plain text or a <b>receipt screenshot</b> directly. Write actions always show a draft for confirmation first. Send <code>/new</code> to reset.',
          ]
        : ['<b>🤖 AI Assistant (Not configured)</b>', 'Configure an AI provider in the web app to enable natural language & screenshot capture.'],
    ),
    `Chat ID: <code>${chatId}</code>`,
  ];
  return blocks.join('\n\n');
}

function renderOverview(state: AppState, today: string, siteUrl: string | undefined): { text: string; keyboard: InlineButton[][] } {
  const resolved = resolveState(state);
  const base = resolved.settings.baseCurrency;
  const tot = totals(resolved, today);
  const ym = today.slice(0, 7);
  const monthRep = monthReportOut(resolved, ym, today);
  const curMonth = monthRep.months.find((m) => m.month === ym);

  const upcoming7 = collectUpcoming(resolved, today, 7);
  const receivables = collectPendingReceivables(resolved, today);
  const overdueCarpool = receivables.filter((x) => x.days <= 0).length;
  const lowWallets = resolved.methods.filter((m) => {
    const r = runwayFor(m, resolved, today);
    return !!(r?.shortfall && diffDays(today, r.shortfall.date) <= (m.lowRunwayDays ?? 30));
  });

  const coreLines = [
    `<b>${L('核心支出', 'Recurring Spend')}</b>`,
    `${L('月均支出', 'Monthly')}　<b>${esc(money(tot.mrr, base))}</b>`,
    `${L('年化预计', 'Yearly')}　<b>${esc(money(tot.mrr * 12, base))}</b>`,
    `${L('在用订阅', 'Active')}　<b>${tot.activeCount}</b> / ${resolved.subscriptions.length} ${L('项', '')}`.trim(),
  ];
  if (tot.recoverMrr > 0.005) {
    coreLines.push(`${L('合租回血', 'Carpool')}　<b>+${esc(money(tot.recoverMrr, base))}</b> / ${L('月', 'mo')}`);
  }

  const sections: string[] = [`📊 <b>${L('账本概览', 'Ledger Overview')}</b>　<code>${today}</code>`, quoteBlock(coreLines)];

  if (curMonth && curMonth.total != null) {
    const mLabel = monthLabel(ym, { year: false, long: true });
    sections.push(
      quoteBlock([
        `<b>${L(`本月账单（${mLabel}）`, `This Month (${mLabel})`)}</b>`,
        `${L('合计', 'Total')}　<b>${esc(money(curMonth.total, base))}</b>`,
        `${L('已付', 'Paid')}　<b>${esc(money(curMonth.paid ?? 0, base))}</b>　｜　${L('待付', 'Pending')}　<b>${esc(money(curMonth.pending ?? 0, base))}</b>`,
      ]),
    );
  }

  const alerts: string[] = [];
  if (upcoming7.length > 0) alerts.push(`📅 ${L(`未来 7 天有 <b>${upcoming7.length} 项</b> 扣款或到期`, `<b>${upcoming7.length}</b> due within 7 days`)}`);
  if (overdueCarpool > 0) alerts.push(`💰 ${L(`有 <b>${overdueCarpool} 笔</b> 合租待收已到期`, `<b>${overdueCarpool}</b> receivables due/overdue`)}`);
  if (lowWallets.length > 0) alerts.push(`⚠️ ${L(`有 <b>${lowWallets.length} 个</b> 钱包余额续航预警`, `<b>${lowWallets.length}</b> wallet(s) low balance`)}`);
  if (alerts.length > 0) {
    sections.push(quoteBlock([`<b>${L('近期提醒', 'Attention')}</b>`, ...alerts]));
  }

  const webUrl = webAppUrl(siteUrl, '/overview');
  const keyboard: InlineButton[][] = [
    [
      { text: `📅 ${L('即将扣款', 'Upcoming')}`, callback_data: 'm:up:30:0' },
      { text: `📋 ${L('订阅列表', 'List')}`, callback_data: 'm:ls:act:0' },
    ],
    [
      { text: `💳 ${L('钱包续航', 'Wallets')}`, callback_data: 'm:wl' },
      { text: `👥 ${L('合租待收', 'Carpool')}`, callback_data: 'm:cp:0' },
    ],
    [
      { text: `🧾 ${L('本月账单', 'Month Bill')}`, callback_data: `m:mo:${ym}` },
      { text: `💱 ${L('汇率', 'FX')}`, callback_data: 'm:fx' },
    ],
  ];
  if (webUrl) keyboard.push([{ text: `🌐 ${L('打开 SubPulse', 'Open SubPulse')}`, url: webUrl }]);
  return { text: sections.join('\n\n'), keyboard };
}

interface UpcomingEntry {
  sub: Subscription;
  date: string;
  days: number;
  amount: string;
  conv?: string;
  tag: string;
  manual: boolean;
  methodName?: string;
}

function collectUpcoming(state: AppState, today: string, daysAhead: number): UpcomingEntry[] {
  const resolved = resolveState(state);
  const base = resolved.settings.baseCurrency;
  const endDay = addDays(today, daysAhead);
  const methodById = new Map(resolved.methods.map((m) => [m.id, m.name]));
  const out: UpcomingEntry[] = [];

  for (const s of resolved.subscriptions) {
    const st = effectiveStatus(s, today);
    const cur = currentPhase(s, today);
    const methodName = methodById.get(cur.methodId ?? '');
    const md = manualDue(s, today);
    if (md && md.date <= endDay) {
      const p = priceAt(cur, md.date);
      out.push({
        sub: s,
        date: md.date,
        days: diffDays(today, md.date),
        amount: money(p, cur.currency),
        conv: cur.currency !== base ? `≈ ${money(convert(p, cur.currency, base, resolved.fx), base)}` : undefined,
        tag: s.planToDrop ? L('放生', 'Drop') : L('手动续订', 'Manual'),
        manual: true,
        methodName,
      });
      continue;
    }
    if (st === 'trial' && s.trialEnd && s.trialEnd <= endDay) {
      out.push({
        sub: s,
        date: s.trialEnd,
        days: diffDays(today, s.trialEnd),
        amount: money(s.price, s.currency),
        tag: L('试用到期', 'Trial'),
        manual: false,
        methodName,
      });
      continue;
    }
    if (s.end && st === 'ending' && s.end <= endDay) {
      out.push({
        sub: s,
        date: s.end,
        days: diffDays(today, s.end),
        amount: cnDate(s.end),
        tag: s.planToDrop ? L('放生到期', 'Drop') : L('到期不续', 'Ending'),
        manual: false,
        methodName,
      });
      continue;
    }
    if (!isManual(cur) && (st === 'active' || st === 'ending' || (isPostpaid(cur) && ['ended', 'terminated', 'paused'].includes(st)))) {
      const n = nextCharge(s, today);
      if (n && n <= endDay) {
        const p = priceAt(cur, n);
        out.push({
          sub: s,
          date: n,
          days: diffDays(today, n),
          amount: money(p, cur.currency),
          conv: cur.currency !== base ? `≈ ${money(convert(p, cur.currency, base, resolved.fx), base)}` : undefined,
          tag: s.planToDrop ? L('放生', 'Drop') : '',
          manual: false,
          methodName,
        });
      }
    }
  }
  return out.sort((a, b) => a.days - b.days || a.sub.name.localeCompare(b.sub.name));
}

async function renderUpcoming(
  env: Env,
  state: AppState,
  today: string,
  daysAhead: number,
  page: number,
): Promise<{ text: string; keyboard: InlineButton[][] }> {
  const days = Math.min(365, Math.max(1, daysAhead));
  const items = collectUpcoming(state, today, days);
  const title = L(`未来 ${days} 天即将扣款`, `Upcoming (${days}d)`);
  if (items.length === 0) {
    return {
      text: `📅 <b>${esc(title)}</b>\n\n${L('这段时间没有即将扣款或到期的订阅。', 'Nothing due in this period.')}`,
      keyboard: [
        [
          { text: days === 7 ? '• 7天 •' : '7天', callback_data: 'm:up:7:0' },
          { text: days === 30 ? '• 30天 •' : '30天', callback_data: 'm:up:30:0' },
          { text: days === 90 ? '• 90天 •' : '90天', callback_data: 'm:up:90:0' },
        ],
      ],
    };
  }
  const totalPages = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
  const safePage = Math.min(Math.max(0, page), totalPages - 1);
  const slice = items.slice(safePage * PAGE_SIZE, (safePage + 1) * PAGE_SIZE);
  const startNo = safePage * PAGE_SIZE + 1;

  const blocks: string[] = [
    `📅 <b>${esc(title)}</b>　${L(`共 ${items.length} 项 · 第 ${safePage + 1}/${totalPages} 页`, `${items.length} items · ${safePage + 1}/${totalPages}`)}`,
  ];
  const buttons: InlineButton[] = [];
  for (let i = 0; i < slice.length; i++) {
    const item = slice[i]!;
    const no = startNo + i;
    const tagChip = item.tag ? `　<code>${esc(item.tag)}</code>` : '';
    const amountLine = `💰 <b>${esc(item.amount)}</b>${item.conv ? `（${esc(item.conv)}）` : ''}`;
    const dateLine = `${urgencyDot(item.days)} ${esc(cnDate(item.date))}（<b>${esc(dueCountdown(item.days))}</b>）${item.methodName ? `　·　${esc(item.methodName)}` : ''}`;
    blocks.push([`<b>${no}. ${esc(item.sub.name)}</b>${tagChip}`, amountLine, dateLine].join('\n'));
    buttons.push({
      text: truncate(`${no}. ${item.sub.name}`, 24),
      callback_data: await encodeCallback(env, `s:v:${item.sub.id}`),
    });
  }

  const keyboard: InlineButton[][] = [];
  for (let i = 0; i < buttons.length; i += 2) keyboard.push(buttons.slice(i, i + 2));

  const nav: InlineButton[] = [];
  if (safePage > 0) nav.push({ text: `⬅️ ${L('上一页', 'Prev')}`, callback_data: `m:up:${days}:${safePage - 1}` });
  if (safePage + 1 < totalPages) nav.push({ text: `➡️ ${L('下一页', 'Next')}`, callback_data: `m:up:${days}:${safePage + 1}` });
  if (nav.length) keyboard.push(nav);

  keyboard.push([
    { text: days === 7 ? `• ${L('7天', '7d')} •` : L('7天', '7d'), callback_data: 'm:up:7:0' },
    { text: days === 30 ? `• ${L('30天', '30d')} •` : L('30天', '30d'), callback_data: 'm:up:30:0' },
    { text: days === 90 ? `• ${L('90天', '90d')} •` : L('90天', '90d'), callback_data: 'm:up:90:0' },
  ]);
  return { text: blocks.join('\n\n'), keyboard };
}

type ListFilterCode = 'all' | 'act' | 'tri' | 'pau' | 'end' | 'man' | 'drp';

function parseListFilter(raw: string): ListFilterCode {
  const k = raw.trim().toLowerCase();
  if (k === 'all' || k === '全部') return 'all';
  if (k === 'trial' || k === 'tri' || k === '试用') return 'tri';
  if (k === 'paused' || k === 'pau' || k === '暂停') return 'pau';
  if (k === 'ended' || k === 'end' || k === 'cancelled' || k === '已结束') return 'end';
  if (k === 'manual' || k === 'man' || k === '手动') return 'man';
  if (k === 'drop' || k === 'drp' || k === '放生') return 'drp';
  return 'act';
}

function filterSubs(state: AppState, today: string, filter: ListFilterCode): { title: string; items: Subscription[] } {
  const resolved = resolveState(state);
  const all = resolved.subscriptions;
  const filtered = all.filter((s) => {
    const st = effectiveStatus(s, today);
    const cur = currentPhase(s, today);
    switch (filter) {
      case 'all':
        return true;
      case 'act':
        return st === 'active' || st === 'trial' || st === 'ending';
      case 'tri':
        return st === 'trial';
      case 'pau':
        return st === 'paused';
      case 'end':
        return st === 'ended' || st === 'terminated';
      case 'man':
        return isManual(cur) && (st === 'active' || st === 'ending');
      case 'drp':
        return !!s.planToDrop && (st === 'active' || st === 'ending' || st === 'trial');
    }
  });
  const titles: Record<ListFilterCode, string> = {
    all: L('全部订阅', 'All Subscriptions'),
    act: L('在用订阅', 'Active Subscriptions'),
    tri: L('试用中订阅', 'Trials'),
    pau: L('已暂停订阅', 'Paused Subscriptions'),
    end: L('已结束订阅', 'Ended Subscriptions'),
    man: L('手动续订订阅', 'Manual Renewals'),
    drp: L('计划放生订阅', 'Planned to Drop'),
  };
  const sorted = [...filtered].sort((a, b) => {
    const na = manualDue(a, today)?.date ?? nextCharge(a, today) ?? '9999-12-31';
    const nb = manualDue(b, today)?.date ?? nextCharge(b, today) ?? '9999-12-31';
    return na.localeCompare(nb) || a.name.localeCompare(b.name);
  });
  return { title: titles[filter], items: sorted };
}

async function renderSubList(
  env: Env,
  state: AppState,
  today: string,
  title: string,
  items: Subscription[],
  page: number,
  navPrefix: (p: number) => Promise<string>,
  extraRows: InlineButton[][] = [],
): Promise<{ text: string; keyboard: InlineButton[][] }> {
  if (items.length === 0) {
    return {
      text: `📋 <b>${esc(title)}</b>\n\n${L('没有匹配的订阅。', 'No matching subscriptions.')}`,
      keyboard: extraRows,
    };
  }
  const resolved = resolveState(state);
  const base = resolved.settings.baseCurrency;
  const totalPages = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
  const safePage = Math.min(Math.max(0, page), totalPages - 1);
  const slice = items.slice(safePage * PAGE_SIZE, (safePage + 1) * PAGE_SIZE);
  const startNo = safePage * PAGE_SIZE + 1;
  const methodById = new Map(resolved.methods.map((m) => [m.id, m]));

  const blocks: string[] = [
    `📋 <b>${esc(title)}</b>　${L(`共 ${items.length} 项 · 第 ${safePage + 1}/${totalPages} 页`, `${items.length} items · ${safePage + 1}/${totalPages}`)}`,
  ];
  const buttons: InlineButton[] = [];
  for (let i = 0; i < slice.length; i++) {
    const s = slice[i]!;
    const no = startNo + i;
    const st = effectiveStatus(s, today);
    const cur = currentPhase(s, today);
    const price = currentPrice(s, today);
    const conv = cur.currency !== base ? `（≈ ${money(convert(price, cur.currency, base, resolved.fx), base)}）` : '';
    const next = manualDue(s, today)?.date ?? nextCharge(s, today);
    const method = methodById.get(cur.methodId ?? '');

    const chips: string[] = [];
    if (st === 'trial') chips.push(L('试用', 'Trial'));
    else if (st === 'paused') chips.push(L('暂停', 'Paused'));
    else if (st === 'ending') chips.push(L('到期不续', 'Ending'));
    else if (st === 'ended' || st === 'terminated') chips.push(L('已结束', 'Ended'));
    else if (st === 'lifetime') chips.push(L('买断', 'Lifetime'));
    if (isManual(cur)) chips.push(L('手动', 'Manual'));
    if (s.planToDrop) chips.push(L('放生', 'Drop'));
    if (s.share) chips.push(L('合租', 'Shared'));
    const chipHtml = chips.length ? `　${chips.map((c) => `<code>${esc(c)}</code>`).join(' ')}` : '';

    const itemLines = [`<b>${no}. ${esc(s.name)}</b>${chipHtml}`];
    const pricePart = `💰 <b>${esc(money(price, cur.currency))}</b> / ${esc(cycleLabel(cur.cycle))}${esc(conv)}`;
    if (next) {
      const d = diffDays(today, next);
      itemLines.push(`${pricePart}\n📅 ${esc(cnDate(next))}（${esc(dueCountdown(d))}）`);
    } else {
      itemLines.push(pricePart);
    }
    const meta = [method?.name, s.category].filter(Boolean).join(' · ');
    if (meta) itemLines.push(`💳 ${esc(meta)}`);
    blocks.push(itemLines.join('\n'));

    buttons.push({
      text: truncate(`${no}. ${s.name}`, 24),
      callback_data: await encodeCallback(env, `s:v:${s.id}`),
    });
  }

  const keyboard: InlineButton[][] = [];
  for (let i = 0; i < buttons.length; i += 2) keyboard.push(buttons.slice(i, i + 2));

  const nav: InlineButton[] = [];
  if (safePage > 0) nav.push({ text: `⬅️ ${L('上一页', 'Prev')}`, callback_data: await navPrefix(safePage - 1) });
  if (safePage + 1 < totalPages) nav.push({ text: `➡️ ${L('下一页', 'Next')}`, callback_data: await navPrefix(safePage + 1) });
  if (nav.length) keyboard.push(nav);
  keyboard.push(...extraRows);
  return { text: blocks.join('\n\n'), keyboard };
}

async function renderSubDetail(
  env: Env,
  state: AppState,
  today: string,
  subId: string,
  siteUrl: string | undefined,
  header?: string,
  mode: 'default' | 'stop' | 'confirm_renew' | 'confirm_pay' = 'default',
): Promise<{ text: string; keyboard: InlineButton[][] } | null> {
  const resolved = resolveState(state);
  const s = resolved.subscriptions.find((x) => x.id === subId);
  if (!s) return null;
  const st = effectiveStatus(s, today);
  const cur = currentPhase(s, today);
  const base = resolved.settings.baseCurrency;
  const price = currentPrice(s, today);
  const conv = cur.currency !== base ? `（≈ ${money(convert(price, cur.currency, base, resolved.fx), base)}）` : '';
  const method = resolved.methods.find((m) => m.id === cur.methodId);
  const md = manualDue(s, today);
  const next = md?.date ?? nextCharge(s, today);

  const sections: string[] = [];
  if (header) sections.push(`<b>${esc(header)}</b>`);
  sections.push(`<b>${esc(s.name)}</b>　${statusBadge(st)}`);

  const infoLines: string[] = [`💰 ${L('费用', 'Price')}　<b>${esc(money(price, cur.currency))}</b> / ${esc(cycleLabel(cur.cycle))}${esc(conv)}`];
  if (next) {
    const d = diffDays(today, next);
    infoLines.push(`📅 ${L(md ? '当前到期' : '下次扣款', md ? 'Due' : 'Next')}　<b>${esc(cnDate(next, true))}</b>（${esc(dueCountdown(d))}）`);
  }
  if (s.end) infoLines.push(`⏹ ${L('最后服务日', 'Ends on')}　<code>${s.end}</code>`);
  if (s.trialEnd && st === 'trial') infoLines.push(`🧪 ${L('试用结束', 'Trial ends')}　<code>${s.trialEnd}</code>`);
  if (method) infoLines.push(`💳 ${L('支付方式', 'Payment')}　${esc(method.name)}`);
  if (s.category) infoLines.push(`📂 ${L('分类', 'Category')}　${esc(s.category)}`);
  if (cur.region || s.datacenter) infoLines.push(`🌍 ${L('地区/节点', 'Region')}　${esc([cur.region, s.datacenter].filter(Boolean).join(' · '))}`);

  const flags: string[] = [];
  if (isManual(cur)) flags.push(L('手动续订', 'Manual renewal'));
  if (isPostpaid(cur)) flags.push(L('后付费', 'Postpaid'));
  if (s.planToDrop) flags.push(L('计划到期放生', 'Plan to drop'));
  if (s.share)
    flags.push(s.share.role === 'owner' ? L(`合租主理（${s.share.seats} 座）`, `Carpool owner (${s.share.seats} seats)`) : L('合租成员', 'Carpool member'));
  if (s.proxy) flags.push(L(`代付：${s.proxy.forName}`, `Proxy: ${s.proxy.forName}`));
  if (flags.length) infoLines.push(`🏷 ${L('属性', 'Tags')}　${flags.map((f) => `<code>${esc(f)}</code>`).join(' ')}`);

  sections.push(quoteBlock(infoLines));
  if (s.notes?.trim()) {
    sections.push(quoteBlock([`<b>📝 ${L('备注', 'Notes')}</b>`, esc(truncate(s.notes.trim(), 260))]));
  }
  sections.push(`ID：<code>${esc(s.id)}</code>`);

  const keyboard: InlineButton[][] = [];
  if (mode === 'confirm_renew') {
    sections.push(
      `⚠️ ${L(`确认以今天 (${today}) 为付款日，为「${s.name}」手动续费 1 期？`, `Confirm manual renewal (+1 period) for "${s.name}" on ${today}?`)}`,
    );
    keyboard.push([
      { text: `✅ ${L('确认续费', 'Confirm Renew')}`, callback_data: await encodeCallback(env, `s:rnc:${s.id}`) },
      { text: `↩️ ${L('取消', 'Cancel')}`, callback_data: await encodeCallback(env, `s:v:${s.id}`) },
    ]);
    return { text: sections.join('\n\n'), keyboard };
  }
  if (mode === 'confirm_pay') {
    sections.push(
      `⚠️ ${L(`确认记录今天 (${today}) 付款 ${money(price, cur.currency)} 到「${s.name}」？`, `Confirm recording payment of ${money(price, cur.currency)} on ${today} for "${s.name}"?`)}`,
    );
    keyboard.push([
      { text: `✅ ${L('确认记账', 'Confirm Payment')}`, callback_data: await encodeCallback(env, `s:pyc:${s.id}`) },
      { text: `↩️ ${L('取消', 'Cancel')}`, callback_data: await encodeCallback(env, `s:v:${s.id}`) },
    ]);
    return { text: sections.join('\n\n'), keyboard };
  }
  if (mode === 'stop') {
    sections.push(`⚠️ ${L('请选择停用方式：', 'Choose how to stop this subscription:')}`);
    keyboard.push([
      { text: `📅 ${L('到期不续', 'Cancel at period end')}`, callback_data: await encodeCallback(env, `s:ste:${s.id}`) },
      { text: `⚡ ${L('今天立即停用', 'Stop immediately')}`, callback_data: await encodeCallback(env, `s:sti:${s.id}`) },
    ]);
    keyboard.push([{ text: `↩️ ${L('返回', 'Back')}`, callback_data: await encodeCallback(env, `s:v:${s.id}`) }]);
    return { text: sections.join('\n\n'), keyboard };
  }

  const isLive = st === 'active' || st === 'trial' || st === 'ending';
  const row1: InlineButton[] = [];
  if (isLive && isManual(cur)) {
    row1.push({ text: `🔄 ${L('续费一期', 'Renew +1')}`, callback_data: await encodeCallback(env, `s:rn:${s.id}`) });
  } else if (isLive && cur.cycle.unit !== 'lifetime') {
    row1.push({ text: `💳 ${L('记一笔付款', 'Record Payment')}`, callback_data: await encodeCallback(env, `s:py:${s.id}`) });
  }
  if (st === 'active' || st === 'trial') {
    row1.push({ text: `⏸ ${L('暂停', 'Pause')}`, callback_data: await encodeCallback(env, `s:ps:${s.id}`) });
  } else if (st === 'paused' || st === 'ending' || st === 'ended') {
    row1.push({ text: `▶️ ${L('恢复在用', 'Reactivate')}`, callback_data: await encodeCallback(env, `s:ps:${s.id}`) });
  }
  if (row1.length) keyboard.push(row1);

  const row2: InlineButton[] = [];
  if (isLive) {
    row2.push({
      text: s.planToDrop ? `🏷 ${L('取消放生', 'Unmark Drop')}` : `🏷 ${L('标记放生', 'Plan to Drop')}`,
      callback_data: await encodeCallback(env, `s:dr:${s.id}`),
    });
    if (st !== 'ending') {
      row2.push({ text: `🛑 ${L('停用/取消', 'Stop')}`, callback_data: await encodeCallback(env, `s:st:${s.id}`) });
    }
  }
  if (row2.length) keyboard.push(row2);

  const footer: InlineButton[] = [];
  if (s.share?.role === 'owner' || s.proxy) {
    footer.push({ text: `👥 ${L('查看收款', 'Receivables')}`, callback_data: await encodeCallback(env, `s:cp:${s.id}`) });
  }
  const webUrl = webAppUrl(siteUrl, '/list');
  if (webUrl) footer.push({ text: `🌐 ${L('打开网页', 'Web')}`, url: webUrl });
  if (footer.length) keyboard.push(footer);

  return { text: sections.join('\n\n'), keyboard };
}

async function renderWallets(env: Env, state: AppState, today: string): Promise<{ text: string; keyboard: InlineButton[][] }> {
  const resolved = resolveState(state);
  if (resolved.methods.length === 0) {
    return { text: `💳 <b>${L('钱包', 'Wallets')}</b>\n\n${L('尚未添加支付方式。', 'No payment methods yet.')}`, keyboard: [] };
  }
  const blocks: string[] = [`💳 <b>${L('钱包与余额续航', 'Wallets & Runway')}</b>`];
  const buttons: InlineButton[] = [];
  for (let i = 0; i < resolved.methods.length; i++) {
    const m = resolved.methods[i]!;
    const r = runwayFor(m, resolved, today);
    const bal = m.balance != null ? money(r ? r.current : m.balance, m.currency) : '';
    const linked = resolved.subscriptions.filter((s) => s.methodId === m.id && ['active', 'trial', 'ending'].includes(effectiveStatus(s, today))).length;
    const itemLines = [`<b>${i + 1}. ${esc(m.name)}</b>　<code>${esc(m.currency)}</code>`];
    if (bal) itemLines.push(`💰 ${L('当前余额', 'Balance')}　<b>${esc(bal)}</b>`);
    const hints: string[] = [];
    if (linked > 0) hints.push(L(`${linked} 项在用`, `${linked} active`));
    if (r?.shortfall) {
      const d = diffDays(today, r.shortfall.date);
      hints.push(`⚠️ ${L(`${relDays(d)}余额不足（${r.shortfall.sub.name}）`, `shortfall ${relDays(d)} (${r.shortfall.sub.name})`)}`);
    } else if (m.balance != null) {
      hints.push(`✅ ${L('续航充足', 'Runway OK')}`);
    }
    if (r?.expiring && r.expiring.date >= today) {
      hints.push(`⏳ ${L(`${cnDate(r.expiring.date)} 作废 ${money(r.expiring.amount, m.currency)}`, `expires ${cnDate(r.expiring.date)}`)}`);
    }
    if (hints.length) itemLines.push(esc(hints.join(' · ')));
    blocks.push(itemLines.join('\n'));
    if (m.balance != null || linked > 0) {
      buttons.push({ text: truncate(`${i + 1}. ${m.name}`, 24), callback_data: await encodeCallback(env, `w:v:${m.id}`) });
    }
  }
  blocks.push(
    quoteBlock([
      `<b>${L('快捷命令', 'Quick Commands')}</b>`,
      L('<code>/topup 钱包名 金额 [备注]</code>　充值', '<code>/topup wallet amount [note]</code>'),
      L('<code>/balance 钱包名 新余额</code>　校准', '<code>/balance wallet amount</code>'),
    ]),
  );
  const keyboard: InlineButton[][] = [];
  for (let i = 0; i < Math.min(buttons.length, 8); i += 2) keyboard.push(buttons.slice(i, i + 2));
  return { text: blocks.join('\n\n'), keyboard };
}

function renderWalletDetail(
  state: AppState,
  today: string,
  methodId: string,
  siteUrl: string | undefined,
): { text: string; keyboard: InlineButton[][] } | null {
  const resolved = resolveState(state);
  const m = resolved.methods.find((x) => x.id === methodId);
  if (!m) return null;
  const r = runwayFor(m, resolved, today);
  const linked = resolved.subscriptions.filter(
    (s) => currentPhase(s, today).methodId === m.id && ['active', 'trial', 'ending'].includes(effectiveStatus(s, today)),
  );
  const sections: string[] = [`💳 <b>${esc(m.name)}</b>　<code>${esc(m.currency)}</code>`];
  if (m.balance != null) {
    const balLines = [`${L('当前预估余额', 'Estimated')}　<b>${esc(money(r ? r.current : m.balance, m.currency))}</b>`];
    if (m.balanceAsOf) balLines.push(`${L('校准记录', 'Calibrated')}　${esc(money(m.balance, m.currency))}（<code>${m.balanceAsOf}</code>）`);
    if (m.balanceExpires) balLines.push(`${L('余额到期', 'Expires')}　<code>${m.balanceExpires}</code>`);
    if (r?.shortfall) {
      balLines.push(
        `⚠️ ${L('缺口预警', 'Shortfall')}　${esc(cnDate(r.shortfall.date))} · ${esc(r.shortfall.sub.name)}（<b>${esc(money(r.shortfall.amount, r.shortfall.currency))}</b>）`,
      );
    }
    sections.push(quoteBlock(balLines));
  }
  if (linked.length > 0) {
    sections.push(
      quoteBlock([
        `<b>${L(`关联在用订阅（${linked.length}）`, `Linked Active (${linked.length})`)}</b>`,
        ...linked.slice(0, 8).map((s) => {
          const cur = currentPhase(s, today);
          return `${esc(s.name)}　<b>${esc(money(currentPrice(s, today), cur.currency))}</b> / ${esc(cycleLabel(cur.cycle))}`;
        }),
      ]),
    );
  }
  sections.push(
    quoteBlock([
      L(`充值：<code>/topup ${esc(m.name)} 100</code>`, `Top-up: <code>/topup ${esc(m.name)} 100</code>`),
      L(`校准：<code>/balance ${esc(m.name)} 50</code>`, `Balance: <code>/balance ${esc(m.name)} 50</code>`),
    ]),
  );
  const keyboard: InlineButton[][] = [[{ text: `↩️ ${L('全部钱包', 'All Wallets')}`, callback_data: 'm:wl' }]];
  const webUrl = webAppUrl(siteUrl, '/wallet');
  if (webUrl) keyboard[0]!.push({ text: `🌐 ${L('打开钱包', 'Open Wallet')}`, url: webUrl });
  return { text: sections.join('\n\n'), keyboard };
}

async function renderCarpool(
  env: Env,
  state: AppState,
  today: string,
  page: number,
  onlySubId?: string,
): Promise<{ text: string; keyboard: InlineButton[][] }> {
  const items = collectPendingReceivables(state, today, onlySubId);
  const subName = onlySubId ? state.subscriptions.find((s) => s.id === onlySubId)?.name : undefined;
  const title = subName ? L(`合租待收 · ${subName}`, `Receivables · ${subName}`) : L('合租待收款项', 'Carpool Receivables');
  if (items.length === 0) {
    return {
      text: `👥 <b>${esc(title)}</b>\n\n${L('近期没有待收款项 🎉', 'No pending receivables 🎉')}`,
      keyboard: onlySubId ? [[{ text: `↩️ ${L('返回订阅', 'Back')}`, callback_data: await encodeCallback(env, `s:v:${onlySubId}`) }]] : [],
    };
  }
  const totalPages = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
  const safePage = Math.min(Math.max(0, page), totalPages - 1);
  const slice = items.slice(safePage * PAGE_SIZE, (safePage + 1) * PAGE_SIZE);

  const blocks = [`👥 <b>${esc(title)}</b>　${L(`共 ${items.length} 项`, `${items.length} items`)}`];
  const keyboard: InlineButton[][] = [];
  for (let i = 0; i < slice.length; i++) {
    const item = slice[i]!;
    const status =
      item.days < 0
        ? L(`🔴 逾期 ${-item.days} 天`, `🔴 ${-item.days}d overdue`)
        : item.days === 0
          ? L('🟡 今日到期', '🟡 Due today')
          : L(`🟢 ${relDays(item.days)}到期`, `🟢 Due ${relDays(item.days)}`);
    const lines = [
      `<b>${safePage * PAGE_SIZE + i + 1}. ${esc(item.who)}</b>　·　${esc(item.sub.name)}`,
      `💰 <b>${esc(item.amount)}</b>（${esc(item.billText)}）`,
      `${status}（${esc(cnDate(item.dueDate))}）${item.contact ? `　·　${esc(item.contact)}` : ''}`,
    ];
    blocks.push(lines.join('\n'));
    keyboard.push([
      {
        text: truncate(`💰 ${L('收款', 'Paid')} ${item.who}`, 24),
        callback_data: await encodeCallback(env, `c:p:${item.sub.id}:${item.memberId}`),
      },
      {
        text: truncate(`🎁 ${L('免收', 'Waive')} ${item.who}`, 20),
        callback_data: await encodeCallback(env, `c:w:${item.sub.id}:${item.memberId}`),
      },
    ]);
  }
  if (!onlySubId) {
    const nav: InlineButton[] = [];
    if (safePage > 0) nav.push({ text: `⬅️ ${L('上一页', 'Prev')}`, callback_data: `m:cp:${safePage - 1}` });
    if (safePage + 1 < totalPages) nav.push({ text: `➡️ ${L('下一页', 'Next')}`, callback_data: `m:cp:${safePage + 1}` });
    if (nav.length) keyboard.push(nav);
  } else {
    keyboard.push([{ text: `↩️ ${L('返回订阅', 'Back')}`, callback_data: await encodeCallback(env, `s:v:${onlySubId}`) }]);
  }
  return { text: blocks.join('\n\n'), keyboard };
}

function renderMonth(state: AppState, today: string, ym: string, siteUrl: string | undefined): { text: string; keyboard: InlineButton[][] } {
  const resolved = resolveState(state);
  const base = resolved.settings.baseCurrency;
  const rep = monthReportOut(resolved, ym, today);
  const cur = rep.months.find((m) => m.month === ym);
  const from = `${ym}-01`;
  const end = addMonths(from, 1);
  const charges = resolved.subscriptions
    .filter((s) => !s.proxy)
    .flatMap((s) => chargesBetween(s, from, end, today).filter((c) => c.date < end && !c.kind))
    .sort((a, b) => a.date.localeCompare(b.date));

  const label = monthLabel(ym, { long: true });
  const summaryLines =
    cur && cur.total != null
      ? [
          `${L('净支出合计', 'Net Total')}　<b>${esc(money(cur.total, base))}</b>`,
          `${L('已付', 'Paid')}　<b>${esc(money(cur.paid ?? 0, base))}</b>　｜　${L('待付', 'Pending')}　<b>${esc(money(cur.pending ?? 0, base))}</b>`,
          `${L('扣款笔数', 'Charges')}　<b>${charges.length}</b> ${L('笔', '')}`.trim(),
        ]
      : [
          `${L('已知合计', 'Known Total')}　<b>${esc(money(rep.known_total, base))}</b>${rep.incomplete ? `（${L('部分币种缺汇率', 'missing FX')}）` : ''}`,
          `${L('扣款笔数', 'Charges')}　<b>${charges.length}</b> ${L('笔', '')}`.trim(),
        ];

  const sections: string[] = [`🧾 <b>${esc(label)} ${L('账单', 'Bill')}</b>`, quoteBlock(summaryLines)];

  if (charges.length > 0) {
    const rows = charges.slice(0, 15).map((c) => {
      const amt = money(c.amount, c.currency);
      const conv = c.currency !== base ? `（≈ ${money(convert(c.amount, c.currency, base, resolved.fx), base)}）` : '';
      return `<code>${c.date.slice(5)}</code>　<b>${esc(c.sub.name)}</b>　<b>${esc(amt)}</b>${esc(conv)}`;
    });
    if (charges.length > 15) rows.push(L(`…其余 ${charges.length - 15} 笔请在网页查看`, `…${charges.length - 15} more on web`));
    sections.push(rows.join('\n'));
  }

  const prevYm = addMonths(from, -1).slice(0, 7);
  const nextYm = addMonths(from, 1).slice(0, 7);
  const keyboard: InlineButton[][] = [
    [
      { text: `⬅️ ${prevYm}`, callback_data: `m:mo:${prevYm}` },
      { text: `${nextYm} ➡️`, callback_data: `m:mo:${nextYm}` },
    ],
  ];
  const webUrl = webAppUrl(siteUrl, '/calendar');
  if (webUrl) keyboard.push([{ text: `🌐 ${L('打开日历', 'Open Calendar')}`, url: webUrl }]);
  return { text: sections.join('\n\n'), keyboard };
}

function renderFx(state: AppState, refreshed?: boolean): { text: string; keyboard: InlineButton[][] } {
  const base = state.settings.baseCurrency;
  const fx = state.fx;
  const used = new Set<string>([base, 'USD', 'CNY', 'EUR', 'GBP', 'JPY', 'HKD']);
  for (const s of state.subscriptions) used.add(s.currency);
  const list = [...used].filter((c) => c !== base && Number.isFinite(fx.rates[c])).slice(0, 12);
  const sections = [
    `💱 <b>${L('汇率信息', 'Exchange Rates')}</b>${refreshed ? `　✅ ${L('已刷新', 'Refreshed')}` : ''}`,
    `${L('更新时间', 'Updated')}：<code>${esc(formatUpdatedAt(fx.fetchedAt))}</code>`,
    quoteBlock(
      list.map((c) => {
        const rate = convert(1, c, base, fx);
        return `<code>1 ${esc(c)}</code>　≈　<b>${esc(money(rate, base))}</b>`;
      }),
    ),
  ];
  return {
    text: sections.join('\n\n'),
    keyboard: [[{ text: `🔄 ${L('立即刷新汇率', 'Refresh FX')}`, callback_data: 'm:fxr' }]],
  };
}

/* ----------------------------------------------------------- AI integration -- */

function formatProposalSummary(p: AssistantProposal, index: number): string {
  const title = toolTitle(p.tool);
  const preview = (p.preview ?? {}) as Record<string, unknown>;
  const details: string[] = [];
  const sub = (preview.subscription ?? preview.after ?? {}) as Record<string, unknown>;
  const name =
    (typeof sub.name === 'string' && sub.name) ||
    (typeof preview.name === 'string' && preview.name) ||
    (typeof p.args.name === 'string' && p.args.name) ||
    (typeof p.args.subscription === 'string' && p.args.subscription) ||
    '';
  if (name) details.push(name);
  const price =
    typeof sub.price === 'number' ? sub.price : typeof p.args.price === 'number' ? p.args.price : typeof p.args.amount === 'number' ? p.args.amount : undefined;
  const currency = (typeof sub.currency === 'string' && sub.currency) || (typeof p.args.currency === 'string' && p.args.currency) || '';
  if (price !== undefined && currency) details.push(money(price, currency));
  else if (price !== undefined) details.push(String(price));
  if (typeof p.args.action === 'string') details.push(p.args.action);
  if (typeof p.args.at === 'string') details.push(p.args.at);
  else if (typeof p.args.date === 'string') details.push(p.args.date);
  return `${index + 1}. <b>${esc(title)}</b>${details.length ? ` — <code>${esc(details.join(' · '))}</code>` : ''}`;
}

async function loadTgHistory(env: Env, chatId: number): Promise<ApiMessage[]> {
  const row = await env.DB.prepare('SELECT data FROM chats WHERE id = ?1').bind(`tg:${chatId}`).first<{ data: string }>();
  if (!row) return [];
  try {
    const parsed = JSON.parse(row.data) as TelegramChatRecord;
    return Array.isArray(parsed.history) ? parsed.history : [];
  } catch {
    return [];
  }
}

async function saveTgHistory(env: Env, chatId: number, history: ApiMessage[]): Promise<void> {
  const trimmed = dropOldImages(history, 0).slice(-MAX_HISTORY_MESSAGES);
  const data = JSON.stringify({ createdAt: new Date().toISOString(), history: trimmed } satisfies TelegramChatRecord);
  await env.DB.prepare(
    "INSERT INTO chats (id, data, updated_at) VALUES (?1, ?2, datetime('now')) ON CONFLICT(id) DO UPDATE SET data = excluded.data, updated_at = excluded.updated_at",
  )
    .bind(`tg:${chatId}`, data)
    .run();
}

async function clearTgHistory(env: Env, chatId: number): Promise<void> {
  await env.DB.prepare('DELETE FROM chats WHERE id = ?1').bind(`tg:${chatId}`).run();
}

async function downloadTelegramPhoto(token: string, photos: readonly TelegramPhotoSize[]): Promise<string | null> {
  if (!photos.length) return null;
  const sorted = [...photos].sort((a, b) => (b.file_size ?? b.width * b.height) - (a.file_size ?? a.width * a.height));
  const picked = sorted.find((p) => !p.file_size || p.file_size <= MAX_PHOTO_BYTES) ?? sorted[sorted.length - 1]!;
  const metaRes = await callTelegram(token, 'getFile', { file_id: picked.file_id });
  const filePath = (metaRes.result as { file_path?: string } | undefined)?.file_path;
  if (!metaRes.ok || !filePath) return null;
  const fileRes = await egressFirstParty(`${TELEGRAM_API_BASE}/file/bot${token}/${filePath}`, { method: 'GET' }, 15_000);
  if (!fileRes.ok) return null;
  const buf = new Uint8Array(await fileRes.arrayBuffer());
  if (buf.byteLength === 0 || buf.byteLength > MAX_PHOTO_BYTES) return null;
  let binary = '';
  const chunk = 0x8000;
  for (let i = 0; i < buf.length; i += chunk) {
    binary += String.fromCharCode(...buf.subarray(i, i + chunk));
  }
  const lower = filePath.toLowerCase();
  const mime = lower.endsWith('.png') ? 'image/png' : lower.endsWith('.webp') ? 'image/webp' : 'image/jpeg';
  return `data:${mime};base64,${btoa(binary)}`;
}

async function handleAiMessage(env: Env, token: string, message: TelegramMessage, text: string, hasPhoto: boolean, ctx?: ExecutionContext): Promise<void> {
  const chatId = message.chat.id;
  const cfg = await getConfig(env);
  if (!cfg || !isConfigured(cfg)) {
    await sendMessage(
      token,
      chatId,
      L(
        '尚未在 SubPulse 网页端配置 AI 助手。\n\n你仍可使用全部快捷命令：<code>/overview</code>、<code>/upcoming</code>、<code>/list</code>、<code>/find</code>、<code>/wallet</code>、<code>/carpool</code>，发送 <code>/help</code> 查看完整列表。',
        'AI assistant is not configured in SubPulse yet.\n\nYou can still use all built-in commands: <code>/overview</code>, <code>/upcoming</code>, <code>/list</code>, <code>/find</code>, <code>/wallet</code>, <code>/carpool</code>, or <code>/help</code>.',
      ),
      undefined,
      message.message_id,
    );
    return;
  }

  await sendTyping(token, chatId);
  const placeholderId = await sendMessage(
    token,
    chatId,
    hasPhoto ? `⏳ ${L('正在识别图片并分析…', 'Analyzing image…')}` : `⏳ ${L('正在思考…', 'Thinking…')}`,
    undefined,
    message.message_id,
  );

  const work = (async () => {
    try {
      const settings = await getSettings(env);
      applyLocale(settingsLocale(settings));
      const images: string[] = [];
      if (hasPhoto && message.photo) {
        const dataUrl = await downloadTelegramPhoto(token, message.photo);
        if (!dataUrl) {
          const msg = L('❌ 无法下载这张图片（可能超过 4MB 或已失效），请重试。', '❌ Could not download image (may exceed 4 MB).');
          if (placeholderId) await editMessage(token, chatId, placeholderId, msg);
          else await sendMessage(token, chatId, msg);
          return;
        }
        images.push(dataUrl);
      }
      const prompt =
        text.trim() ||
        (hasPhoto ? L('请识别这张图片里的订阅或账单信息，并整理草稿。', 'Extract subscription or billing information from this image and draft it.') : '');
      const history = await loadTgHistory(env, chatId);
      const ctrl = new AbortController();
      const result = await runAssistantTurn(env, { history, text: prompt, images, sessionId: `tg-${chatId}` }, ctrl.signal);

      if (result.error) {
        const errHtml = `❌ ${esc(result.error.message)}`;
        if (placeholderId) await editMessage(token, chatId, placeholderId, errHtml);
        else await sendMessage(token, chatId, errHtml);
        return;
      }

      if (result.messages.length > 0) {
        await saveTgHistory(env, chatId, [...history, ...result.messages]);
      }

      const parts: string[] = [];
      if (result.reply) parts.push(markdownToTelegramHtml(result.reply));

      let keyboard: InlineButton[][] | undefined;
      if (result.proposals.length > 0) {
        await pruneExpiredTokens(env, DRAFT_PREFIX);
        const draftId = randomToken(8);
        const draftBlock = quoteBlock([
          `<b>📝 ${L(`待确认操作（${result.proposals.length} 项）`, `Draft Actions (${result.proposals.length})`)}</b>`,
          ...result.proposals.map((p, i) => formatProposalSummary(p, i)),
        ]);
        parts.push(
          draftBlock,
          L('⚠️ 尚未写入账本，请点击下方按钮确认或取消（15 分钟内有效）。', '⚠️ Nothing saved yet. Tap Confirm or Cancel within 15 minutes.'),
        );
        const finalHtml = truncate(parts.join('\n\n').trim(), MAX_TEXT_LENGTH);
        const now = Date.now();
        await putKv(env, `${DRAFT_PREFIX}${draftId}`, {
          chatId,
          proposals: result.proposals,
          summaryHtml: finalHtml,
          createdAt: now,
          exp: now + DRAFT_TTL_MS,
        } satisfies PendingDraftBatch);
        keyboard = [
          [
            {
              text:
                result.proposals.length > 1
                  ? `✅ ${L(`全部确认 (${result.proposals.length})`, `Confirm All (${result.proposals.length})`)}`
                  : `✅ ${L('确认执行', 'Confirm')}`,
              callback_data: `d:ok:${draftId}`,
            },
            { text: `❌ ${L('取消', 'Cancel')}`, callback_data: `d:no:${draftId}` },
          ],
        ];
        if (placeholderId) await editMessage(token, chatId, placeholderId, finalHtml, keyboard);
        else await sendMessage(token, chatId, finalHtml, keyboard);
        return;
      }

      const replyHtml = parts.join('\n').trim() || L('已完成。', 'Done.');
      if (placeholderId) await editMessage(token, chatId, placeholderId, replyHtml);
      else await sendMessage(token, chatId, replyHtml);
    } catch (e) {
      console.error('[telegram] ai turn failed:', e);
      const errHtml = `❌ ${esc(e instanceof Error ? e.message : String(e))}`;
      if (placeholderId) await editMessage(token, chatId, placeholderId, errHtml);
      else await sendMessage(token, chatId, errHtml);
    }
  })();

  if (ctx?.waitUntil) ctx.waitUntil(work);
  else await work;
}

/* ----------------------------------------------------------- command router -- */

async function execWrite(env: Env, tool: string, args: Record<string, unknown>, key: string): Promise<Record<string, unknown>> {
  const res = await withWriteGuard(env, () => apply(env, { tool, args, key }));
  notifyLiveNode(env);
  return res;
}

async function handleCommand(env: Env, token: string, message: TelegramMessage, parsed: ParsedCommand, ctx?: ExecutionContext): Promise<void> {
  const chatId = message.chat.id;
  const state = await loadState(env, false);
  const today = todayIn(state.settings.timezone);
  const siteUrl = env.SITE_URL || state.settings.siteUrl;

  switch (parsed.command) {
    case 'start':
    case 'help': {
      const aiCfg = await getConfig(env);
      await sendMessage(token, chatId, renderHelp(chatId, !!(aiCfg && isConfigured(aiCfg))));
      return;
    }
    case 'overview':
    case 'stats': {
      const view = renderOverview(state, today, siteUrl);
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'upcoming':
    case 'due': {
      const n = Number.parseInt(parsed.args, 10);
      const days = Number.isInteger(n) && n > 0 ? n : 30;
      const view = await renderUpcoming(env, state, today, days, 0);
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'list': {
      const filter = parseListFilter(parsed.args);
      const { title, items } = filterSubs(state, today, filter);
      const filterRow: InlineButton[] = [
        { text: filter === 'act' ? `• ${L('在用', 'Active')} •` : L('在用', 'Active'), callback_data: 'm:ls:act:0' },
        { text: filter === 'man' ? `• ${L('手动', 'Manual')} •` : L('手动', 'Manual'), callback_data: 'm:ls:man:0' },
        { text: filter === 'drp' ? `• ${L('放生', 'Drop')} •` : L('放生', 'Drop'), callback_data: 'm:ls:drp:0' },
        { text: filter === 'all' ? `• ${L('全部', 'All')} •` : L('全部', 'All'), callback_data: 'm:ls:all:0' },
      ];
      const view = await renderSubList(env, state, today, title, items, 0, (p) => Promise.resolve(`m:ls:${filter}:${p}`), [filterRow]);
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'find':
    case 's':
    case 'search': {
      if (!parsed.args) {
        await sendMessage(token, chatId, L('用法：<code>/find 关键词</code>（支持名称、分类、标签、地区、机房、支付方式）', 'Usage: <code>/find query</code>'));
        return;
      }
      const q = parsed.args;
      const lower = q.toLowerCase();
      const hits = state.subscriptions.filter((s) => listHaystack(state, s, today).includes(lower));
      const view = await renderSubList(env, state, today, L(`搜索：${q}`, `Search: ${q}`), hits, 0, (p) => encodeCallback(env, `m:fn:${p}:${q}`));
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'sub':
    case 'get': {
      if (!parsed.args) {
        await sendMessage(token, chatId, L('用法：<code>/sub 订阅名称或ID</code>', 'Usage: <code>/sub name or id</code>'));
        return;
      }
      const found = findSubscriptionLoose(state, parsed.args, today);
      if (found.match) {
        const view = await renderSubDetail(env, state, today, found.match.id, siteUrl);
        if (view) await sendMessage(token, chatId, view.text, view.keyboard);
        return;
      }
      if (found.candidates.length > 1) {
        const view = await renderSubList(
          env,
          state,
          today,
          L(`找到多个匹配「${parsed.args}」`, `Multiple matches for "${parsed.args}"`),
          found.candidates,
          0,
          (p) => encodeCallback(env, `m:fn:${p}:${parsed.args}`),
        );
        await sendMessage(token, chatId, view.text, view.keyboard);
        return;
      }
      await sendMessage(token, chatId, L(`未找到订阅「${esc(parsed.args)}」。`, `Subscription "${esc(parsed.args)}" not found.`));
      return;
    }
    case 'wallet':
    case 'wallets': {
      const view = await renderWallets(env, state, today);
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'topup': {
      const match = /^(\S+)\s+([+-]?\d+(?:\.\d+)?)(?:\s+([\s\S]+))?$/u.exec(parsed.args);
      if (!match) {
        await sendMessage(
          token,
          chatId,
          L('用法：<code>/topup 钱包名或ID 金额 [备注]</code>\n例：<code>/topup AppStore 100 礼品卡</code>', 'Usage: <code>/topup wallet amount [note]</code>'),
        );
        return;
      }
      const [, walletRef, amountRaw, note] = match;
      const amount = Number(amountRaw);
      if (!Number.isFinite(amount) || amount <= 0) {
        await sendMessage(token, chatId, L('充值金额必须大于 0。', 'Top-up amount must be greater than 0.'));
        return;
      }
      const found = findMethodLoose(state, walletRef!);
      if (!found.match) {
        const hint = found.candidates.length > 1 ? `：${found.candidates.map((m) => m.name).join('、')}` : '';
        await sendMessage(
          token,
          chatId,
          L(`未唯一定位到钱包「${esc(walletRef!)}」${esc(hint)}。`, `Could not uniquely match wallet "${esc(walletRef!)}"${esc(hint)}.`),
        );
        return;
      }
      try {
        await execWrite(
          env,
          'update_payment_method',
          {
            action: 'update',
            method: found.match.id,
            top_up: { date: today, amount, ...(note?.trim() ? { note: note.trim() } : {}) },
          },
          `tg:topup:${chatId}:${message.message_id}`,
        );
        const fresh = await loadState(env, false);
        const detail = renderWalletDetail(fresh, today, found.match.id, siteUrl);
        await sendMessage(
          token,
          chatId,
          `✅ ${L(`已为「${esc(found.match.name)}」充值 ${esc(money(amount, found.match.currency))}`, `Topped up ${esc(money(amount, found.match.currency))} to "${esc(found.match.name)}"`)}\n\n${detail?.text ?? ''}`,
          detail?.keyboard,
        );
      } catch (e) {
        await sendMessage(token, chatId, `❌ ${esc(e instanceof Error ? e.message : String(e))}`);
      }
      return;
    }
    case 'balance': {
      const match = /^(\S+)\s+([+-]?\d+(?:\.\d+)?)$/u.exec(parsed.args);
      if (!match) {
        await sendMessage(
          token,
          chatId,
          L('用法：<code>/balance 钱包名或ID 新余额</code>\n例：<code>/balance AppStore 58.5</code>', 'Usage: <code>/balance wallet amount</code>'),
        );
        return;
      }
      const [, walletRef, balRaw] = match;
      const balance = Number(balRaw);
      if (!Number.isFinite(balance)) {
        await sendMessage(token, chatId, L('余额数字无效。', 'Invalid balance number.'));
        return;
      }
      const found = findMethodLoose(state, walletRef!);
      if (!found.match) {
        await sendMessage(token, chatId, L(`未唯一定位到钱包「${esc(walletRef!)}」。`, `Could not uniquely match wallet "${esc(walletRef!)}".`));
        return;
      }
      try {
        await execWrite(env, 'update_payment_method', { action: 'update', method: found.match.id, balance }, `tg:bal:${chatId}:${message.message_id}`);
        const fresh = await loadState(env, false);
        const detail = renderWalletDetail(fresh, today, found.match.id, siteUrl);
        await sendMessage(
          token,
          chatId,
          `✅ ${L(`已将「${esc(found.match.name)}」余额校准为 ${esc(money(balance, found.match.currency))}`, `Calibrated "${esc(found.match.name)}" balance to ${esc(money(balance, found.match.currency))}`)}\n\n${detail?.text ?? ''}`,
          detail?.keyboard,
        );
      } catch (e) {
        await sendMessage(token, chatId, `❌ ${esc(e instanceof Error ? e.message : String(e))}`);
      }
      return;
    }
    case 'carpool':
    case 'receivables': {
      const view = await renderCarpool(env, state, today, 0);
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'month': {
      const ym = /^\d{4}-(0[1-9]|1[0-2])$/u.test(parsed.args) ? parsed.args : today.slice(0, 7);
      const view = renderMonth(state, today, ym, siteUrl);
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'fx': {
      const view = renderFx(state);
      await sendMessage(token, chatId, view.text, view.keyboard);
      return;
    }
    case 'new':
    case 'clear': {
      await clearTgHistory(env, chatId);
      await sendMessage(token, chatId, `🧹 ${L('已清空当前 AI 对话上下文。', 'AI conversation context cleared.')}`);
      return;
    }
    case 'ai': {
      if (!parsed.args) {
        await sendMessage(
          token,
          chatId,
          L('用法：<code>/ai 你的问题或账单文字</code>（直接发消息或发截图也会自动调用 AI）', 'Usage: <code>/ai your prompt</code>'),
        );
        return;
      }
      await handleAiMessage(env, token, message, parsed.args, false, ctx);
      return;
    }
    default: {
      await sendMessage(
        token,
        chatId,
        L('未知命令，发送 <code>/help</code> 查看全部支持的操作。', 'Unknown command. Send <code>/help</code> to see available commands.'),
      );
    }
  }
}

/* ---------------------------------------------------------- callback router -- */

async function handleCallback(env: Env, token: string, query: TelegramCallbackQuery): Promise<void> {
  const chatId = query.message?.chat.id;
  const messageId = query.message?.message_id;
  if (chatId === undefined || messageId === undefined) {
    await answerCallback(token, query.id, L('操作已失效', 'Action expired'));
    return;
  }
  const raw = await resolveCallbackRaw(env, query.data ?? '');
  if (!raw) {
    await answerCallback(token, query.id, L('操作已失效，请重新发起', 'Action expired'));
    return;
  }

  const parts = raw.split(':');
  const ns = parts[0];

  // AI draft confirmation / cancel
  if (ns === 'd') {
    const op = parts[1];
    const draftId = parts[2] ?? '';
    const key = `${DRAFT_PREFIX}${draftId}`;
    const batch = await getKv<PendingDraftBatch>(env, key);
    if (!batch || batch.chatId !== chatId || batch.exp < Date.now()) {
      await answerCallback(token, query.id, L('草稿已过期', 'Draft expired'));
      return;
    }
    if (op === 'no') {
      await env.DB.prepare('DELETE FROM kv WHERE key = ?1').bind(key).run();
      await editMessage(token, chatId, messageId, `❌ ${L('已取消，未修改账本。', 'Cancelled. Nothing was saved.')}`);
      await answerCallback(token, query.id, L('已取消', 'Cancelled'));
      return;
    }
    if (op === 'ok') {
      if (batch.applied) {
        await answerCallback(token, query.id, L('已确认过', 'Already applied'));
        return;
      }
      const doneLines: string[] = [];
      let failedAt: string | undefined;
      for (let i = 0; i < batch.proposals.length; i++) {
        const p = batch.proposals[i]!;
        try {
          await execWrite(env, p.tool, p.args, `tg-draft:${draftId}:${i}`);
          doneLines.push(`✅ ${formatProposalSummary(p, i)}`);
        } catch (e) {
          const status = applyErrorStatus(e);
          const msg = e instanceof Error ? e.message : String(e);
          failedAt = `${status === 503 ? '⚠️' : '❌'} ${toolTitle(p.tool)}：${msg}`;
          break;
        }
      }
      if (!failedAt) {
        await putKv(env, key, { ...batch, applied: true } satisfies PendingDraftBatch);
        // 追加确认备注到对话历史，使后续追问知晓已保存
        const hist = await loadTgHistory(env, chatId);
        hist.push({ role: 'user', content: `[note] The user confirmed ${batch.proposals.map((p) => p.tool).join(', ')} via Telegram.` });
        await saveTgHistory(env, chatId, hist);
        await editMessage(token, chatId, messageId, `<b>✅ ${L('已确认并写入账本', 'Confirmed & Saved')}</b>\n\n${doneLines.join('\n')}`);
        await answerCallback(token, query.id, L('已保存', 'Saved'));
      } else {
        await editMessage(token, chatId, messageId, `<b>⚠️ ${L('执行中断', 'Partially Applied / Failed')}</b>\n\n${[...doneLines, esc(failedAt)].join('\n')}`);
        await answerCallback(token, query.id, L('执行出错', 'Failed'));
      }
      return;
    }
  }

  const state = await loadState(env, false);
  const today = todayIn(state.settings.timezone);
  const siteUrl = env.SITE_URL || state.settings.siteUrl;

  // Menu & pagination
  if (ns === 'm') {
    const viewKind = parts[1];
    if (viewKind === 'ov') {
      const view = renderOverview(state, today, siteUrl);
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'up') {
      const days = Number.parseInt(parts[2] ?? '30', 10) || 30;
      const page = Number.parseInt(parts[3] ?? '0', 10) || 0;
      const view = await renderUpcoming(env, state, today, days, page);
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'ls') {
      const filter = parseListFilter(parts[2] ?? 'act');
      const page = Number.parseInt(parts[3] ?? '0', 10) || 0;
      const { title, items } = filterSubs(state, today, filter);
      const filterRow: InlineButton[] = [
        { text: filter === 'act' ? `• ${L('在用', 'Active')} •` : L('在用', 'Active'), callback_data: 'm:ls:act:0' },
        { text: filter === 'man' ? `• ${L('手动', 'Manual')} •` : L('手动', 'Manual'), callback_data: 'm:ls:man:0' },
        { text: filter === 'drp' ? `• ${L('放生', 'Drop')} •` : L('放生', 'Drop'), callback_data: 'm:ls:drp:0' },
        { text: filter === 'all' ? `• ${L('全部', 'All')} •` : L('全部', 'All'), callback_data: 'm:ls:all:0' },
      ];
      const view = await renderSubList(env, state, today, title, items, page, (p) => Promise.resolve(`m:ls:${filter}:${p}`), [filterRow]);
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'fn') {
      const page = Number.parseInt(parts[2] ?? '0', 10) || 0;
      const q = parts.slice(3).join(':');
      const lower = q.toLowerCase();
      const hits = state.subscriptions.filter((s) => listHaystack(state, s, today).includes(lower));
      const view = await renderSubList(env, state, today, L(`搜索：${q}`, `Search: ${q}`), hits, page, (p) => encodeCallback(env, `m:fn:${p}:${q}`));
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'wl') {
      const view = await renderWallets(env, state, today);
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'cp') {
      const page = Number.parseInt(parts[2] ?? '0', 10) || 0;
      const view = await renderCarpool(env, state, today, page);
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'mo') {
      const ym = parts[2] ?? today.slice(0, 7);
      if (/^\d{4}-(0[1-9]|1[0-2])$/u.test(ym)) {
        const view = renderMonth(state, today, ym, siteUrl);
        await editMessage(token, chatId, messageId, view.text, view.keyboard);
      }
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'fx') {
      const view = renderFx(state);
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (viewKind === 'fxr') {
      try {
        await refreshFx(env);
        notifyLiveNode(env);
        const fresh = await loadState(env, false);
        const view = renderFx(fresh, true);
        await editMessage(token, chatId, messageId, view.text, view.keyboard);
        await answerCallback(token, query.id, L('汇率已刷新', 'FX refreshed'));
      } catch (e) {
        await answerCallback(token, query.id, e instanceof Error ? e.message : L('刷新失败', 'Refresh failed'));
      }
      return;
    }
  }

  // Wallet detail
  if (ns === 'w' && parts[1] === 'v') {
    const id = parts.slice(2).join(':');
    const view = renderWalletDetail(state, today, id, siteUrl);
    if (!view) {
      await answerCallback(token, query.id, L('钱包不存在', 'Wallet not found'));
      return;
    }
    await editMessage(token, chatId, messageId, view.text, view.keyboard);
    await answerCallback(token, query.id);
    return;
  }

  // Subscription actions
  if (ns === 's') {
    const op = parts[1];
    const subId = parts.slice(2).join(':');
    const sub = state.subscriptions.find((x) => x.id === subId);
    if (!sub) {
      await answerCallback(token, query.id, L('订阅不存在', 'Subscription not found'));
      return;
    }
    if (op === 'v') {
      const view = await renderSubDetail(env, state, today, subId, siteUrl);
      if (view) await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (op === 'cp') {
      const view = await renderCarpool(env, state, today, 0, subId);
      await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (op === 'rn') {
      const view = await renderSubDetail(env, state, today, subId, siteUrl, undefined, 'confirm_renew');
      if (view) await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (op === 'py') {
      const view = await renderSubDetail(env, state, today, subId, siteUrl, undefined, 'confirm_pay');
      if (view) await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }
    if (op === 'st') {
      const view = await renderSubDetail(env, state, today, subId, siteUrl, undefined, 'stop');
      if (view) await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id);
      return;
    }

    try {
      let header = '';
      let toast = L('已更新', 'Updated');
      if (op === 'rnc') {
        await execWrite(env, 'change_plan', { subscription: subId, action: 'renew', at: today }, `tg:rn:${query.id}`);
        header = `🔄 ${L('已完成手动续费 (+1 期)', 'Renewed (+1 period)')}`;
        toast = L('续费成功', 'Renewed');
      } else if (op === 'pyc') {
        const cur = currentPhase(sub, today);
        const amount = currentPrice(sub, today);
        await execWrite(env, 'record_payment', { subscription: subId, amount, date: today }, `tg:py:${query.id}`);
        header = `💳 ${L(`已记录付款 ${money(amount, cur.currency)}`, `Recorded ${money(amount, cur.currency)}`)}`;
        toast = L('已记账', 'Recorded');
      } else if (op === 'ps') {
        const st = effectiveStatus(sub, today);
        const action = st === 'active' || st === 'trial' ? 'pause' : 'reactivate';
        await execWrite(env, 'set_status', { subscription: subId, action }, `tg:ps:${query.id}`);
        header = action === 'pause' ? `⏸ ${L('已暂停订阅', 'Subscription paused')}` : `▶️ ${L('已恢复在用', 'Subscription reactivated')}`;
        toast = action === 'pause' ? L('已暂停', 'Paused') : L('已恢复', 'Reactivated');
      } else if (op === 'dr') {
        const nextDrop = !sub.planToDrop;
        await execWrite(env, 'update_subscription', { subscription: subId, set: { plan_to_drop: nextDrop } }, `tg:dr:${query.id}`);
        header = nextDrop ? `🏷 ${L('已标记计划到期放生', 'Marked as plan to drop')}` : `🏷 ${L('已取消放生标记', 'Unmarked plan to drop')}`;
        toast = nextDrop ? L('已标记放生', 'Marked') : L('已取消放生', 'Unmarked');
      } else if (op === 'ste' || op === 'sti') {
        const immediate = op === 'sti';
        const next = manualDue(sub, today)?.date ?? nextCharge(sub, today);
        const at = immediate ? today : next ? addDays(next, -1) : today;
        await execWrite(env, 'set_status', { subscription: subId, action: 'cancel', at, immediate }, `tg:st:${query.id}`);
        header = immediate ? `🛑 ${L('已立即停用', 'Stopped immediately')}` : `📅 ${L(`已设为到期不续（服务至 ${at}）`, `Set to end on ${at}`)}`;
        toast = L('已更新状态', 'Status updated');
      } else {
        await answerCallback(token, query.id, L('不支持的操作', 'Unsupported action'));
        return;
      }
      const fresh = await loadState(env, false);
      const view = await renderSubDetail(env, fresh, today, subId, siteUrl, header);
      if (view) await editMessage(token, chatId, messageId, view.text, view.keyboard);
      await answerCallback(token, query.id, toast);
    } catch (e) {
      await answerCallback(token, query.id, e instanceof Error ? e.message : L('操作失败', 'Action failed'));
    }
    return;
  }

  // Carpool / Proxy receivable actions
  if (ns === 'c') {
    const op = parts[1];
    const subId = parts[2] ?? '';
    const memberId = parts.slice(3).join(':');
    const sub = state.subscriptions.find((x) => x.id === subId);
    if (!sub) {
      await answerCallback(token, query.id, L('订阅不存在', 'Subscription not found'));
      return;
    }
    const isProxy = memberId === '_';
    const member = isProxy ? undefined : sub.share?.members.find((m) => m.id === memberId);
    const who = isProxy ? sub.proxy?.forName || t('notify.proxy.someone') : member?.name;
    if (!who) {
      await answerCallback(token, query.id, L('成员不存在', 'Member not found'));
      return;
    }

    if (op === 'p' || op === 'w') {
      const confirmOp = op === 'p' ? 'pc' : 'wc';
      const label =
        op === 'p' ? L('记录已收款（结清最早未付 1 期）', 'Record payment for earliest unpaid period') : L('免收最早未付 1 期', 'Waive earliest unpaid period');
      await editMessage(token, chatId, messageId, `⚠️ <b>${esc(who)}</b> · ${esc(sub.name)}\n\n${L(`确认${label}？`, `Confirm: ${label}?`)}`, [
        [
          { text: `✅ ${L('确认', 'Confirm')}`, callback_data: await encodeCallback(env, `c:${confirmOp}:${subId}:${memberId}`) },
          { text: `↩️ ${L('返回', 'Back')}`, callback_data: 'm:cp:0' },
        ],
      ]);
      await answerCallback(token, query.id);
      return;
    }

    if (op === 'pc' || op === 'wc') {
      try {
        const action = op === 'pc' ? 'record' : 'waive';
        const args: Record<string, unknown> = isProxy
          ? { action, subscription: subId, kind: 'proxy', count: 1, date: today }
          : { action, subscription: subId, kind: 'share', member: memberId, count: 1, date: today };
        await execWrite(env, 'record_receivable', args, `tg:cp:${query.id}`);
        const fresh = await loadState(env, false);
        const view = await renderCarpool(env, fresh, today, 0);
        const banner =
          op === 'pc'
            ? `✅ ${L(`已记录 ${esc(who)}（${esc(sub.name)}）收款`, `Recorded payment from ${esc(who)} (${esc(sub.name)})`)}`
            : `🎁 ${L(`已免收 ${esc(who)}（${esc(sub.name)}）本期`, `Waived period for ${esc(who)} (${esc(sub.name)})`)}`;
        await editMessage(token, chatId, messageId, `${banner}\n\n${view.text}`, view.keyboard);
        await answerCallback(token, query.id, op === 'pc' ? L('已记收款', 'Recorded') : L('已免收', 'Waived'));
      } catch (e) {
        await answerCallback(token, query.id, e instanceof Error ? e.message : L('操作失败', 'Action failed'));
      }
      return;
    }
  }

  await answerCallback(token, query.id, L('未知操作', 'Unknown action'));
}

/* ----------------------------------------------------------- webhook entry -- */

export async function handleTelegramWebhook(req: Request, env: Env, ctx?: ExecutionContext): Promise<Response> {
  if (req.method !== 'POST') return new Response('Method Not Allowed', { status: 405, headers: { allow: 'POST' } });

  const bound = await resolveBoundTelegramChannel(env);
  if (!bound) return Response.json({ error: 'telegram bot is not configured' }, { status: 404 });

  const provided = req.headers.get('x-telegram-bot-api-secret-token') ?? '';
  if (!provided || !constantEqual(provided, bound.bot.secret)) {
    return Response.json({ error: 'unauthorized' }, { status: 401 });
  }

  let update: TelegramUpdate;
  try {
    const parsed = (await req.json()) as unknown;
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) throw new Error('invalid');
    update = parsed as TelegramUpdate;
  } catch {
    return Response.json({ error: 'invalid payload' }, { status: 400 });
  }

  const allowed = allowedChatIdsFor(bound.channel);
  const chatId = update.message?.chat.id ?? update.callback_query?.message?.chat.id ?? update.callback_query?.from.id;
  if (allowed.size === 0 || chatId === undefined || !allowed.has(String(chatId))) {
    return Response.json({ ok: true });
  }

  const settings = await getSettings(env);
  applyLocale(settingsLocale(settings));

  try {
    if (update.callback_query) {
      await handleCallback(env, bound.token, update.callback_query);
    } else if (update.message) {
      const text = update.message.text ?? update.message.caption ?? '';
      const hasPhoto = Array.isArray(update.message.photo) && update.message.photo.length > 0;
      const command = !hasPhoto ? parseTelegramCommand(text) : null;
      if (command) {
        await handleCommand(env, bound.token, update.message, command, ctx);
      } else if (hasPhoto || text.trim() !== '') {
        await handleAiMessage(env, bound.token, update.message, text, hasPhoto, ctx);
      }
    }
  } catch (e) {
    if (e instanceof WriteConflict) {
      await sendMessage(bound.token, chatId, `⚠️ ${L('账本刚刚被其他设备更新，请重试一次。', 'Ledger changed concurrently, please retry.')}`).catch(() => {});
    } else {
      console.error('[telegram] webhook error:', e);
    }
  }

  return Response.json({ ok: true });
}
