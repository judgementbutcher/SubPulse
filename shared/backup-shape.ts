export const BACKUP_FORMAT = 'subpulse-backup';
export const MAX_ACCEPTED_VERSION = 6;

export function isKnownBackupFormat(format: unknown): boolean {
  return format === undefined || format === BACKUP_FORMAT || format === 'calends-backup' || format === 'subscription-ledger-backup';
}

// Both the browser preview and the restore endpoint must reject ambiguous row counts.
function record(value: unknown): value is Record<string, unknown> {
  return !!value && typeof value === 'object' && !Array.isArray(value);
}

function uniqueRows(rows: unknown, key: string, valid: (row: Record<string, unknown>) => boolean) {
  if (!Array.isArray(rows)) return false;
  const seen = new Set<string>();
  for (const row of rows) {
    if (!record(row)) return false;
    const id = row[key];
    if (typeof id !== 'string' || !id.trim() || seen.has(id) || !valid(row)) return false;
    seen.add(id);
  }
  return true;
}

function rates(value: unknown) {
  return record(value) && Object.values(value).every((r) => typeof r === 'number' && Number.isFinite(r) && r > 0);
}

export function hasBackupShape(value: unknown): boolean {
  if (!record(value)) return false;
  const named = (row: Record<string, unknown>) => typeof row.name === 'string' && !!row.name.trim();
  return (
    (value.exportedAt === undefined || typeof value.exportedAt === 'string') &&
    (value.version === undefined || (typeof value.version === 'number' && Number.isSafeInteger(value.version) && value.version > 0)) &&
    uniqueRows(value.subscriptions, 'id', named) &&
    (value.methods === undefined || uniqueRows(value.methods, 'id', named)) &&
    (value.people === undefined || uniqueRows(value.people, 'id', named)) &&
    (value.settings === undefined || record(value.settings)) &&
    (value.fx === undefined || (record(value.fx) && rates(value.fx.rates))) &&
    (value.fxDaily === undefined || uniqueRows(value.fxDaily, 'date', (day) => typeof day.source === 'string' && rates(day.rates)))
  );
}
