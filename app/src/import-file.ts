import { IMPORT_LIMIT, readImportCsv, type ImportSource } from '../../shared/import-ledger.ts';
import type { PaymentMethod } from '../../shared/types.ts';
import { t } from '../../shared/i18n.ts';

/** CSV import parser (JSON backups use restoreBackup directly). */
export async function readImportFile(file: File, methods: PaymentMethod[], today: string): Promise<ImportSource> {
  if (file.size > IMPORT_LIMIT) throw new Error(t('core.import.tooLarge'));
  if (/\.csv$/i.test(file.name) || file.type === 'text/csv') return readImportCsv(await file.text(), methods, today);
  throw new Error(t('core.import.invalid'));
}
