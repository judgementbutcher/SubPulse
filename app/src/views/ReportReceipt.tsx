import { useState, type Ref } from 'react';
import { addDays, addMonths } from '../../../shared/billing.ts';
import { cnDateFull, monthLabel, numericDate } from '../../../shared/format.ts';
import { formatTotal, totalNote, type FxTotal } from '../../../shared/fx-total.ts';
import { t } from '../../../shared/i18n.ts';
import { spendReceipt, type ReceiptPeriod } from '../../../shared/scope-report.ts';
import type { AppState, Subscription } from '../../../shared/types.ts';
import { DatePicker } from '../components/DatePicker.tsx';
import { Icon } from '../components/icons.tsx';
import { Seg } from '../components/inputs.tsx';
import { Picker } from '../components/Picker.tsx';
import { IconButton } from '../components/ui.tsx';
import './report-receipt.css';

export function ReportReceipt({
  state,
  today,
  pick,
  masked,
  onMaskedChange,
  onOpen,
  captureRef,
}: {
  state: AppState;
  today: string;
  pick: string;
  masked: boolean;
  onMaskedChange: (masked: boolean) => void;
  onOpen: (s: Subscription) => void;
  captureRef: Ref<HTMLDivElement>;
}) {
  const base = state.settings.baseCurrency;
  const [mode, setMode] = useState<Exclude<ReceiptPeriod, 'all'>>('month');
  const [selected, setSelected] = useState(today);
  const period = pick === 'all' ? 'all' : mode;
  // Preserve the selected month and day, clamping Feb 29 in shorter years.
  const date = pick === 'all' ? today : addMonths(selected, (Number(pick) - Number(selected.slice(0, 4))) * 12);
  const month = date.slice(0, 7);
  const shift = (n: number) => (period === 'day' ? addDays(date, n) : addMonths(date, n));
  const bill = spendReceipt(state, today, period, date);
  const amount = (total: FxTotal, main?: boolean) => (masked ? '•••••' : formatTotal(total, base, { direction: -1, main }));
  const main = amount(bill.total, true);
  const range = bill.from === bill.to ? cnDateFull(bill.from) : [bill.from, bill.to].map((day) => numericDate(day, { year: true })).join(' – ');
  const step = (n: number) => (
    <IconButton
      aria-label={t(n < 0 ? 'report.receipt.prev' : 'report.receipt.next')}
      disabled={!shift(n).startsWith(pick + '-')}
      onClick={() => setSelected(shift(n))}
    >
      <Icon name={n < 0 ? 'left' : 'right'} />
    </IconButton>
  );
  return (
    <div className="report-receipt">
      {period !== 'all' && (
        <div className="receipt-controls">
          <Seg
            value={mode}
            onChange={setMode}
            options={[
              ['day', t('report.receipt.day')],
              ['month', t('report.receipt.month')],
              ['year', t('report.receipt.year')],
            ]}
          />
          {period !== 'year' && (
            <div className="receipt-step">
              {step(-1)}
              {period === 'day' ? (
                <DatePicker
                  compact
                  value={date}
                  min={pick + '-01-01'}
                  max={pick + '-12-31'}
                  onChange={(d) => d && setSelected(d)}
                  ariaLabel={t('report.receipt.range')}
                />
              ) : (
                <Picker
                  variant="btn"
                  value={month}
                  search={false}
                  ariaLabel={t('report.receipt.range')}
                  onChange={(m) => setSelected(addMonths(date, Number(m.slice(5)) - Number(month.slice(5))))}
                  options={Array.from({ length: 12 }, (_, i) => {
                    const value = pick + '-' + String(i + 1).padStart(2, '0');
                    return { value, label: monthLabel(value, { long: true }) };
                  })}
                />
              )}
              {step(1)}
            </div>
          )}
        </div>
      )}
      <div ref={captureRef} className="receipt-sheet">
        <article className="receipt-paper">
          <h2>{t(`report.receipt.title.${period}`)}</h2>
          <div className="receipt-brand">SUBPULSE</div>
          <div className="receipt-row">
            <span className="receipt-label">{t('report.receipt.range')}</span>
            <span>{range}</span>
          </div>
          <div className="receipt-row">
            <span className="receipt-label">{t('report.receipt.generated')}</span>
            <span>{cnDateFull(today)}</span>
          </div>
          <div className="receipt-section receipt-summary" aria-live="polite">
            <div className="receipt-summary-label">{t(bill.to > today ? 'report.receipt.forecast' : 'report.receipt.net')}</div>
            <button
              type="button"
              className="receipt-total"
              data-snapshot-keep
              aria-label={t(masked ? 'report.receipt.show' : 'report.receipt.hide')}
              aria-pressed={masked}
              onClick={() => onMaskedChange(!masked)}
            >
              {main}
            </button>
            <small>{t('report.receipt.basis', { base })}</small>
            {!masked && bill.total.incomplete && <small>{totalNote(bill.total, { direction: -1 })}</small>}
          </div>
          <div className="receipt-section">
            <div className="receipt-row">
              <span className="receipt-label">{t('report.receipt.subs')}</span>
              <span>{bill.subscriptions}</span>
            </div>
            <div className="receipt-row">
              <span className="receipt-label">{t('report.receipt.entries')}</span>
              <span>{bill.count}</span>
            </div>
            <div className="receipt-row">
              <span className="receipt-label">{t('report.receipt.paid')}</span>
              <span>{amount(bill.paid)}</span>
            </div>
            <div className="receipt-row">
              <span className="receipt-label">{t('report.receipt.pending')}</span>
              <span>{amount(bill.pending)}</span>
            </div>
          </div>
          <div className="receipt-section">
            <div className="receipt-row receipt-head">
              <span className="receipt-label">{t('report.receipt.items')}</span>
              <span>{t('report.receipt.amount')}</span>
            </div>
            {!bill.count && <p>{t('report.receipt.empty')}</p>}
            {bill.groups.map((group) => (
              <section key={group.category}>
                <div className="receipt-row receipt-category">
                  <span className="icon-text receipt-label">
                    <Icon name="folder" size={15} />
                    <span className="text-ellipsis">{group.category || t('scope.uncategorized')}</span>
                  </span>
                  <span>{amount(group.total)}</span>
                </div>
                {group.lines.map((line) => (
                  <button type="button" key={line.sub.id} className="receipt-row receipt-item" data-snapshot-keep onClick={() => onOpen(line.sub)}>
                    <span className="receipt-label">
                      <span className="text-ellipsis">{line.sub.name}</span>
                      {line.count > 1 && <small className="receipt-count">×{line.count}</small>}
                    </span>
                    <span>{amount(line.partial)}</span>
                  </button>
                ))}
              </section>
            ))}
          </div>
          <footer className="receipt-section">
            <small>{t('report.receipt.note')}</small>
            <b>SubPulse / {today.slice(0, 7)}</b>
          </footer>
        </article>
      </div>
    </div>
  );
}
