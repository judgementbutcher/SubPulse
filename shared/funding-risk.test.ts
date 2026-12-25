import { test } from 'node:test';
import assert from 'node:assert/strict';
import { DEFAULT_SETTINGS, type AppState } from './types.ts';
import { FALLBACK_FX } from './billing.ts';
import { fundingRisk30Days } from './funding-risk.ts';

const state = (overrides: Partial<AppState> = {}): AppState => ({
  subscriptions: [],
  methods: [],
  settings: { ...DEFAULT_SETTINGS, baseCurrency: 'USD' },
  fx: FALLBACK_FX,
  ...overrides,
});

test('30-day funding risk detects a tracked method shortfall while keeping other balances separate', () => {
  const result = fundingRisk30Days(
    state({
      methods: [
        { id: 'wallet', name: 'Wallet', kind: 'balance', currency: 'USD', balance: 8, balanceAsOf: '2026-06-01' },
        { id: 'reserve', name: 'Reserve', kind: 'balance', currency: 'EUR', balance: 100, balanceAsOf: '2026-06-01' },
      ],
      subscriptions: [
        {
          id: 'sub',
          name: 'Service',
          category: 'Tools',
          tags: [],
          price: 10,
          currency: 'USD',
          cycle: { unit: 'month', every: 1 },
          start: '2026-06-15',
          status: 'active',
          methodId: 'wallet',
        },
      ],
    }),
    '2026-06-10',
  );
  assert.equal(result.shortfalls.length, 1);
  assert.equal(result.shortfalls[0].method.id, 'wallet');
  assert.equal(result.shortfalls[0].shortfall?.date, '2026-06-15');
  assert.equal(result.projected.value, 10);
});

test('unknown conversion is surfaced separately from a definite balance shortfall', () => {
  const result = fundingRisk30Days(
    state({
      methods: [{ id: 'wallet', name: 'Wallet', kind: 'balance', currency: 'USD', balance: 100, balanceAsOf: '2026-06-01' }],
      subscriptions: [
        {
          id: 'sub',
          name: 'Unpriced',
          category: 'Tools',
          tags: [],
          price: 5,
          currency: 'XYZ',
          cycle: { unit: 'month', every: 1 },
          start: '2026-06-15',
          status: 'active',
          methodId: 'wallet',
        },
      ],
    }),
    '2026-06-10',
  );
  assert.equal(result.shortfalls.length, 0);
  assert.equal(result.unknownFx.length, 1);
  assert.equal(result.unknownFx[0].unknown?.date, '2026-06-15');
  assert.equal(result.projected.incomplete, true);
});

test('out-of-window charges do not create a 30-day shortfall', () => {
  const result = fundingRisk30Days(
    state({
      methods: [{ id: 'wallet', name: 'Wallet', kind: 'balance', currency: 'USD', balance: 1, balanceAsOf: '2026-06-01' }],
      subscriptions: [
        {
          id: 'sub',
          name: 'Later',
          category: 'Tools',
          tags: [],
          price: 50,
          currency: 'USD',
          cycle: { unit: 'month', every: 1 },
          start: '2026-07-20',
          status: 'active',
          methodId: 'wallet',
        },
      ],
    }),
    '2026-06-10',
  );
  assert.equal(result.shortfalls.length, 0);
  assert.equal(result.projected.value, 0);
});

test('inclusive 30-day window counts unlinked charges on day 30 but excludes day 31', () => {
  const result = fundingRisk30Days(
    state({
      subscriptions: ['2026-06-01', '2026-06-30', '2026-07-01'].map((start) => ({
        id: start,
        name: 'Unlinked',
        category: 'Tools',
        tags: [],
        price: 9,
        currency: 'USD',
        cycle: { unit: 'year', every: 1 },
        start,
        status: 'active',
      })),
    }),
    '2026-06-01',
  );
  assert.equal(result.until, '2026-06-30');
  assert.equal(result.projected.value, 18);
  assert.equal(result.untrackedCharges, 2);
});
