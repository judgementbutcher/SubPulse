// Telegram Bot 助手集成与单元测试：真 Worker 入口 + 内存 SQLite + Mock Telegram/LLM fetch，不访问外网。
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import { DatabaseSync } from 'node:sqlite';
import { test } from 'node:test';
import { MIGRATIONS } from '../worker/migrations.gen.ts';
import type { Env } from '../worker/env.ts';
import { getKv, loadState, putKv, upsert } from '../worker/store.ts';
import { addDays, todayIn } from './billing.ts';
import { DEFAULT_SETTINGS, type Channel, type PaymentMethod, type Subscription } from './types.ts';

const hook = registerHooks({
  load(url, ctx, next) {
    if (url.endsWith('.json')) return { format: 'module', source: `export default ${readFileSync(new URL(url), 'utf8')}`, shortCircuit: true };
    return next(url, ctx);
  },
});
const { default: worker } = await import('../worker/index.ts');
const { applyLocale } = await import('../worker/i18n.ts');
const { buildDaily } = await import('../worker/notify.ts');
const { sendTo } = await import('../worker/channels.ts');
const { listChats, saveConfig } = await import('../worker/ai/assistant.ts');
const { TELEGRAM_BOT_KV_KEY, allowedChatIdsFor, markdownToTelegramHtml, parseChatIdList, parseTelegramCommand } = await import('../worker/telegram.ts');
applyLocale('zh-CN');
hook.deregister();

interface RecordedCall {
  url: string;
  method: string;
  body?: Record<string, unknown>;
}

function createHarness() {
  const db = new DatabaseSync(':memory:');
  db.exec('CREATE TABLE d1_migrations (id INTEGER PRIMARY KEY, name TEXT UNIQUE)');
  for (const m of MIGRATIONS) {
    for (const sql of m.statements) db.exec(sql);
    db.prepare('INSERT INTO d1_migrations (name) VALUES (?)').run(m.name);
  }
  const prepare = (sql: string) => {
    let args: Array<string | number | null> = [];
    const stmt = {
      sql,
      bind(...values: typeof args) {
        args = values;
        return stmt;
      },
      async first() {
        return db.prepare(sql).get(...args) ?? null;
      },
      async all() {
        return { results: db.prepare(sql).all(...args) };
      },
      async run() {
        const query = db.prepare(sql);
        if (query.columns().length) return { results: query.all(...args) };
        return { results: [], meta: { changes: Number(query.run(...args).changes) } };
      },
    };
    return stmt;
  };
  const env = {
    DB: {
      prepare,
      async batch(stmts: Array<ReturnType<typeof prepare>>) {
        db.exec('BEGIN');
        try {
          const results = [];
          for (const stmt of stmts) results.push(await stmt.run());
          db.exec('COMMIT');
          return results;
        } catch (e) {
          db.exec('ROLLBACK');
          throw e;
        }
      },
    },
    DEV_BYPASS_AUTH: '1',
    SITE_URL: 'https://subpulse.example.test',
  } as unknown as Env;

  const calls: RecordedCall[] = [];
  let nextMessageId = 100;
  let aiHandler: ((req: Request) => Response | Promise<Response>) | null = null;

  const installFetch = () => {
    const prev = globalThis.fetch;
    globalThis.fetch = (async (input: string | URL | Request, init?: RequestInit) => {
      const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
      if (url.startsWith('https://api.telegram.org/file/bot')) {
        calls.push({ url, method: 'GET' });
        return new Response(new Uint8Array([0xff, 0xd8, 0xff, 0xd9]), { status: 200, headers: { 'content-type': 'image/jpeg' } });
      }
      if (url.startsWith('https://api.telegram.org/bot')) {
        const methodName = url.split('/').pop() ?? '';
        const body = typeof init?.body === 'string' ? (JSON.parse(init.body) as Record<string, unknown>) : undefined;
        calls.push({ url, method: methodName, body });
        if (methodName === 'getMe') return Response.json({ ok: true, result: { id: 1, username: 'subpulse_test_bot', first_name: 'SubPulse Bot' } });
        if (methodName === 'sendMessage') return Response.json({ ok: true, result: { message_id: ++nextMessageId } });
        if (methodName === 'getFile') return Response.json({ ok: true, result: { file_path: 'photos/receipt.jpg' } });
        return Response.json({ ok: true, result: true });
      }
      if (aiHandler) {
        const req = input instanceof Request ? input : new Request(url, init);
        return aiHandler(req);
      }
      throw new Error(`Unexpected fetch in test: ${url}`);
    }) as typeof fetch;
    return () => {
      globalThis.fetch = prev;
    };
  };

  const request = (path: string, init: RequestInit = {}) =>
    worker.fetch(
      new Request(`https://subpulse.example.test${path}`, {
        headers: { 'content-type': 'application/json', ...(init.headers as Record<string, string> | undefined) },
        ...init,
      }),
      env,
    );

  return {
    env,
    calls,
    installFetch,
    request,
    setAiHandler(fn: ((req: Request) => Response | Promise<Response>) | null) {
      aiHandler = fn;
    },
  };
}

const today = todayIn('UTC');

const tgChannel = (extra: Record<string, string> = {}): Channel => ({
  id: 'ch-tg-1',
  kind: 'telegram',
  name: 'My Telegram',
  enabled: true,
  config: { token: '123456:TEST_TOKEN', chatId: '10001', ...extra },
});

const walletMethod = (id = 'w1', name = 'AppStore', balance = 100): PaymentMethod => ({
  id,
  name,
  kind: 'appstore',
  currency: 'USD',
  balance,
  balanceAsOf: today,
  lowRunwayDays: 30,
});

const baseSub = (id: string, name: string, extra: Partial<Subscription> = {}): Subscription => ({
  id,
  name,
  category: '影音',
  tags: ['test'],
  price: 15,
  currency: 'USD',
  cycle: { unit: 'month', every: 1 },
  start: addDays(today, -30),
  status: 'active',
  methodId: 'w1',
  ...extra,
});

test('pure helpers parse commands, chat allowlists, and Markdown to Telegram HTML safely', () => {
  assert.deepEqual(parseTelegramCommand('/overview'), { command: 'overview', args: '' });
  assert.deepEqual(parseTelegramCommand('/find@subpulse_bot Netflix 会员'), { command: 'find', args: 'Netflix 会员' });
  assert.equal(parseTelegramCommand('hello world'), null);

  assert.deepEqual([...parseChatIdList('10001, -20002; bad 30003')], ['10001', '-20002', '30003']);
  const ch = tgChannel({ allowedChatIds: '-20002, 10001' });
  assert.deepEqual([...allowedChatIdsFor(ch)], ['10001', '-20002']);

  const html = markdownToTelegramHtml('### 汇总\n**本月**：`15 USD` & <script> [官网](https://example.com)');
  assert.match(html, /<b>汇总<\/b>/);
  assert.match(html, /<b>本月<\/b>：<code>15 USD<\/code>/);
  assert.match(html, /&amp; &lt;script&gt;/);
  assert.match(html, /<a href="https:\/\/example\.com">官网<\/a>/);
});

test('setup reuses original Telegram notification channel, enforces webhook secret & allowlist, and auto-unbinds on channel removal', async () => {
  const h = createHarness();
  const restore = h.installFetch();
  try {
    await putKv(h.env, 'settings', { ...DEFAULT_SETTINGS, language: 'zh-CN', channels: [tgChannel({ allowedChatIds: '-999' })] });

    // Before setup: webhook returns 404
    const before = await h.request('/api/integrations/telegram/webhook', { method: 'POST', body: JSON.stringify({ update_id: 1 }) });
    assert.equal(before.status, 404);

    // Setup reuses ch-tg-1
    const setupRes = await h.request('/api/integrations/telegram/setup', { method: 'POST', body: JSON.stringify({ channelId: 'ch-tg-1' }) });
    assert.equal(setupRes.status, 200);
    const status = (await setupRes.json()) as { enabled: boolean; channelId: string; botUsername: string; webhookUrl: string };
    assert.equal(status.enabled, true);
    assert.equal(status.channelId, 'ch-tg-1');
    assert.equal(status.botUsername, 'subpulse_test_bot');
    assert.equal(status.webhookUrl, 'https://subpulse.example.test/api/integrations/telegram/webhook');
    assert.ok(h.calls.some((c) => c.method === 'setWebhook'));
    assert.ok(h.calls.some((c) => c.method === 'setMyCommands'));

    const botState = await getKv<{ secret: string }>(h.env, TELEGRAM_BOT_KV_KEY);
    assert.ok(botState?.secret);

    // Wrong secret -> 401
    const badSecret = await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': 'wrong' },
      body: JSON.stringify({ update_id: 2 }),
    });
    assert.equal(badSecret.status, 401);

    // Disallowed chat_id -> silent 200 with zero sendMessage calls
    h.calls.length = 0;
    const outsider = await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': botState!.secret },
      body: JSON.stringify({ update_id: 3, message: { message_id: 1, chat: { id: 88888 }, text: '/help' } }),
    });
    assert.equal(outsider.status, 200);
    assert.equal(h.calls.length, 0);

    // Allowed extra chat_id (-999) gets reply
    const allowedExtra = await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': botState!.secret },
      body: JSON.stringify({ update_id: 4, message: { message_id: 2, chat: { id: -999 }, text: '/help' } }),
    });
    assert.equal(allowedExtra.status, 200);
    assert.equal(h.calls.filter((c) => c.method === 'sendMessage').length, 1);

    // Removing the Telegram channel in settings automatically unbinds the assistant
    const removeRes = await h.request('/api/settings', { method: 'PUT', body: JSON.stringify({ channels: [] }) });
    assert.equal(removeRes.status, 200);
    const statusAfter = (await (await h.request('/api/integrations/telegram/status')).json()) as { enabled: boolean };
    assert.equal(statusAfter.enabled, false);
  } finally {
    restore();
  }
});

test('commands and inline callbacks manage subscriptions, wallets, carpool receivables, and long-ID opaque tokens', async () => {
  const h = createHarness();
  const restore = h.installFetch();
  try {
    const longId = 'sub_' + 'x'.repeat(70);
    await putKv(h.env, 'settings', {
      ...DEFAULT_SETTINGS,
      language: 'zh-CN',
      baseCurrency: 'USD',
      channels: [tgChannel()],
      categories: [{ name: '影音' }, { name: '效率' }],
    });
    await upsert(h.env, 'methods', 'w1', walletMethod('w1', 'AppStore', 100));
    await upsert(
      h.env,
      'subscriptions',
      'sub-man',
      baseSub('sub-man', 'VPS Tokyo', {
        category: '效率',
        renewal: 'manual',
        start: addDays(today, -28),
        nextDue: addDays(today, 2),
        datacenter: 'Tokyo IIJ',
      }),
    );
    await upsert(
      h.env,
      'subscriptions',
      longId,
      baseSub(longId, 'Netflix Family', {
        price: 20,
        start: addDays(today, -35),
        share: {
          role: 'owner',
          seats: 4,
          since: addDays(today, -35),
          rule: { billEvery: 1, fee: 5, currency: 'USD' },
          members: [{ id: 'm1', name: 'Alice', share: 5, fee: 5, feeCurrency: 'USD', billEvery: 1, joined: addDays(today, -35) }],
        },
      }),
    );

    await h.request('/api/integrations/telegram/setup', { method: 'POST', body: JSON.stringify({ channelId: 'ch-tg-1' }) });
    const secret = (await getKv<{ secret: string }>(h.env, TELEGRAM_BOT_KV_KEY))!.secret;

    const sendCmd = async (text: string) => {
      h.calls.length = 0;
      const res = await h.request('/api/integrations/telegram/webhook', {
        method: 'POST',
        headers: { 'x-telegram-bot-api-secret-token': secret },
        body: JSON.stringify({ update_id: Math.floor(Math.random() * 1e6), message: { message_id: 10, chat: { id: 10001 }, text } }),
      });
      assert.equal(res.status, 200);
      return h.calls.find((c) => c.method === 'sendMessage')?.body;
    };

    const sendCb = async (data: string, id = `cb-${Math.random().toString(36).slice(2)}`) => {
      h.calls.length = 0;
      const res = await h.request('/api/integrations/telegram/webhook', {
        method: 'POST',
        headers: { 'x-telegram-bot-api-secret-token': secret },
        body: JSON.stringify({
          update_id: Math.floor(Math.random() * 1e6),
          callback_query: { id, from: { id: 10001 }, message: { message_id: 50, chat: { id: 10001 } }, data },
        }),
      });
      assert.equal(res.status, 200);
      return h.calls.find((c) => c.method === 'editMessageText')?.body;
    };

    // 1. /overview, /upcoming, /find, /month, /fx
    const ov = await sendCmd('/overview');
    assert.match(String(ov?.text), /账本概览/);
    const up = await sendCmd('/upcoming 7');
    assert.match(String(up?.text), /VPS Tokyo/);
    const find = await sendCmd('/find Tokyo');
    assert.match(String(find?.text), /VPS Tokyo/);
    const mo = await sendCmd(`/month ${today.slice(0, 7)}`);
    assert.match(String(mo?.text), /账单/);
    const fx = await sendCmd('/fx');
    assert.match(String(fx?.text), /汇率信息/);

    // 2. /sub + manual renewal confirm callback
    const subCard = await sendCmd('/sub VPS Tokyo');
    assert.match(String(subCard?.text), /手动续订/);
    const askRenew = await sendCb('s:rn:sub-man');
    assert.match(String(askRenew?.text), /确认以今天/);
    const didRenew = await sendCb('s:rnc:sub-man');
    assert.match(String(didRenew?.text), /已完成手动续费/);
    const afterRenew = (await loadState(h.env, false)).subscriptions.find((s) => s.id === 'sub-man')!;
    assert.ok((afterRenew.payments?.length ?? 0) >= 1);

    // 3. Plan to drop toggle + pause + reactivate
    await sendCb('s:dr:sub-man');
    assert.equal((await loadState(h.env, false)).subscriptions.find((s) => s.id === 'sub-man')!.planToDrop, true);
    await sendCb('s:ps:sub-man');
    assert.equal((await loadState(h.env, false)).subscriptions.find((s) => s.id === 'sub-man')!.status, 'paused');
    await sendCb('s:ps:sub-man');
    assert.equal((await loadState(h.env, false)).subscriptions.find((s) => s.id === 'sub-man')!.status, 'active');

    // 4. Long ID uses opaque token (a:...) and carpool receipt callback records payment
    const cpMsg = await sendCmd('/carpool');
    assert.match(String(cpMsg?.text), /Alice/);
    const kb = ((cpMsg?.reply_markup ?? { inline_keyboard: [] }) as { inline_keyboard: Array<Array<{ callback_data?: string }>> }).inline_keyboard;
    const collectCb = kb[0]?.[0]?.callback_data ?? '';
    assert.ok(collectCb.startsWith('a:'), `expected opaque callback token for long id, got ${collectCb}`);
    const askCollect = await sendCb(collectCb);
    assert.match(String(askCollect?.text), /Alice/);
    const confirmKb = ((askCollect?.reply_markup ?? { inline_keyboard: [] }) as { inline_keyboard: Array<Array<{ callback_data?: string }>> }).inline_keyboard;
    const confirmCollectCb = confirmKb[0]?.[0]?.callback_data ?? '';
    const didCollect = await sendCb(confirmCollectCb);
    assert.match(String(didCollect?.text), /已记录 Alice/);
    const nf = (await loadState(h.env, false)).subscriptions.find((s) => s.id === longId)!;
    assert.equal(nf.share?.members[0]?.receipts?.length, 1);

    // 5. /topup and /balance update wallet balance in D1
    const topupMsg = await sendCmd('/topup AppStore 50 礼品卡');
    assert.match(String(topupMsg?.text), /已为「AppStore」充值/);
    assert.equal((await loadState(h.env, false)).methods.find((m) => m.id === 'w1')!.topUps?.length, 1);
    const balMsg = await sendCmd('/balance AppStore 88.5');
    assert.match(String(balMsg?.text), /88\.50/);
    assert.equal((await loadState(h.env, false)).methods.find((m) => m.id === 'w1')!.balance, 88.5);
  } finally {
    restore();
  }
});

test('scheduled Telegram notifications attach interactive inline buttons only when assistant mode is bound', async () => {
  const h = createHarness();
  const restore = h.installFetch();
  try {
    const ch = tgChannel();
    await putKv(h.env, 'settings', { ...DEFAULT_SETTINGS, language: 'zh-CN', remindDays: 3, channels: [ch] });
    await upsert(
      h.env,
      'subscriptions',
      'sub-1',
      baseSub('sub-1', 'Claude Pro', {
        renewal: 'manual',
        start: addDays(today, -27),
        nextDue: addDays(today, 3),
      }),
    );
    const st = await loadState(h.env, false);
    const digest = buildDaily(st, today);
    assert.ok(digest);
    assert.equal(digest!.sections[0]?.rows[0]?.action?.kind, 'sub');

    // Before assistant is enabled: only URL button, no callback_data buttons
    await sendTo(h.env, ch, digest!);
    const firstPayload = h.calls.find((c) => c.method === 'sendMessage')?.body as {
      reply_markup?: { inline_keyboard: Array<Array<{ callback_data?: string; url?: string }>> };
    };
    const flat1 = firstPayload?.reply_markup?.inline_keyboard.flat() ?? [];
    assert.equal(
      flat1.some((b) => !!b.callback_data),
      false,
    );
    assert.equal(
      flat1.some((b) => !!b.url),
      true,
    );

    // Enable assistant for this channel -> now digest includes manual renew callback button
    await h.request('/api/integrations/telegram/setup', { method: 'POST', body: JSON.stringify({ channelId: 'ch-tg-1' }) });
    h.calls.length = 0;
    await sendTo(h.env, ch, digest!);
    const secondPayload = h.calls.find((c) => c.method === 'sendMessage')?.body as {
      reply_markup?: { inline_keyboard: Array<Array<{ callback_data?: string }>> };
    };
    const flat2 = secondPayload?.reply_markup?.inline_keyboard.flat() ?? [];
    assert.ok(flat2.some((b) => b.callback_data === 's:rn:sub-1'));
    assert.ok(flat2.some((b) => b.callback_data === 'm:ov'));
  } finally {
    restore();
  }
});

test('AI assistant bridge handles natural language, photo receipt capture, draft confirmation/cancel, and isolates Telegram chat history', async () => {
  const h = createHarness();
  const restore = h.installFetch();
  try {
    await putKv(h.env, 'settings', {
      ...DEFAULT_SETTINGS,
      language: 'zh-CN',
      baseCurrency: 'USD',
      channels: [tgChannel()],
      categories: [{ name: '工具' }],
    });
    await h.request('/api/integrations/telegram/setup', { method: 'POST', body: JSON.stringify({ channelId: 'ch-tg-1' }) });
    const secret = (await getKv<{ secret: string }>(h.env, TELEGRAM_BOT_KV_KEY))!.secret;

    // 1. AI unconfigured -> graceful message
    h.calls.length = 0;
    await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': secret },
      body: JSON.stringify({ update_id: 101, message: { message_id: 1, chat: { id: 10001 }, text: '刚开了 ChatGPT Plus 20美元月付' } }),
    });
    assert.match(String(h.calls.find((c) => c.method === 'sendMessage')?.body?.text), /尚未在 SubPulse 网页端配置 AI 助手/);

    // 2. Configure AI provider (mock OpenAI-compatible SSE stream)
    await saveConfig(h.env, { provider: 'custom-openai', apiKey: 'sk-test', baseUrl: 'https://llm.example.test/v1', model: 'mock-model' });
    let llmRound = 0;
    let sawImagePart = false;
    h.setAiHandler(async (req) => {
      const reqJson = (await req.json()) as { messages?: Array<{ content?: unknown }> };
      if (JSON.stringify(reqJson).includes('data:image/jpeg;base64,')) sawImagePart = true;
      llmRound++;
      const sse = (chunks: unknown[]) =>
        new Response(chunks.map((c) => `data: ${JSON.stringify(c)}\n\n`).join('') + 'data: [DONE]\n\n', {
          status: 200,
          headers: { 'content-type': 'text/event-stream' },
        });
      if (llmRound % 2 === 1) {
        return sse([
          {
            id: 'c1',
            object: 'chat.completion.chunk',
            choices: [
              {
                index: 0,
                delta: {
                  role: 'assistant',
                  tool_calls: [
                    {
                      index: 0,
                      id: `call_${llmRound}`,
                      type: 'function',
                      function: {
                        name: 'create_subscription',
                        arguments: JSON.stringify({
                          name: llmRound === 1 ? 'ChatGPT Plus' : 'iCloud+ 200GB',
                          price: llmRound === 1 ? 20 : 2.99,
                          currency: 'USD',
                          cycle: { unit: 'month', every: 1 },
                          start: today,
                          category: '工具',
                        }),
                      },
                    },
                  ],
                },
                finish_reason: null,
              },
            ],
          },
          { id: 'c1', object: 'chat.completion.chunk', choices: [{ index: 0, delta: {}, finish_reason: 'tool_calls' }] },
        ]);
      }
      return sse([
        {
          id: 'c2',
          object: 'chat.completion.chunk',
          choices: [{ index: 0, delta: { role: 'assistant', content: '已为你整理好订阅草稿，请确认。' }, finish_reason: null }],
        },
        { id: 'c2', object: 'chat.completion.chunk', choices: [{ index: 0, delta: {}, finish_reason: 'stop' }] },
      ]);
    });

    // Natural language -> creates draft, does NOT write to subscriptions yet
    h.calls.length = 0;
    await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': secret },
      body: JSON.stringify({ update_id: 102, message: { message_id: 2, chat: { id: 10001 }, text: '刚开了 ChatGPT Plus 20美元月付' } }),
    });
    assert.equal((await loadState(h.env, false)).subscriptions.length, 0);
    const draftEdit = h.calls.find((c) => c.method === 'editMessageText')?.body;
    assert.match(String(draftEdit?.text), /待确认操作/);
    const draftKb = ((draftEdit?.reply_markup ?? { inline_keyboard: [] }) as { inline_keyboard: Array<Array<{ callback_data?: string }>> }).inline_keyboard;
    const confirmData = draftKb[0]?.[0]?.callback_data ?? '';
    assert.ok(confirmData.startsWith('d:ok:'));

    // Tap Confirm -> writes subscription to D1!
    h.calls.length = 0;
    await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': secret },
      body: JSON.stringify({
        update_id: 103,
        callback_query: { id: 'cb-confirm-1', from: { id: 10001 }, message: { message_id: 101, chat: { id: 10001 } }, data: confirmData },
      }),
    });
    assert.match(String(h.calls.find((c) => c.method === 'editMessageText')?.body?.text), /已确认并写入账本/);
    assert.equal(
      (await loadState(h.env, false)).subscriptions.some((s) => s.name === 'ChatGPT Plus'),
      true,
    );

    // Photo message -> downloads image, sends base64 to AI, creates draft, then Cancel leaves D1 untouched
    h.calls.length = 0;
    await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': secret },
      body: JSON.stringify({
        update_id: 104,
        message: {
          message_id: 3,
          chat: { id: 10001 },
          caption: '帮我记一下这张收据',
          photo: [{ file_id: 'photo-big', width: 800, height: 600, file_size: 1024 }],
        },
      }),
    });
    assert.equal(sawImagePart, true);
    const photoEdit = h.calls.find((c) => c.method === 'editMessageText')?.body;
    const photoKb = ((photoEdit?.reply_markup ?? { inline_keyboard: [] }) as { inline_keyboard: Array<Array<{ callback_data?: string }>> }).inline_keyboard;
    const cancelData = photoKb[0]?.[1]?.callback_data ?? '';
    assert.ok(cancelData.startsWith('d:no:'));
    await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': secret },
      body: JSON.stringify({
        update_id: 105,
        callback_query: { id: 'cb-cancel-1', from: { id: 10001 }, message: { message_id: 102, chat: { id: 10001 } }, data: cancelData },
      }),
    });
    assert.equal(
      (await loadState(h.env, false)).subscriptions.some((s) => s.name === 'iCloud+ 200GB'),
      false,
    );

    // Telegram chat history is isolated from Web listChats()
    assert.equal((await listChats(h.env)).length, 0);

    // /new clears Telegram history
    await h.request('/api/integrations/telegram/webhook', {
      method: 'POST',
      headers: { 'x-telegram-bot-api-secret-token': secret },
      body: JSON.stringify({ update_id: 106, message: { message_id: 4, chat: { id: 10001 }, text: '/new' } }),
    });
  } finally {
    restore();
  }
});
