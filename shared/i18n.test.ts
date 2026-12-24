import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import { LOCALES, TRANSLATED_LOCALES, fallbackChain, isLocale, locale, matchLocale, t } from './i18n.ts';

const LOCALE_DIR = new URL('./locales/', import.meta.url);

test('SubPulse ships with English and Simplified Chinese locales only', () => {
  const codes = LOCALES.map((l) => l.code);
  assert.deepEqual(codes, ['en', 'zh-CN']);
  assert.ok(isLocale('en'));
  assert.ok(isLocale('zh-CN'));
  assert.equal(isLocale('ja'), false);
  assert.ok(existsSync(new URL('../app/public/flags/us.png', import.meta.url)));
  assert.ok(existsSync(new URL('../app/public/flags/cn.png', import.meta.url)));
});

test('fallback chains resolve cleanly to the available locale directories', () => {
  assert.deepEqual(fallbackChain('zh-CN'), ['zh-CN', 'en']);
  assert.deepEqual(fallbackChain('en'), ['en']);
  const dirs = readdirSync(LOCALE_DIR, { withFileTypes: true })
    .filter((d) => d.isDirectory())
    .map((d) => d.name)
    .sort();
  assert.deepEqual(TRANSLATED_LOCALES.map((l) => l.code).sort(), dirs);
  assert.deepEqual(dirs, ['en', 'zh-CN']);
  for (const { code } of LOCALES)
    assert.ok(
      fallbackChain(code).some((l) => dirs.includes(l)),
      code,
    );
});

test('browser and Accept-Language preferences map to en or zh-CN', () => {
  assert.equal(matchLocale(['zh-CN']), 'zh-CN');
  assert.equal(matchLocale(['zh-Hans', 'en']), 'zh-CN');
  assert.equal(matchLocale(['zh-TW']), 'zh-CN');
  assert.equal(matchLocale(['en-US']), 'en');
  assert.equal(matchLocale(['en-GB']), 'en');
  assert.equal(matchLocale(['en']), 'en');
  assert.equal(matchLocale(['ja']), 'en');
});

test('Worker requests resolve en and zh-CN locales cleanly', async () => {
  // Worker 打包时 JSON 直接导入；Node 测试里把 JSON 当模块加载
  const hook = registerHooks({
    load(url, ctx, next) {
      if (url.endsWith('.json')) return { format: 'module', source: `export default ${readFileSync(new URL(url), 'utf8')}`, shortCircuit: true };
      return next(url, ctx);
    },
  });
  const { applyLocale, requestLocale, settingsLocale, withLocaleScope } = await import('../worker/i18n.ts');
  hook.deregister();
  const settings = { language: undefined, languageSeen: undefined };
  assert.equal(requestLocale(new Request('https://x.test', { headers: { 'x-locale': 'zh-CN' } }), settings), 'zh-CN');
  assert.equal(requestLocale(new Request('https://x.test', { headers: { 'accept-language': 'zh-CN,zh;q=0.9,en;q=0.8' } }), settings), 'zh-CN');
  assert.equal(requestLocale(new Request('https://x.test', { headers: { 'accept-language': 'en-US,en;q=0.8' } }), settings), 'en');
  assert.equal(settingsLocale({ language: 'zh-CN' }), 'zh-CN');
  withLocaleScope(() => {
    applyLocale('en');
    const en = t('core.bill.m1');
    applyLocale('zh-CN');
    assert.equal(locale(), 'zh-CN');
    assert.notEqual(en, 'core.bill.m1');
    assert.notEqual(t('core.bill.m1'), en);
  });
});
