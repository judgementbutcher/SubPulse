// 由 scripts/i18n.mjs 生成，请勿手改
import type { MessageTree } from '../i18n.ts';
import m0 from './en/common.json';
import m1 from './en/core.json';
import m2 from './en/server.json';
import m3 from './en/notify.json';
import m4 from './en/mcp.json';
import m5 from './en/catalog.json';
import m6 from './zh-CN/common.json';
import m7 from './zh-CN/core.json';
import m8 from './zh-CN/server.json';
import m9 from './zh-CN/notify.json';
import m10 from './zh-CN/mcp.json';
import m11 from './zh-CN/catalog.json';

export const SERVER_MESSAGES: Record<string, Record<string, MessageTree>> = {
  "en": { "common": m0 as MessageTree, "core": m1 as MessageTree, "server": m2 as MessageTree, "notify": m3 as MessageTree, "mcp": m4 as MessageTree, "catalog": m5 as MessageTree },
  "zh-CN": { "common": m6 as MessageTree, "core": m7 as MessageTree, "server": m8 as MessageTree, "notify": m9 as MessageTree, "mcp": m10 as MessageTree, "catalog": m11 as MessageTree },
};
