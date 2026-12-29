import * as fxTotals from './fx-total.ts';
import { metricComponents, fxAmountComponent } from '../scripts/ui-test-components.ts';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { transformSync } from 'oxc-transform-react';
import { DEFAULT_SETTINGS } from './types.ts';
import { FALLBACK_FX, todayIn, addDays, contractFits, contractError } from './billing.ts';
import { TRANSLATED_LOCALES } from './i18n.ts';
import { buildIcs } from '../worker/ics.ts';

const read = (file: string) => readFileSync(new URL(file, import.meta.url), 'utf8').replace(/\r\n/g, '\n');
const copySource = read('../app/src/components/copy.tsx')
  .replace(/^import.*;\n/gm, '')
  .replace(/export function /g, 'function ');
const locale = (loc: string, ns: string) => JSON.parse(read(`./locales/${loc}/${ns}.json`));

type AiElement = { type: string | { name: string }; props: Record<string, any>; children: AiElement[] };
const aiNodes = (node: unknown): AiElement[] => {
  if (Array.isArray(node)) return node.flatMap(aiNodes);
  if (!node || typeof node !== 'object' || !('type' in node)) return [];
  const e = node as AiElement;
  return [e, ...aiNodes(e.children)];
};

test('15. 所有支持语言的合租空状态指向编辑器真实分组及发起选项', () => {
  for (const { code } of TRANSLATED_LOCALES) {
    const editor = locale(code, 'editor');
    const copy = locale(code, 'family').pool.emptyBody;
    assert.ok(copy.includes(editor.group.who), code);
    assert.ok(copy.includes(editor.share.owner), code);
  }
  assert.ok(locale('en', 'family').pool.emptyBody.includes('I host'));
});

test('9/17. 所有语言区分报告全额实付与年度我的份额，并说明日历客户端边界；ICS 仍声明建议周期与相对闹钟', () => {
  const clientTerms: Record<string, string> = {
    en: 'client',
    'zh-CN': '客户端',
    'zh-TW': '用戶端',
    'zh-HK': '用戶端',
    ja: 'アプリ',
    ko: '앱',
    es: 'cliente',
    fr: 'client',
    de: 'Kalenderprogramm',
    'pt-BR': 'aplicativo',
    ru: 'клиента',
    tr: 'uygulamasına',
    id: 'aplikasi',
    vi: 'ứng dụng',
  };
  for (const { code } of TRANSLATED_LOCALES) {
    const report = locale(code, 'report').cash.fullPaidHint;
    const review = locale(code, 'review').spendBasis;
    assert.ok(report && review && report !== review, code);
    if (code === 'en') assert.ok(review.includes('my share'));
    if (code === 'zh-CN') assert.ok(review.includes('我的份额'));
    const intro = locale(code, 'app').ics.intro;
    assert.ok(intro.includes('6'), code);
    assert.ok(intro.includes(clientTerms[code]), code);
  }
  const today = todayIn('UTC');
  const ics = buildIcs(
    {
      subscriptions: [
        {
          id: 's',
          name: 'Plan',
          category: 'Tools',
          tags: [],
          price: 10,
          currency: 'USD',
          cycle: { unit: 'month', every: 1 },
          start: addDays(today, 3),
          status: 'active',
        },
      ],
      methods: [],
      settings: DEFAULT_SETTINGS,
      fx: FALLBACK_FX,
    },
    'https://example.test',
  );
  assert.ok(ics.includes('REFRESH-INTERVAL;VALUE=DURATION:PT6H'));
  assert.ok(ics.includes('DTSTART;VALUE=DATE:'));
  assert.ok(ics.includes('TRIGGER:-P2DT15H'));
  assert.ok(!ics.includes('TRIGGER;VALUE=DATE-TIME'));
});

test('报告损失明细可打开原订阅；四种年度分享在非零且未隐藏时展示损失', async () => {
  const { stopHistory, stopLosses, yearReview } = await import('./metrics.ts');
  const { stopSubscription } = await import('./phases.ts');
  const { cnDate, flow, money } = await import('./format.ts');
  const { flatten, setLocale, t } = await import('./i18n.ts');
  type Element = { type: string; props: Record<string, any>; children: unknown[] };
  const React = {
    createElement(type: string | ((p: any) => unknown), props: Record<string, any> | null, ...children: unknown[]) {
      return typeof type === 'function' ? type({ ...props, children }) : { type, props: props ?? {}, children };
    },
  };
  const load = (file: string, names: string[], deps: Record<string, unknown>) => {
    const source = read(file)
      .replace(/^import [\s\S]*?;\n/gm, '')
      .replace(/export function /g, 'function ');
    const result = transformSync(file, source + '\n' + copySource, { lang: 'tsx', jsx: { runtime: 'classic' }, reactCompiler: false });
    assert.equal(result.fatal, false);
    const components = { ...deps, ...fxTotals, FxAmount: fxAmountComponent(deps.React, 'Amount'), ...metricComponents(deps.React) };
    return new Function(...Object.keys(components), `${result.code}; return { ${names.join(', ')} };`)(...Object.values(components));
  };
  const all = (node: unknown): Element[] => {
    if (Array.isArray(node)) return node.flatMap(all);
    if (!node || typeof node !== 'object' || !('type' in node)) return [];
    const e = node as Element;
    return [e, ...all(e.children)];
  };
  const text = (node: unknown): string => {
    if (Array.isArray(node)) return node.map(text).join('');
    if (node == null || typeof node === 'boolean') return '';
    return typeof node === 'object' ? text((node as Element).children) : String(node);
  };
  const deps = {
    React,
    t,
    money,
    flow,
    cnDate,
    useMemo: (f: () => unknown) => f(),
    useState: (v: unknown) => [v, () => {}],
    stopHistory,
    stopLosses,
    tipProps: () => ({}),
    SubIcon: 'SubIcon',
    TailName: 'TailName',
    Amount: 'Amount',
    CardTitle: 'h3',
    CopyImageButton: 'CopyImageButton',
  };
  const { StopsCard } = load('../app/src/views/Report.tsx', ['StopsCard'], deps);
  const { Receipt, Poster, Card, Stars } = load('../app/src/views/Review.tsx', ['Receipt', 'Poster', 'Card', 'Stars'], {
    React,
    t,
    SubIcon: 'SubIcon',
    TailName: 'TailName',
    catColor: () => '#777',
    monthLabel: () => 'October',
    numericDate: (d: string) => d,
    packCircles: () => [],
    location: { host: 'example.test' },
  });
  const today = '2026-10-19';
  const original = {
    id: 'fictional',
    name: 'Fictional Service',
    category: 'tools',
    tags: [],
    price: 31,
    currency: 'USD',
    cycle: { unit: 'month' as const, every: 1 },
    start: '2026-10-05',
    status: 'active' as const,
  };
  const stopped = stopSubscription(original, today, 'terminate', today, 'abuse', { amount: 6 });
  const cancelled = stopSubscription({ ...original, id: 'cancelled' }, today, 'cancel');
  const st = { subscriptions: [stopped, cancelled], methods: [], settings: DEFAULT_SETTINGS, fx: FALLBACK_FX };
  for (const lang of ['en', 'zh-CN']) {
    const messages = {};
    for (const ns of ['common', 'core', 'report', 'review']) flatten(ns, locale(lang, ns), messages);
    setLocale(lang as 'en' | 'zh-CN', [messages]);
    const opened: string[] = [];
    const onOpen = (sub: { id: string }) => opened.push(sub.id);
    const tree = StopsCard({ state: st, today, year: Number(today.slice(0, 4)), onOpen });
    // 汇总之外列损失明细，点一行打开原订阅
    const rows = all(tree).filter((e) => e.props.className === 'stop-row');
    assert.equal(rows.length, stopLosses(st, today).items.length);
    (rows[0].props.onClick as () => void)();
    assert.equal(opened.length, 1);
    // 明细最多先放 5 条，其余折叠成「再看 N 项」
    const many = { ...st, subscriptions: Array.from({ length: 7 }, (_, n) => stopSubscription({ ...original, id: `many-${n}` }, today, 'terminate')) };
    const manyTree = StopsCard({ state: many, today, year: Number(today.slice(0, 4)), onOpen });
    assert.equal(all(manyTree).filter((e) => e.props.className === 'stop-row').length, 5);
    assert.ok(text(manyTree).includes(t('report.checkup.more', { count: 2 })));
    assert.ok(text(tree).includes(t('report.stops.loss')));
    assert.ok(text(tree).includes(t('report.stops.cancel')));
    assert.ok(text(tree).includes(t('core.stop.terminate')));
    const empty = StopsCard({ state: { ...st, subscriptions: [] }, today, year: Number(today.slice(0, 4)), onOpen });
    assert.ok(text(empty).includes(t('report.stops.loss')));
    assert.ok(!text(empty).includes(t('report.stops.cancel')));
    // 次数算全部停用，不只是有未退款损失的：只有一次无损失的我取消也要显示
    // 9 月 5 日开始的月付在 10 月 4 日（当期最后一天）取消，没有损失
    const noLoss = { ...st, subscriptions: [stopSubscription({ ...original, id: 'no-loss', start: '2026-09-05' }, '2026-10-04', 'cancel')] };
    const onlyCancel = StopsCard({ state: noLoss, today, year: Number(today.slice(0, 4)), onOpen });
    assert.equal(stopLosses(noLoss, today).items.length, 0);
    assert.ok(text(onlyCancel).includes(t('report.stops.cancel')));
    const unknown = stopSubscription({ ...original, currency: 'XYZ' }, today, 'terminate');
    const unknownTree = StopsCard({ state: { ...st, subscriptions: [unknown] }, today, year: Number(today.slice(0, 4)), onOpen });
    assert.ok(text(unknownTree).includes(fxTotals.totalNote(stopLosses({ ...st, subscriptions: [unknown] }, today).partial)));
    const r = yearReview(st, today);
    const ctx = {
      r,
      year: '2026',
      name: 'Alex',
      whose: 'Alex',
      ongoing: true,
      m: (n: number, part?: fxTotals.FxTotal) => (part?.incomplete ? fxTotals.formatTotal(part, 'USD', { direction: 1 }) : flow(n, 'USD')),
      pct: () => '50%',
      byMethod: [],
      tip: 'Tip',
      today,
      mrr: 0,
      saved: '',
    };
    for (const style of [Receipt, Poster, Card, Stars]) {
      const line = t('review.stopLoss', { amount: flow(-26, 'USD') });
      assert.ok(text(style({ ...ctx, hide: false })).includes(line));
      assert.ok(!text(style({ ...ctx, hide: true })).includes(line));
      assert.ok(
        text(style({ ...ctx, r: { ...r, stopLoss: NaN, partial: { ...r.partial, stopLoss: fxTotals.amountTotal(10, 'XYZ', NaN) } }, hide: false })).includes(
          'XYZ',
        ),
      );
      assert.equal(all(style({ ...ctx, r: { ...r, stopLoss: 0 }, hide: false })).filter((e) => e.props.className === 'review-loss').length, 0);
    }
  }
  setLocale('en', []);
});

test('14 种语言统一未退款损失语义，金额标签取代未用天数，预付余值保持独立', () => {
  for (const { code } of TRANSLATED_LOCALES) {
    const core = locale(code, 'core').stop;
    const report = locale(code, 'report');
    const review = locale(code, 'review');
    const detail = locale(code, 'detail').stop;
    assert.equal(report.stops.loss, core.lossTitle, code);
    assert.ok(core.unused.includes(core.lossTitle), code);
    assert.ok(review.stopLoss.toLocaleLowerCase(code).includes(core.lossTitle.toLocaleLowerCase(code)), code);
    assert.ok(core.unrefunded.includes('{money}'), code);
    assert.ok(!core.unrefunded.includes('{days}'), code);
    assert.ok(detail.loss.includes('{money}') && detail.loss.includes('{days}'), code);
    assert.ok(core.fullyRefunded && detail.title, code);
    assert.notEqual(core.unusedTitle, core.lossTitle, code); // 图例只写“未退款”。
  }
  assert.equal(locale('zh-CN', 'report').cash.prepaidSub, '{count} 项已付未用完');
  assert.equal(locale('zh-CN', 'core').stop.lossTitle, '未退款损失');
  assert.equal(locale('en', 'core').stop.lossTitle, 'Unrefunded loss');
});

test('登录与首次设置表单为密码管理器提供同一账号和正确的 autocomplete、无障碍标签', () => {
  const source = read('../app/src/app.tsx');
  const login = source.slice(source.indexOf('function Login('), source.indexOf('function Sidebar('));
  const result = transformSync('Login.tsx', login, { lang: 'tsx', jsx: { runtime: 'classic' }, reactCompiler: false });
  assert.equal(result.fatal, false);
  type Element = { type: string; props: Record<string, any>; children: unknown[] };
  const React = { createElement: (type: string, props: Record<string, any> | null, ...children: unknown[]) => ({ type, props: props ?? {}, children }) };
  const all = (node: unknown): Element[] => {
    if (Array.isArray(node)) return node.flatMap(all);
    if (!node || typeof node !== 'object' || !('type' in node)) return [];
    const e = node as Element;
    return [e, ...all(e.children)];
  };
  for (const needsSetup of [false, true]) {
    let cursor = 0;
    const deps = {
      React,
      useState: (v: unknown) => [cursor++ === 0 ? { needsSetup, passkeys: 1 } : v, () => {}],
      useRef: () => ({ current: undefined }),
      useEffect() {},
      location: { hostname: 'ledger.example.test' },
      window: { PublicKeyCredential: function () {} },
      Icon: 'Icon',
      t: (key: string) => key,
      base: (path: string) => path,
    };
    const Login = new Function(...Object.keys(deps), `${result.code}; return Login;`)(...Object.values(deps));
    const nodes = all(Login({}));
    const username = nodes.find((e) => e.type === 'input' && e.props.name === 'username')!;
    assert.equal(username.props.value, 'owner@ledger.example.test');
    assert.equal(username.props.autoComplete, needsSetup ? 'username' : 'username webauthn');
    // 账号固定，界面上不显示；只读或 display:none 的字段会被 Safari 与密码管理器跳过，账号密码存不成一条
    assert.equal(username.props.readOnly, undefined);
    assert.equal(username.props.className, 'login-account');
    assert.equal(username.props.tabIndex, -1);
    assert.equal(username.props['aria-hidden'], 'true');
    assert.equal(username.props['aria-label'], 'app.login.username');
    const password = nodes.find((e) => e.type === 'input' && e.props.name === 'password')!;
    assert.equal(password.props.type, 'password');
    assert.equal(password.props.autoComplete, needsSetup ? 'new-password' : 'current-password webauthn');
    assert.equal(password.props['aria-label'], needsSetup ? 'app.login.newPassword' : 'app.login.password');
    for (const { code } of TRANSLATED_LOCALES) assert.ok(locale(code, 'app').login.username, code);
  }
  assert.ok(login.includes('autofill.current?.();')); // 密码提交和 Passkey 按钮共用 go() 的同步取消
  assert.ok(login.includes('return stop;')); // 卸载时清理条件式请求
  // 只有被点的按钮显示「验证中」
  assert.ok(login.includes("busy === 'password' ? t('app.login.verifying')"));
  assert.ok(login.includes("busy === 'passkey' ? t('app.login.verifying')"));
  // 按钮登录带 mode=button，服务端据此列出已绑定凭据；条件式请求不带
  assert.ok(read('../app/src/auth.ts').includes("useBrowserAutofill ? '' : '?mode=button'"));
  const css = read('../app/src/styles.css');
  const rule = (sel: string) => css.match(new RegExp(`\\n${sel.replace(/[.*]/g, '\\$&')} \\{([^}]*)\\}`))?.[1] ?? '';
  // 登录页输入框与按钮同高
  assert.match(rule('.login-card .btn'), /height: \d+px/);
  assert.equal(rule('.login-card input').match(/height: (\w+)/)?.[1], rule('.login-card .btn').match(/height: (\w+)/)?.[1]);
});

test('编辑器图标行：网址 / emoji 在行内直接输入，上传在后，实际图标固定在最右，不再展开第二行', () => {
  const css = read('../app/src/styles.css');
  assert.match(css, /\.icon-field \.icon-actions > input \{\s*flex: 1 1 0;/);
  assert.doesNotMatch(css, /\.icon-field \{\s*flex-wrap: wrap/);
  const field = read('../app/src/views/editor/Sections.tsx');
  const icon = field.slice(field.indexOf('function IconField'), field.indexOf('function IconField') + 2500);
  assert.match(icon, /<span className="cell-r icon-actions">\s*\{\/\*[^]*?\*\/\}\s*<LinkInput\s/);
  assert.ok(icon.indexOf('<SubIcon') > icon.lastIndexOf('chip-btn'), '图标在上传、清除按钮之后');
  assert.doesNotMatch(icon, /setLink|icon-input/);
});

test('编辑器「账单与缴费」：收在更多选项的续费规则组，和「付费方式」一样用小号胶囊切换', () => {
  const field = read('../app/src/views/editor/Sections.tsx');
  const more = field.slice(field.indexOf('export function MoreFields'));
  assert.match(more, /<Cell label=\{t\('editor\.field\.settlement'\)\}>\s*<Seg\s+small/);
  assert.doesNotMatch(field.slice(0, field.indexOf('export function MoreFields')), /editor\.field\.settlement/);
});

test('编辑器合同期：独立成组，期限选项与订阅周期菜单一致（去掉每周与买断）并可自定义', () => {
  const field = read('../app/src/views/editor/Sections.tsx');
  assert.match(field, /const CONTRACT_TERMS = RENEW_CYCLES\.filter\(\(\[, c\]\) => c\.unit === 'month' \|\| c\.unit === 'year'\)/);
  assert.match(field, /<Group title=\{t\('core\.contract\.title'\)\}>/);
  assert.match(field, /\{ value: 'custom', label: cycleName\('custom'\) \}/);
  // 合同期不再塞在续费规则组里
  const renewal = field.slice(field.indexOf("<Group title={t('core.renewal.title')}"));
  assert.ok(renewal.indexOf('<ContractFields') > renewal.indexOf('</Group>'));
});

test('钱包 Logo 与头像：图片链接行内输入，实际图标固定在最右，不再点「链接」展开一行', () => {
  const css = read('../app/src/styles.css');
  assert.match(css, /\.logo-field \.cell-r > input:not\(\[type='file'\]\) \{\s*flex: 1 1 0;/);
  for (const file of ['../app/src/views/Wallet.tsx', '../app/src/views/Settings.tsx']) {
    const src = read(file);
    assert.doesNotMatch(src, /setLink|linkBtn/, file);
    assert.match(src, /<span className="cell-r">\s*<LinkInput\s/, file);
    const row = src.slice(src.indexOf('<div className="cell logo-field">'));
    assert.match(row, /onPaste=\{remote\.onPaste\}/, `${file}：粘贴在线图片链接走后端转存本地`);
    const preview = row.search(/<MethodMark|className="avatar-preview"/);
    assert.ok(preview > row.indexOf("t('wallet.logo.clear')"), `${file}：图标在上传、清除按钮之后`);
  }
});

test('上传头像的空链接框未编辑时失焦保留头像，编辑链接与清除仍生效', () => {
  const source = read('../app/src/views/Settings.tsx').split('export function AvatarField')[1];
  const result = transformSync('AvatarField.tsx', `function AvatarField${source}`, { lang: 'tsx', jsx: { runtime: 'classic' }, reactCompiler: false });
  assert.equal(result.fatal, false);
  const React = { Fragment: 'fragment', createElement: (type: unknown, props: unknown, ...children: unknown[]) => ({ type, props, children }) };
  for (const avatar of [undefined, 'data:image/webp;base64,AAAA', 'https://example.test/avatar.png']) {
    for (const edit of [undefined, '', ' https://example.test/new.png ']) {
      const states: unknown[] = [];
      let cursor = 0;
      const changes: unknown[] = [];
      const useState = (initial: unknown) => {
        const i = cursor++;
        if (!(i in states)) states[i] = initial;
        return [states[i], (v: unknown) => (states[i] = v)];
      };
      const AvatarField = new Function(
        'React',
        'useState',
        'useRef',
        't',
        'base',
        'avatarOf',
        'LinkInput',
        'ClearablePreview',
        'compressSiteAvatar',
        'useRemoteImagePaste',
        `${result.code}; return AvatarField;`,
      )(
        React,
        useState,
        () => ({ current: null }),
        (k: string) => k,
        (v: unknown) => v,
        (v: { avatar?: string }) => v.avatar,
        'input',
        'ClearablePreview',
        async () => '',
        () => ({ busy: false, cancel: () => {}, onPaste: () => {}, runFile: async () => {} }),
      );
      const render = () => {
        cursor = 0;
        return aiNodes(AvatarField({ avatar, onChange: (v: unknown) => changes.push(v) }));
      };
      let nodes = render();
      let input = nodes.find((n) => n.type === 'input' && n.props['aria-label'] === 'wallet.logo.link')!;
      // 空着时不显示「https://」占位，免得看着像已经填了内容
      assert.equal(input.props.placeholder, undefined);
      if (edit !== undefined) {
        input.props.onChange({ target: { value: edit } });
        nodes = render();
        input = nodes.find((n) => n.type === 'input' && n.props['aria-label'] === 'wallet.logo.link')!;
      }
      input.props.onBlur();
      const initial = avatar?.startsWith('data:') ? '' : (avatar ?? '');
      assert.deepEqual(changes, edit === undefined || edit.trim() === initial ? [] : [edit.trim() || null]);
      // 只有上传的图片才在预览上给 ×；链接和默认图标没有
      const preview = nodes.find((n) => n.type === 'ClearablePreview')!;
      assert.equal(typeof preview.props.onClear, avatar?.startsWith('data:') ? 'function' : 'undefined');
      if (avatar?.startsWith('data:')) {
        changes.length = 0;
        preview.props.onClear();
        assert.deepEqual(changes, [null]);
      }
    }
  }
});

test('自定义合同切换月年单位保留可用数值，并限制目标单位范围', () => {
  const source = read('../app/src/views/editor/Sections.tsx').split('const CONTRACT_TERMS =')[1];
  const result = transformSync('ContractFields.tsx', `const CONTRACT_TERMS =${source}`, { lang: 'tsx', jsx: { runtime: 'classic' }, reactCompiler: false });
  assert.equal(result.fatal, false);
  const React = { Fragment: 'fragment', createElement: (type: unknown, props: unknown, ...children: unknown[]) => ({ type, props, children }) };
  const deps = {
    React,
    useState: () => [true, () => {}],
    RENEW_CYCLES: [],
    contractFits,
    t: (k: string) => k,
    cycleName: (k: string) => k,
    Group: 'Group',
    Cell: 'Cell',
    Picker: 'Picker',
    Stepper: 'Stepper',
    DatePicker: 'DatePicker',
    Toggle: 'Toggle',
  };
  const ContractFields = new Function(...Object.keys(deps), `${result.code}; return ContractFields;`)(...Object.values(deps));
  for (const [unit, every, next, expected] of [
    ['month', 120, 'year', 100],
    ['month', 1200, 'year', 100],
    ['month', 18, 'year', 18],
    ['year', 100, 'month', 100],
  ] as const) {
    let saved: any;
    const f = { cycle: { unit: 'month', every: 1 }, contract: { start: '2026-01-01', term: { unit, every } } };
    const nodes = aiNodes(ContractFields({ f, today: '2026-11-19', up: (v: unknown) => (saved = v) }));
    nodes.find((n) => n.type === 'Picker' && n.props.ariaLabel === 'editor.unit.label')!.props.onChange(next);
    assert.deepEqual(saved.contract.term, { unit: next, every: expected });
    assert.equal(contractError(saved.contract, f.cycle as any), undefined);
  }
});

test('所有类型的支付方式均可编辑与设置余额，概览钱包卡片同步展示带余额的非余额类卡', () => {
  const wallet = read('../app/src/views/Wallet.tsx');
  const editor = wallet.slice(wallet.indexOf('function MethodEditor'), wallet.indexOf('function LogoField'));
  assert.doesNotMatch(editor, /\{balanceKind && \(\s*<Group title=\{t\('wallet\.editor\.balanceGroup'\)/);
  assert.match(editor, /<Group title=\{t\('wallet\.editor\.balanceGroup'\)\} foot=\{balanceFoot\}>/);
  assert.match(editor, /const balanceFoot =\s*f\.balance != null/);
  const sheet = wallet.slice(wallet.indexOf('function MethodSheet'), wallet.indexOf('function calibrationNote'));
  assert.doesNotMatch(sheet, /\{\(r \|\| BALANCE_KINDS\.includes\(m\.kind\)\) &&/);
  assert.match(sheet, /onClick=\{onTopup\}/);

  const overview = read('../app/src/views/Overview.tsx');
  const brief = overview.slice(overview.indexOf('function WalletBrief'), overview.indexOf('function Tips'));
  assert.match(brief, /m\.balance != null \|\| BALANCE_KINDS\.includes\(m\.kind\)/);
});

test('Google Play 搜索结果不自动写入 App Store 的提前 1 天取消规则', () => {
  const form = read('../app/src/views/editor/Form.tsx');
  assert.match(form, /isNew && h\.source !== 'googleplay' && f\.cancelLeadDays == null \? \{ cancelLeadDays: 1 \}/);
});

test('钱包详情与编辑：所有类型显示官网/充值页，切换类型清理不适用字段，充值弹窗读取最新状态并支持编辑记录', () => {
  const wallet = read('../app/src/views/Wallet.tsx');
  const sheet = wallet.slice(wallet.indexOf('function MethodSheet'), wallet.indexOf('function calibrationNote'));
  assert.doesNotMatch(sheet, /m\.url && !BALANCE_KINDS\.includes\(m\.kind\)/);
  assert.match(sheet, /wallet\.sheet\.goTopup/);
  assert.doesNotMatch(wallet, /useState<\{ m: PaymentMethod; current: number \} \| null>/);
  const editor = wallet.slice(wallet.indexOf('function MethodEditor'), wallet.indexOf('function LogoField'));
  assert.match(editor, /brandOf\(\{ kind: k \}\) \? \{ logo: undefined, logoWide: undefined \}/);
  assert.match(editor, /ColorPop/);
  assert.match(editor, /min=\{minExpires\}/);
  assert.match(editor, /lowAlertOptions/);
});

test('详情页子弹窗：用量读数列表可点编辑、扣款补差支持实扣与失败禁用拆分、转卖支持编辑关联来源及子订阅入口、失效权益可解锁', () => {
  const meters = read('../app/src/views/detail/Meters.tsx');
  assert.match(meters, /dt-meters-records/);
  assert.match(meters, /setReading\(\{ id: r\.reading\.id \}\)/);

  const pay = read('../app/src/views/PaymentSheet.tsx');
  assert.match(pay, /kind === 'charge' \|\| kind === 'refund' \|\| kind === 'adjust'/);
  assert.match(pay, /if \(k === 'failed'\) setSplit\(null\)/);
  assert.match(pay, /kind !== 'failed' \?/);
  assert.match(pay, /selected\.has\(b\.date\) \|\|/);

  const resale = read('../app/src/components/ResaleSheet.tsx');
  assert.match(resale, /perk:\$\{p\.id\}/);
  assert.match(resale, /sub:\$\{c\.id\}/);
  const bundleCard = read('../app/src/views/detail/BundleCard.tsx');
  assert.match(bundleCard, /onResale &&/);

  const perk = read('../app/src/components/PerkSheet.tsx');
  assert.match(perk, /const isLinked = !!linkedSub;/);
  assert.match(perk, /\['lt', \{ unit: 'lifetime', every: 1 \}\]/);
});

test('设置、渠道、分类与安全：收款币种可回跟随本位币、多节点提醒展示自定义天数及不提醒、渠道允许空格、分类支持自动与自定义颜色、ICS 支持停用', () => {
  const settings = read('../app/src/views/Settings.tsx');
  assert.match(settings, /emptyLabel=\{t\('settings\.books\.collectFollowBase'\)\}/);
  assert.match(settings, /collectCurrency: c \|\| undefined/);
  assert.match(settings, /REMIND_SCHEDULE_NODES, \.\.\.\(s\.remindSchedule \?\? \[\]\)/);
  assert.match(settings, /remindSchedule: \[\]/);
  assert.match(settings, /disableIcs/);

  const channels = read('../app/src/views/Channels.tsx');
  assert.doesNotMatch(channels, /value\.trim\(\)\s*\}\s*\}\)/);
  assert.match(channels, /const cleaned = \(ch: Channel\)/);

  const cats = read('../app/src/views/Categories.tsx');
  assert.match(cats, /useState<string \| undefined>\(cat \? cat\.icon : 'tag'\)/);
  assert.match(cats, /ColorPop/);
  assert.match(cats, /setColor\(undefined\)/);

  const security = read('../app/src/views/Security.tsx');
  assert.match(security, /1, 2, 3, 5, 10, 20, \.\.\.\(max >= 1 \? \[max\] : \[\]\)/);
});
