import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DEFAULT_SETTINGS } from './types.ts';
import { chargesTotal } from './fx-total.ts';
import { FALLBACK_FX, todayIn, chargesBetween, nextCharge, type Subscription } from './billing.ts';

const cases = JSON.parse(readFileSync(new URL('./fixtures/billing-parity.json', import.meta.url), 'utf8')) as Array<{
  name: string;
  today: string;
  incomplete: boolean;
  instant?: string;
  zone?: string;
  from: string;
  to: string;
  subscription: Subscription;
  nextDue: string | null;
  charges: Array<{ date: string; amount: number; currency: string }>;
}>;

test('shared cross-platform billing fixtures match TypeScript results', () => {
  for (const fixture of cases) {
    if (fixture.instant) assert.equal(todayIn(fixture.zone!, Date.parse(fixture.instant)), fixture.today);
    const charges = chargesBetween(fixture.subscription, fixture.from, fixture.to, fixture.today);
    const state = { subscriptions: [fixture.subscription], methods: [], settings: { ...DEFAULT_SETTINGS, baseCurrency: 'USD' }, fx: FALLBACK_FX };
    assert.equal(chargesTotal(state, charges).incomplete, fixture.incomplete, fixture.name);
    assert.equal(nextCharge(fixture.subscription, fixture.today), fixture.nextDue ?? undefined, fixture.name);
    assert.deepEqual(
      charges.map(({ date, amount, currency }) => ({ date, amount, currency })),
      fixture.charges,
      fixture.name,
    );
  }
});
