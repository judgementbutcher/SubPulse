// Telegram 轻量共享模块：供通知适配器（channels.ts）与完整 Bot 助手（telegram.ts）共用，
// 避免通知链路静态引入 AI SDK 与服务端完整语言包。
import { locale, t } from '../shared/i18n.ts';
import type { Channel } from '../shared/types.ts';
import { randomToken } from './auth.ts';
import type { Env } from './env.ts';
import type { Digest } from './notify.ts';
import { getKv, putKv } from './store.ts';

export const TELEGRAM_BOT_KV_KEY = 'telegram-bot';
export const ACTION_PREFIX = 'tg-act:';
export const MAX_CALLBACK_BYTES = 64;
const ACTION_TOKEN_TTL_MS = 24 * 60 * 60_000;

export interface TelegramBotState {
  enabled: boolean;
  channelId: string;
  secret: string;
  webhookUrl?: string;
  registeredAt?: string;
  botUsername?: string;
  botName?: string;
}

export interface InlineButton {
  text: string;
  callback_data?: string;
  url?: string;
}

interface OpaqueActionRecord {
  data: string;
  exp: number;
}

const isZh = () => locale().startsWith('zh');
const L = (zh: string, en: string): string => (isZh() ? zh : en);

export function utf8ByteLength(value: string): number {
  return new TextEncoder().encode(value).length;
}

function truncate(value: string, max: number): string {
  if (value.length <= max) return value;
  return `${value.slice(0, Math.max(0, max - 1))}…`;
}

export function safeSiteOrigin(siteUrl: string | undefined): string | null {
  if (!siteUrl) return null;
  try {
    const u = new URL(siteUrl);
    if (u.protocol !== 'http:' && u.protocol !== 'https:') return null;
    return `${u.origin}${u.pathname.replace(/\/+$/, '')}`;
  } catch {
    return null;
  }
}

export function webAppUrl(siteUrl: string | undefined, path = '/'): string | null {
  const base = safeSiteOrigin(siteUrl);
  if (!base) return null;
  const cleanPath = path.startsWith('/') ? path : `/${path}`;
  return `${base}${cleanPath}`;
}

export async function getTelegramBotState(env: Env): Promise<TelegramBotState | undefined> {
  return getKv<TelegramBotState>(env, TELEGRAM_BOT_KV_KEY);
}

export async function pruneExpiredTokens(env: Env, prefix: string, now = Date.now()): Promise<void> {
  await env.DB.prepare(`DELETE FROM kv WHERE key LIKE ?1 AND CAST(json_extract(value, '$.exp') AS INTEGER) < ?2`)
    .bind(`${prefix}%`, now)
    .run()
    .catch(() => {});
}

export async function encodeCallback(env: Env, raw: string): Promise<string> {
  if (utf8ByteLength(raw) <= MAX_CALLBACK_BYTES) return raw;
  await pruneExpiredTokens(env, ACTION_PREFIX);
  const tok = randomToken(8);
  await putKv(env, `${ACTION_PREFIX}${tok}`, { data: raw, exp: Date.now() + ACTION_TOKEN_TTL_MS } satisfies OpaqueActionRecord);
  return `a:${tok}`;
}

export async function resolveCallbackRaw(env: Env, raw: string): Promise<string | null> {
  if (!raw || utf8ByteLength(raw) > MAX_CALLBACK_BYTES) return null;
  if (!raw.startsWith('a:')) return raw;
  const tok = raw.slice(2);
  if (!/^[a-f0-9]+$/u.test(tok)) return null;
  const rec = await getKv<OpaqueActionRecord>(env, `${ACTION_PREFIX}${tok}`);
  if (!rec || rec.exp < Date.now()) return null;
  return rec.data;
}

/** 为定时提醒 / 测试提醒生成 Telegram Inline 快捷操作按钮（仅在助手绑定了该渠道时附带回调按钮） */
export async function buildDigestKeyboard(env: Env, channel: Channel, digest: Digest, siteUrl: string): Promise<InlineButton[][] | undefined> {
  const bot = env.DB ? await getTelegramBotState(env).catch(() => undefined) : undefined;
  const interactive = !!(bot?.enabled && bot.channelId === channel.id);
  const rows: InlineButton[][] = [];
  const webUrl = webAppUrl(siteUrl, '/');

  if (interactive) {
    const seen = new Set<string>();
    const actionButtons: InlineButton[] = [];
    for (const section of digest.sections) {
      for (const r of section.rows) {
        if (!r.action || actionButtons.length >= 6) continue;
        if (r.action.kind === 'sub') {
          const key = `sub:${r.action.subId}`;
          if (seen.has(key)) continue;
          seen.add(key);
          if (r.action.manual) {
            actionButtons.push({
              text: truncate(`🔄 ${L('续费', 'Renew')} ${r.title}`, 28),
              callback_data: await encodeCallback(env, `s:rn:${r.action.subId}`),
            });
          } else {
            actionButtons.push({
              text: truncate(`📋 ${r.title}`, 28),
              callback_data: await encodeCallback(env, `s:v:${r.action.subId}`),
            });
          }
        } else if (r.action.kind === 'carpool') {
          const key = `cp:${r.action.subId}:${r.action.memberId}`;
          if (seen.has(key)) continue;
          seen.add(key);
          actionButtons.push({
            text: truncate(`💰 ${L('收款', 'Collect')} ${r.title.split(' · ')[0]}`, 28),
            callback_data: await encodeCallback(env, `c:p:${r.action.subId}:${r.action.memberId}`),
          });
        } else if (r.action.kind === 'wallet') {
          const key = `wl:${r.action.methodId}`;
          if (seen.has(key)) continue;
          seen.add(key);
          actionButtons.push({
            text: truncate(`💳 ${r.title}`, 28),
            callback_data: await encodeCallback(env, `w:v:${r.action.methodId}`),
          });
        }
      }
    }
    for (let i = 0; i < actionButtons.length; i += 2) {
      rows.push(actionButtons.slice(i, i + 2));
    }
    const footer: InlineButton[] = [
      { text: `📊 ${L('账本概览', 'Overview')}`, callback_data: 'm:ov' },
      { text: `📅 ${L('即将扣款', 'Upcoming')}`, callback_data: 'm:up:30:0' },
    ];
    if (webUrl) footer.push({ text: `🌐 ${L('打开网页', 'Web')}`, url: webUrl });
    rows.push(footer);
    return rows;
  }

  if (webUrl) {
    return [[{ text: `🌐 ${t('notify.email.open')}`, url: webUrl }]];
  }
  return undefined;
}
