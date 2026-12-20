import { useState } from 'react';
import { Download, Loader2, Plus } from 'lucide-react';
import type { PaymentChannel, TransactionPageResponse, Transaction } from '../../types';
import type { TransactionFilterParams } from '../../services';
import { api } from '../../services/api';
import { formatExportFilename, getChannelLabel } from '../../utils';
import { ManualTransactionModal } from '../transactions/ManualTransactionModal';
import { TransactionTable, TransactionFilters } from '../transactions';
import { useQueryResource } from '../../hooks/useQueryResource';

const loadPaymentChannels = () => api.getPaymentChannels();

interface TransactionsViewProps {
  selectedTransactionId?: number;
  selectionDisabled?: boolean;
  pageData: TransactionPageResponse | null;
  loading: boolean;
  filters: TransactionFilterParams;
  exportFilters?: TransactionFilterParams;
  onFilterChange: (filters: Partial<TransactionFilterParams>) => void;
  onPageChange: (newPage: number) => void;
  onRetry?: () => void;
  onSelectTransaction: (transaction: Transaction, options?: { edit?: boolean }) => void;
  periodName?: string;
  onCreated?: (transaction: Transaction) => void;
}

export function TransactionsView({
  pageData,
  loading,
  filters,
  exportFilters = filters,
  onFilterChange,
  onPageChange,
  onRetry,
  onSelectTransaction,
  periodName,
  onCreated,
  selectedTransactionId,
  selectionDisabled,
}: TransactionsViewProps) {
  const [manualOpen, setManualOpen] = useState(false);
  const [created, setCreated] = useState<Transaction | null>(null);
  const [isExporting, setIsExporting] = useState(false);
  const [exportError, setExportError] = useState<string | null>(null);
  const { data: paymentChannels, error: channelError, refresh: refreshChannels } = useQueryResource(
    loadPaymentChannels, 'No se pudieron consultar los medios de pago.',
  );
  const availableChannels = new Map<string, Pick<PaymentChannel, 'code' | 'label'>>();
  for (const channel of paymentChannels ?? []) availableChannels.set(channel.code, channel);
  for (const transaction of pageData?.content ?? []) {
    const method = transaction.paymentChannel;
    const code = transaction.channel.trim().toUpperCase();
    if (method) availableChannels.set(method.code, method);
    else if (code && !availableChannels.has(code)) {
      availableChannels.set(code, { code, label: getChannelLabel(transaction.channel) });
    }
  }

  const month = periodName?.match(/^(\d{1,2})\/(\d{4})$/);
  const selectedMonth = month ? new Date(Number(month[2]), Number(month[1]) - 1, 1).toLocaleDateString('es-PE', { month: 'long', year: 'numeric' }) : periodName || 'Mes seleccionado';
  const start = filters.startDate?.slice(0, 10), end = filters.endDate?.slice(0, 10);
  const dateScope = filters.allHistory ? 'Todo el historial' : start && end
    ? start === end ? start.split('-').reverse().join('/') : `${start.split('-').reverse().join('/')} al ${end.split('-').reverse().join('/')}`
    : selectedMonth;

  const handleExportCSV = async () => {
    setIsExporting(true);
    setExportError(null);
    try {
      const blob = await api.exportTransactionsCsv(exportFilters);
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = formatExportFilename(exportFilters, periodName);
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch {
      setExportError('No se pudo exportar el historial completo. Vuelve a pulsar Exportar CSV para reintentar.');
    } finally {
      setIsExporting(false);
    }
  };

  return (
    <div className="space-y-6">


      {manualOpen && <ManualTransactionModal onClose={() => setManualOpen(false)} onCreated={transaction => { setManualOpen(false); setCreated(transaction); onCreated?.(transaction); }} />}
      {created && <p role="status" className="rounded-xl border border-positive/20 bg-positive/5 p-4 text-sm text-ink">Registro manual guardado. Si no aparece, revisa los filtros y la fecha. <button type="button" className="font-semibold text-brand underline" onClick={() => onSelectTransaction(created)}>Ver registro creado</button></p>}
      {exportError && <p role="alert" className="rounded-xl border border-negative/20 bg-negative/5 p-4 text-sm text-negative">{exportError}</p>}
          <TransactionFilters
            renderHeader={searchField => (
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-semibold tracking-tight text-ink sm:text-3xl">Movimientos</h1>
        </div>
        <div className="flex w-full flex-wrap items-center gap-3 lg:w-auto">
          {searchField}
        <button type="button" onClick={() => setManualOpen(true)} aria-label="Agregar movimiento" title="Agregar movimiento" className="inline-flex items-center gap-2 rounded-xl bg-brand px-4 py-2.5 text-sm font-semibold text-white"><Plus className="h-4 w-4" />Agregar movimiento</button>
        <button
          type="button"
          onClick={handleExportCSV}
          disabled={isExporting || loading || !pageData?.totalElements}
          className="inline-flex items-center gap-2 rounded-xl border border-line bg-white px-4 py-2.5 text-sm font-semibold text-ink transition-colors hover:border-brand hover:text-brand disabled:cursor-not-allowed disabled:opacity-50"
        >
          {isExporting ? <Loader2 className="h-4 w-4 animate-spin text-brand" /> : <Download className="h-4 w-4" />}
          {isExporting ? 'Exportando...' : 'Exportar CSV'}
        </button>
        </div>
      </div>
            )}
            dateScope={dateScope}
            categoryGroup={filters.categoryGroup}
            merchantName={filters.merchantName}
            search={filters.search || ''}
            flowType={filters.flowType || ''}
            category={filters.category || ''}
            channel={filters.channel || ''}
            cardLast4={filters.cardLast4}
            paymentChannels={[...availableChannels.values()]}
            channelError={channelError}
            onRetryChannels={() => void refreshChannels()}
            minAmount={filters.minAmount}
            maxAmount={filters.maxAmount}
            startDate={filters.startDate}
            endDate={filters.endDate}
            allHistory={filters.allHistory}
            pendingReason={filters.pendingReason}
            onFilterChange={onFilterChange}
            onReset={() =>
              onFilterChange({
                merchantName: undefined,
                categoryGroup: undefined,
                search: '',
                flowType: '',
                category: '',
                channel: '',
                cardLast4: undefined,
                minAmount: undefined,
                maxAmount: undefined,
                startDate: undefined,
                endDate: undefined,
                allHistory: false,
                pendingReason: '',
                sort: undefined,
              })
            }
          />
      <section className="surface overflow-hidden" aria-label="Listado de movimientos">
        <TransactionTable
          selectedTransactionId={selectedTransactionId}
          selectionDisabled={selectionDisabled}
          pageData={pageData}
          flowType={filters.flowType}
          sort={filters.sort ?? 'transactionDate,desc'}
          loading={loading}
          periodName={dateScope}
          onPageChange={onPageChange}
          onRetry={onRetry}
          onSortChange={(sort) => onFilterChange({ sort })}
          onSelectTransaction={onSelectTransaction}
        />
      </section>
    </div>
  );
}
