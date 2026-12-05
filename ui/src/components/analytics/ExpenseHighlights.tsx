import type { PeriodAnalytics } from '../../types';
import { formatCurrency, formatDate } from '../../utils';

interface ExpenseHighlightsProps {
  analytics: PeriodAnalytics | null;
  loading: boolean;
  onSelectMerchant?: (merchantName: string) => void;
  onSelectDay?: (day: number) => void;
}

export function ExpenseHighlights({ analytics, loading, onSelectMerchant, onSelectDay }: ExpenseHighlightsProps) {
  const largest = analytics?.largestExpense;
  const peak = analytics?.peakExpenseDay;
  const daysCount = analytics?.dailyExpenses?.length ?? 0;
  const zeroDaysCount = analytics?.dailyExpenses
    ? analytics.dailyExpenses.filter((d) => d.amount === 0).length
    : null;
  const dailyAverage = daysCount > 0 && analytics?.monthlyExpense != null
    ? analytics.monthlyExpense / daysCount
    : null;

  const peakDayNumber = peak ? Number(peak.date.slice(8, 10)) : NaN;
  const largestDayNumber = largest ? Number(largest.transactionDate.slice(8, 10)) : NaN;

  const canClickLargest = Boolean(
    largest && ((largest.merchantName && onSelectMerchant) || (!Number.isNaN(largestDayNumber) && onSelectDay))
  );
  const canClickPeak = Boolean(peak && !Number.isNaN(peakDayNumber) && onSelectDay);

  const handleLargestClick = () => {
    if (!largest) return;
    if (largest.merchantName && onSelectMerchant) {
      onSelectMerchant(largest.merchantName);
    } else if (!Number.isNaN(largestDayNumber) && onSelectDay) {
      onSelectDay(largestDayNumber);
    }
  };

  return (
    <section aria-label="Datos destacados" className="surface flex flex-col p-6 sm:p-7">
      <div className="border-b border-line pb-4">
        <p className="eyebrow">Picos del período</p>
        <h2 className="font-display mt-1 text-xl font-semibold">Datos destacados</h2>
      </div>
      {loading ? (
        <p role="status" className="pt-5 text-sm text-muted">Calculando datos destacados...</p>
      ) : largest === undefined || peak === undefined ? (
        <p className="pt-5 text-sm text-muted">Datos destacados no disponibles para este período.</p>
      ) : !largest && !peak ? (
        <p className="pt-5 text-sm text-muted">No hay gastos registrados para destacar en este período.</p>
      ) : (
        <div className="flex flex-1 flex-col justify-between pt-5">
          <div className="grid gap-5 sm:grid-cols-2 sm:divide-x sm:divide-line">
            <div>
              <h3 className="text-xs font-semibold text-muted">Mayor gasto registrado</h3>
              {largest ? (
                canClickLargest ? (
                  <button
                    type="button"
                    onClick={handleLargestClick}
                    aria-label={`Ver mayor gasto: ${largest.merchantName || 'Comercio sin nombre'}`}
                    className="group mt-2 block w-full rounded-xl text-left transition-colors focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-brand"
                  >
                    <p className="font-display font-num text-2xl font-semibold text-ink transition-colors group-hover:text-brand">
                      {formatCurrency(largest.amount)}
                    </p>
                    <p className="mt-1.5 break-words text-sm font-semibold text-brand group-hover:underline">
                      {largest.merchantName || 'Comercio sin nombre'}
                    </p>
                    <p className="mt-0.5 text-xs text-muted">{formatDate(largest.transactionDate)}</p>
                  </button>
                ) : (
                  <>
                    <p className="font-display font-num mt-2 text-2xl font-semibold text-ink">{formatCurrency(largest.amount)}</p>
                    <p className="mt-1.5 break-words text-sm font-semibold text-ink">{largest.merchantName || 'Comercio sin nombre'}</p>
                    <p className="mt-0.5 text-xs text-muted">{formatDate(largest.transactionDate)}</p>
                  </>
                )
              ) : (
                <p className="mt-2 text-sm text-muted">Sin gastos registrados.</p>
              )}
            </div>
            <div className="sm:pl-5">
              <h3 className="text-xs font-semibold text-muted">Día con más gastos registrados</h3>
              {peak ? (
                canClickPeak ? (
                  <button
                    type="button"
                    onClick={() => onSelectDay?.(peakDayNumber)}
                    aria-label={`Ver gastos del día pico ${peak.date.slice(0, 10).split('-').reverse().join('/')}`}
                    className="group mt-2 block w-full rounded-xl text-left transition-colors focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-brand"
                  >
                    <p className="font-display font-num text-2xl font-semibold text-ink transition-colors group-hover:text-brand">
                      {formatCurrency(peak.amount)}
                    </p>
                    <p className="mt-1.5 text-sm font-semibold text-brand group-hover:underline">
                      {peak.date.slice(0, 10).split('-').reverse().join('/')}
                    </p>
                    <p className="mt-0.5 text-xs text-muted">Suma más alta en un día</p>
                  </button>
                ) : (
                  <>
                    <p className="font-display font-num mt-2 text-2xl font-semibold text-ink">{formatCurrency(peak.amount)}</p>
                    <p className="mt-1.5 text-sm font-semibold text-ink">{peak.date.slice(0, 10).split('-').reverse().join('/')}</p>
                    <p className="mt-0.5 text-xs text-muted">Suma más alta en un día</p>
                  </>
                )
              ) : (
                <p className="mt-2 text-sm text-muted">Sin gastos registrados.</p>
              )}
            </div>
          </div>

          {dailyAverage !== null && (
            <div className="mt-4 flex flex-wrap items-baseline justify-between gap-3 border-t border-line pt-3.5">
              <div>
                <h3 className="text-xs font-semibold text-muted">Promedio diario del período</h3>
                {zeroDaysCount !== null && daysCount > 0 && (
                  <p className="font-num mt-0.5 text-xs text-muted">
                    {zeroDaysCount} {zeroDaysCount === 1 ? 'día sin gastos' : 'días sin gastos'} de {daysCount}
                  </p>
                )}
              </div>
              <p className="font-display font-num text-lg font-semibold text-ink sm:text-xl">
                {formatCurrency(dailyAverage)}
              </p>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
