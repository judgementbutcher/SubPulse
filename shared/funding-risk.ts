import { addDays, cashChargesBetween, chargeSources, isPaidOnDay, runwayFor } from './billing.ts';
import { chargesTotal } from './fx-total.ts';
import type { AppState } from './types.ts';

export function fundingRisk30Days(state: AppState, today: string) {
  const until = addDays(today, 29);
  const charges = state.subscriptions.filter((sub) => !sub.proxy).flatMap((sub) => cashChargesBetween(sub, today, until, today));
  const projected = chargesTotal(state, charges);
  const trackedIds = new Set(state.methods.filter((method) => method.balance != null).map((method) => method.id));
  const untrackedCharges = charges.filter((charge) => {
    if (charge.kind || charge.paidOn || isPaidOnDay(charge, today) || charge.amount <= 0) return false;
    return chargeSources(charge).some(({ methodId, share }) => share > 0 && (!methodId || !trackedIds.has(methodId)));
  }).length;
  const tracked = state.methods.flatMap((method) => {
    const runway = runwayFor(method, state, today, 12);
    if (!runway) return [];
    const forecast = runway.forecast.filter((item) => item.date <= until);
    const unknown = forecast.find((item) => !Number.isFinite(item.amountInMethod));
    const shortfall = runway.shortfall && runway.shortfall.date <= until ? runway.shortfall : undefined;
    return [{ method, unknown, shortfall }].filter((item) => item.unknown || item.shortfall);
  });
  return {
    from: today,
    until,
    projected,
    shortfalls: tracked.filter((item) => item.shortfall),
    unknownFx: tracked.filter((item) => item.unknown),
    untrackedCharges,
  };
}
