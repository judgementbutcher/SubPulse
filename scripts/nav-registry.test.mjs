// 导航对照：侧栏、手机底栏与「更多」、命令面板、设置里的模块列表、路由、快捷键与启动页各自显示什么。
// 从渲染结果与浏览器接口观察，不依赖 app.tsx 内部怎样组织这些列表。
import assert from 'node:assert/strict';
import { after, test } from 'node:test';
import { FALLBACK_FX } from '../shared/billing.ts';
import { DEFAULT_SETTINGS } from '../shared/types.ts';
import { loadApp } from './nav-harness.mjs';

const t = await loadApp();
after(() => setImmediate(() => process.exit()));

const ALL = ['overview', 'list', 'calendar', 'report', 'wallet', 'family', 'assistant'];
const NAMES = ['Overview', 'Subscriptions', 'Calendar', 'Reports', 'Wallet', 'Shared plans', 'Assistant'];
const SHORT = { list: 'Subs', family: 'Shared', assistant: 'Assistant' };

const sub = {
  id: 'fictional',
  name: 'Fictional plan',
  category: 'tools',
  tags: [],
  price: 20,
  currency: 'USD',
  start: '2026-01-01',
  status: 'active',
  cycle: { unit: 'month', every: 1 },
};

function setup(route, { settings = {}, readonly = false, narrow = false, wide = false } = {}) {
  t.states = new Map();
  t.history.length = 0;
  t.saved.length = 0;
  t.narrow = narrow;
  t.wide = wide;
  sessionStorage.clear();
  location.search = '';
  location.pathname = `/${route}`;
  t.state = { subscriptions: [sub], methods: [], categories: [], events: [], settings: { ...DEFAULT_SETTINGS, ...settings }, fx: FALLBACK_FX, readonly };
}

/** 渲染两遍：第一遍让按需加载的页面开始加载，第二遍拿到内容 */
async function render() {
  t.render();
  await new Promise((r) => setTimeout(r, 0));
  return t.render();
}
const page = async (route, opts) => {
  setup(route, opts);
  return render();
};

const text = (html) =>
  html
    .replace(/<svg[\s\S]*?<\/svg>/g, '')
    .replace(/<[^>]+>/g, '|')
    .split('|')
    .filter(Boolean);
const links = (html, cls) =>
  [...html.matchAll(new RegExp(`<a[^>]*class="${cls}( [^"]*)?"[^>]*href="/([^"]*)"[^>]*>([\\s\\S]*?)</a>`, 'g'))].map((m) => ({
    path: m[2],
    on: /\b(active|on)\b/.test(m[1] ?? ''),
    label: text(m[3])[0],
  }));
const aside = (html) => html.split('<aside')[1].split('</aside>')[0];
const sidebar = (html) => links(aside(html), 'side-item');
const paths = (items) => items.map((x) => x.path);
const active = (items) => items.filter((x) => x.on).map((x) => x.path);
const dock = (html) => links(html, 'tab');
const arc = (html) => links(html, 'arc-item');

/** 运行 App 的副作用并返回它们装上的按键处理 */
function runEffects() {
  t.listeners.length = 0;
  for (const fn of t.effects) fn();
  return t.listeners.filter((l) => l.target === 'document' && l.type === 'keydown').map((l) => l.fn);
}
function press(key, mods = {}) {
  const handlers = runEffects();
  const event = { key, keyCode: 0, defaultPrevented: false, target: { closest: () => null, ownerDocument: document }, preventDefault() {}, ...mods };
  t.history.length = 0;
  for (const fn of handlers) fn(event);
}
async function palette(opts) {
  await page('overview', opts);
  press('k', { metaKey: true });
  const html = await render();
  const list = html.split('class="palette-list">')[1].split('</div></div></div>')[0];
  return [...list.matchAll(/<button class="pal-item[^"]*">([\s\S]*?)<\/button>/g)].map((m) => text(m[1]).join(' / '));
}
async function settingsRows(opts) {
  const html = await page('settings', opts);
  const group = html.slice(html.indexOf('>Sidebar<'), html.indexOf('>Look ahead<'));
  return group
    .split(/(?=<div[^>]*class="cell)/)
    .slice(1, -1)
    .map((row) => ({
      label: text(row)[0],
      drag: row.includes('cat-grip'),
      toggle: row.includes('class="toggle"') ? row.includes('data-selected="true"') : undefined,
    }));
}

test('路由：每个地址渲染的页面、传入的数据，以及哪些页面随首屏、哪些按需加载', async () => {
  const cases = [
    ['overview', 'Overview', ['onAdd', 'onOpen', 'sections', 'state', 'today'], true],
    ['list', 'List', ['onAdd', 'onOpen', 'state', 'today'], true],
    ['cat/AI', 'List', ['category', 'onAdd', 'onOpen', 'state', 'today'], true],
    ['calendar', 'Calendar', ['onIcs', 'onOpen', 'state', 'today'], false],
    ['report', 'Report', ['onOpen', 'onReview', 'state', 'today'], true],
    ['wallet', 'Wallet', ['onOpen', 'state', 'today'], false],
    ['family', 'Carpool', ['onOpen', 'state', 'today'], true],
    ['family/people', 'PeopleView', ['onOpen', 'state', 'today'], true],
    ['assistant', 'Assistant', ['onOpen', 'state', 'switcher', 'today'], false],
  ];
  for (const [route, name, props, eager] of cases) {
    setup(route);
    const first = t.render();
    assert.equal(first.includes(`data-name="${name}"`), eager, `${route}: ${eager ? 'eager' : 'lazy'}`);
    await render();
    assert.deepEqual(Object.keys(t.views), [name], route);
    assert.deepEqual(Object.keys(t.views[name]).sort(), props, route);
    const got = t.views[name];
    if (got.state) assert.equal(got.state, t.state);
    if (got.today) assert.equal(got.today, '2026-06-15');
    if (route === 'cat/AI') assert.equal(got.category, 'AI');
  }
  assert.ok((await page('settings')).includes('>Sidebar<'));
});

test('路由：只读时的回退与隐藏页面', async () => {
  for (const route of ['assistant', 'settings', 'login', '']) {
    const html = await page(route, { readonly: true });
    assert.deepEqual(Object.keys(t.views), [], route);
    assert.ok(!html.includes('>Look ahead<'), route);
  }
  await page('family/people', { readonly: true });
  assert.deepEqual(Object.keys(t.views), ['Carpool']);
  // 侧栏里藏起来的页面，直接打开地址照样可用
  await page('wallet', { settings: { hiddenNav: ['wallet'] } });
  assert.deepEqual(Object.keys(t.views), ['Wallet']);
  await page('nowhere');
  assert.deepEqual(t.history, [['replace', '/overview']]);
});

test('页面回调接到 App 级弹窗', async () => {
  await page('overview');
  t.views.Overview.onOpen(sub);
  await render();
  assert.equal(t.views.Detail.sub, sub);
  await page('list');
  t.views.List.onAdd();
  await render();
  assert.equal(t.views.Editor.sub.name, '');
  await page('report');
  t.views.Report.onReview(2025);
  await render();
  assert.equal(t.views.Review.year, '2025');
  await page('calendar');
  t.views.Calendar.onIcs();
  assert.ok([...t.states.values()].includes(true));
});

test('桌面侧栏：顺序、隐藏、只读与名称', async () => {
  const nav = async (opts) => sidebar(await page('overview', opts)).filter((x) => x.path !== 'settings');
  assert.deepEqual(
    (await nav()).map((x) => [x.path, x.label]),
    ALL.map((p, i) => [p, NAMES[i]]),
  );
  assert.deepEqual(paths(await nav({ settings: { hiddenNav: ['calendar', 'overview'] } })), ['list', ...ALL.slice(3)]);
  assert.deepEqual(paths(await nav({ settings: { navOrder: ['assistant', 'wallet'] } })), [
    'assistant',
    'wallet',
    ...ALL.filter((p) => p !== 'assistant' && p !== 'wallet'),
  ]);
  const ro = sidebar(await page('overview', { readonly: true }));
  assert.deepEqual(paths(ro), ALL);
  assert.ok(paths(sidebar(await page('overview'))).includes('settings'));
});

test('当前页高亮：桌面', async () => {
  const cases = {
    overview: ['overview'],
    'cat/AI': ['list'],
    'family/people': ['family'],
    assistant: ['assistant'],
    settings: ['settings'],
  };
  for (const [route, want] of Object.entries(cases)) assert.deepEqual(active(sidebar(await page(route))), want, route);
});

async function phone(route, opts = {}) {
  await page(route, { narrow: true, ...opts });
  t.views.Dock.onOpen(true);
  const html = await render();
  return { bar: dock(html), more: arc(html), html };
}

test('手机底栏与「更多」：同序、短名、宽屏全部上底栏', async () => {
  const base = await phone('overview');
  assert.deepEqual(paths(base.bar), ALL.slice(0, 4));
  assert.deepEqual(
    base.bar.map((x) => x.label),
    ['Overview', 'Subs', 'Calendar', 'Reports'],
  );
  assert.deepEqual(paths(base.more), ['settings', 'wallet', 'family', 'assistant']);
  assert.deepEqual(
    base.more.map((x) => x.label),
    ['Settings', 'Wallet', SHORT.family, SHORT.assistant],
  );
  const wide = await phone('overview', { wide: true });
  assert.deepEqual(paths(wide.bar), ALL);
  assert.deepEqual(paths(wide.more), ['settings']);
  const reorder = await phone('overview', { settings: { navOrder: ['assistant', 'wallet'], hiddenNav: ['list'] } });
  assert.deepEqual(paths(reorder.bar), ['assistant', 'wallet', 'overview', 'calendar']);
  const ro = await phone('overview', { readonly: true });
  assert.deepEqual(paths(ro.more), ['wallet', 'family']);
});

test('手机高亮', async () => {
  for (const [route, bar, more] of [
    ['cat/AI', ['list'], []],
    ['family/people', [], ['family']],
    ['assistant', [], ['assistant']],
    ['settings', [], ['settings']],
  ]) {
    const got = await phone(route);
    assert.deepEqual([active(got.bar), active(got.more)], [bar, more], route);
    assert.equal(got.html.includes('dock-more on'), !bar.length, route);
  }
});

test('命令面板：订阅、页面、新建', async () => {
  const pages = (names) => names.map((n) => `${n} / Page`);
  const base = await palette();
  assert.match(base[0], / \/ Fictional plan \/ /);
  assert.deepEqual(base.slice(1), [...pages([...NAMES, 'Settings']), 'New subscription / N']);
  assert.deepEqual((await palette({ readonly: true })).slice(1), pages([...NAMES, 'Settings']));
  const custom = await palette({ settings: { hiddenNav: ['list'], navOrder: ['wallet'] } });
  assert.deepEqual(
    custom.slice(1, -1),
    pages(['Wallet', 'Overview', 'Calendar', 'Reports', 'Shared plans', 'Assistant', 'Settings']),
  );
});

test('设置里的模块列表：全部核心模块按顺序、哪些能隐藏', async () => {
  const names = (rows) => rows.map((r) => r.label);
  const rows = await settingsRows({ settings: { hiddenNav: ['wallet'] } });
  assert.deepEqual(names(rows), [...NAMES, 'Upcoming charges']);
  assert.deepEqual(
    rows.map((r) => r.drag),
    [...ALL.map(() => true), false],
  );
  assert.deepEqual(
    rows.map((r) => r.toggle),
    [undefined, undefined, true, true, false, true, true, true],
  );
  assert.deepEqual(names(await settingsRows({ settings: { navOrder: ['wallet', 'list'] } })).slice(0, 3), ['Wallet', 'Subscriptions', 'Overview']);
});

test('启动页：可选项，以及只有侧栏里可见的页面才生效', async () => {
  await page('settings');
  const start = async (opts) => {
    await page('', opts);
    runEffects();
    return t.history.at(-1);
  };
  assert.deepEqual(await start(), ['replace', '/overview']);
  assert.deepEqual(await start({ settings: { startPage: 'wallet' } }), ['replace', '/wallet']);
  assert.deepEqual(await start({ settings: { startPage: 'wallet', hiddenNav: ['wallet'] } }), ['replace', '/overview']);
  assert.deepEqual(await start({ readonly: true, settings: { startPage: 'assistant' } }), ['replace', '/assistant']);
});

test('数字快捷键只数可见的核心模块', async () => {
  const hit = async (key, opts) => {
    await page('settings', opts);
    press(key);
    return t.history.at(-1)?.[1];
  };
  for (let i = 1; i <= ALL.length; i++) assert.equal(await hit(String(i)), `/${ALL[i - 1]}`, `key ${i}`);
  assert.equal(await hit('1', { settings: { navOrder: ['report'] } }), '/report');
  assert.equal(await hit('3', { settings: { hiddenNav: ['calendar'] } }), '/report');
  assert.equal(await hit('7', { settings: { hiddenNav: ['list', 'calendar'] } }), undefined);
  assert.equal(await hit('7', { readonly: true }), '/assistant');
});
