// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, renderHook, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { App } from '../src/App';
import { TransactionsView } from '../src/components/views/TransactionsView';
import { AuthProvider } from '../src/contexts/AuthContext';
import { useFinance } from '../src/hooks/useFinance';
import { api } from '../src/services/api';
import type { EmailSyncResponse, PageResponse, PeriodAnalytics, Transaction, TransactionPageResponse } from '../src/types';
import { formatCurrency } from '../src/utils';

const transaction: Transaction = { id: 1, amount: 10, flowType: 'EXPENSE', contactName: 'Synthetic merchant', channel: 'YAPE', transactionDate: '2026-10-01T12:00:00', createdAt: '2026-10-01T12:00:00', transactionHash: 'synthetic' };
const page: PageResponse<Transaction> = { content: [transaction], totalElements: 1, totalPages: 1, number: 0, size: 10, first: true, last: true, empty: false };
const analytics: PeriodAnalytics = { categoryBreakdown: [], periodName: '10/2026', monthlyExpense: 10, monthlyIncome: 20, internalTransfersAmount: 0, previousPeriodExpense: null, comparisonThroughDay: null, dailyExpenses: [], totalMovements: 1, lastExpenseMerchant: 'Synthetic merchant', lastExpenseAmount: 10, lastExpenseDate: null, topChannel: 'YAPE', topChannelAmount: 10, topChannelPercentage: 100, channelBreakdown: [], topMerchants: [] };
function deferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason: Error) => void;
  const promise = new Promise<T>((accept, fail) => { resolve = accept; reject = fail; });
  return { promise, resolve, reject };
}

beforeEach(() => {
  vi.spyOn(api, 'getFinancialSummary').mockResolvedValue({ totalIncome: 20, totalExpense: 10, netBalance: 10, totalTransactions: 1 });
  vi.spyOn(api, 'getPeriodAnalytics').mockResolvedValue(analytics);
  vi.spyOn(api, 'getGoogleAuthStatus').mockResolvedValue({ connected: false, email: null, lastSuccessfulSyncAt: null, lastSyncFailed: false });
  vi.spyOn(api, 'getTransactions').mockResolvedValue(page);
});
afterEach(() => {
  cleanup();
  localStorage.removeItem('auth_token');
  window.history.replaceState({}, '', '/');
  vi.useRealTimers();
  vi.restoreAllMocks();
});

it('opens only the selected week’s expenses after browsing filtered income', async () => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(2026, 9, 10, 12));
  window.history.replaceState({}, '', '/?vista=movimientos');
  localStorage.setItem('auth_token', 'synthetic-token');
  vi.spyOn(api, 'getCurrentUser').mockResolvedValue({
    id: 1, email: 'test@example.test', fullName: 'Synthetic user', pictureUrl: null,
    createdAt: '2026-10-01T12:00:00', lastLoginAt: '2026-10-01T12:00:00',
  });
  vi.spyOn(api, 'getCategories').mockResolvedValue([]);
  vi.spyOn(api, 'getPaymentChannels').mockResolvedValue([]);
  vi.mocked(api.getPeriodAnalytics).mockResolvedValue({
    ...analytics, dailyExpenses: [{ day: 10, amount: 10, cumulativeAmount: 10 }],
  });
  vi.mocked(api.getTransactions).mockImplementation(async filters => filters?.flowType === 'INCOME'
    ? { ...page, number: filters.page ?? 0, totalPages: 2, totalElements: 11 }
    : { ...page, summary: { totalExpense: 10, totalIncome: 0, internalTransfersAmount: 0 },
        content: [{ ...transaction, contactName: 'Gasto de la semana', transactionDate: '2026-10-10T12:00:00' }] });

  render(<AuthProvider><App /></AuthProvider>);
  fireEvent.click(await screen.findByRole('button', { name: 'Entradas' }));
  fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'abono previo' } });
  await waitFor(() => expect(api.getTransactions).toHaveBeenLastCalledWith(expect.objectContaining({
    flowType: 'INCOME', search: 'abono previo',
  })));
  fireEvent.click(screen.getByRole('button', { name: 'Página siguiente' }));
  await waitFor(() => expect(api.getTransactions).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 })));

  fireEvent.click(screen.getByRole('button', { name: 'Análisis' }));
  fireEvent.click(screen.getByRole('button', { name: 'Semanal' }));
  fireEvent.click(screen.getByRole('button', { name: /^Semana 2 \(/ }));

  expect(screen.getByRole('heading', { name: 'Movimientos' })).toBeTruthy();
  expect(api.getTransactions).toHaveBeenLastCalledWith({
    page: 0, size: 10, flowType: 'EXPENSE', search: '', allHistory: false,
    startDate: '2026-10-08T00:00:00', endDate: '2026-10-10T23:59:59.999999',
  });
  expect(screen.getByRole('button', { name: 'Gastos', pressed: true })).toBeTruthy();
  expect(screen.getByRole('searchbox')).toHaveProperty('value', '');
  await screen.findByText('Gasto de la semana');
});

it('opens different card groups from Home and clears the card with its payment filter', async () => {
  localStorage.setItem('auth_token', 'synthetic-token');
  vi.spyOn(api, 'getCurrentUser').mockResolvedValue({
    id: 1, email: 'test@example.test', fullName: 'Synthetic user', pictureUrl: null,
    createdAt: '2026-10-01T12:00:00', lastLoginAt: '2026-10-01T12:00:00',
  });
  vi.spyOn(api, 'getCategories').mockResolvedValue([]);
  vi.spyOn(api, 'getPaymentChannels').mockResolvedValue([]);
  const channel = 'TARJETA_CREDITO_BCP';
  const startDate = '2026-10-01T00:00:00';
  const endDate = '2026-10-10T23:59:59.999999';
  vi.mocked(api.getPeriodAnalytics).mockResolvedValue({
    ...analytics, periodStart: startDate, periodEnd: endDate,
    channelBreakdown: [
      { channel, cardLast4: '0011', displayName: 'Crédito BCP **0011', amount: 7, percentage: 70, count: 1 },
      { channel, cardLast4: '2222', displayName: 'Crédito BCP **2222', amount: 3, percentage: 30, count: 1 },
    ],
  });

  render(<AuthProvider><App /></AuthProvider>);
  for (const suffix of ['0011', '2222']) {
    fireEvent.click(await screen.findByRole('button', { name: `Ver movimientos de Crédito BCP ··${suffix}` }));
    expect(api.getTransactions).toHaveBeenLastCalledWith(expect.objectContaining({
      channel, cardLast4: suffix, flowType: 'EXPENSE', startDate, endDate, page: 0,
    }));
    const applied = screen.getByRole('region', { name: 'Filtros aplicados' });
    expect(within(applied).getByText(new RegExp(`··${suffix}$`))).toBeTruthy();
    if (suffix === '0011') fireEvent.click(screen.getByRole('button', { name: 'Inicio' }));
  }
  fireEvent.click(screen.getByRole('button', { name: 'Quitar filtro de medio de pago' }));
  expect(vi.mocked(api.getTransactions).mock.lastCall?.[0]).toMatchObject({ channel: '', cardLast4: undefined });
});

it('shows only the current search total after a delayed response, failure and retry', async () => {
  const initial = { ...page, summary: { totalExpense: 10, totalIncome: 0, internalTransfersAmount: 0 } };
  const filtered = deferred<TransactionPageResponse>();
  const retried = deferred<TransactionPageResponse>();
  const searches = vi.fn().mockReturnValueOnce(filtered.promise).mockReturnValueOnce(retried.promise);
  vi.spyOn(api, 'getCategories').mockResolvedValue([]);
  vi.spyOn(api, 'getPaymentChannels').mockResolvedValue([]);
  vi.mocked(api.getTransactions).mockImplementation(filters => filters?.search === 'farmacia'
    ? searches()
    : Promise.resolve(initial));

  function Movements() {
    const finance = useFinance(1);
    return <TransactionsView pageData={finance.transactionsPage} loading={finance.loadingTransactions}
      filters={finance.filters} onFilterChange={finance.handleFilterChange} onPageChange={finance.handlePageChange}
      onRetry={() => void finance.refreshTransactions()} onSelectTransaction={vi.fn()} periodName="10/2026" />;
  }

  render(<Movements />);
  const filterTotal = () => screen.queryByRole('group', { name: 'Total del filtro' });
  await waitFor(() => expect(filterTotal()).not.toBeNull());
  expect(within(filterTotal()!).getByText(formatCurrency(10).replace(/\s/g, ' '))).toBeDefined();

  fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'farmacia' } });
  await waitFor(() => expect(searches).toHaveBeenCalledTimes(1));
  expect(filterTotal()).toBeNull();
  expect(screen.queryByText(transaction.contactName!)).toBeNull();

  await act(async () => filtered.reject(new Error('Network failure')));
  expect(filterTotal()).toBeNull();
  expect(screen.queryByText(/No se encontraron movimientos/)).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar consulta de movimientos' }));
  expect(searches).toHaveBeenCalledTimes(2);
  expect(filterTotal()).toBeNull();

  await act(async () => retried.resolve({ ...initial,
    content: [{ ...transaction, amount: 25, contactName: 'Farmacia de prueba' }],
    summary: { ...initial.summary, totalExpense: 25 },
  }));
  expect(within(filterTotal()!).getByText(formatCurrency(25).replace(/\s/g, ' '))).toBeDefined();
  expect(screen.getByText('Farmacia de prueba')).toBeDefined();
});

it('keeps the latest search when an old request finishes later', async () => {
  const old = deferred<TransactionPageResponse>();
  vi.mocked(api.getTransactions).mockImplementation(params => params?.size === 5 ? Promise.resolve(page) : params?.search === 'new' ? Promise.resolve({ ...page,
    summary: { totalExpense: 123.45, totalIncome: 0, internalTransfersAmount: 0 },
    content: [{ ...transaction, contactName: 'New query' }] }) : old.promise);
  const { result } = renderHook(() => useFinance(1));
  act(() => result.current.handleFilterChange({ search: 'new' }));
  await waitFor(() => expect(result.current.transactionsPage?.content[0].contactName).toBe('New query'));
  await act(async () => old.resolve({ ...page, summary: { totalExpense: 999, totalIncome: 0, internalTransfersAmount: 0 } }));
  expect(result.current.transactionsPage?.content[0].contactName).toBe('New query');
  expect(result.current.transactionsPage?.summary?.totalExpense).toBe(123.45);
  expect(result.current.loadingTransactions).toBe(false);
});

it('does not show old month data or stop loading when its response arrives', async () => {
  const old = deferred<PeriodAnalytics>();
  const current = deferred<PeriodAnalytics>();
  vi.mocked(api.getPeriodAnalytics).mockImplementation((_year, month) => month === 2 ? current.promise : old.promise);
  const { result } = renderHook(() => useFinance(1));
  act(() => result.current.setSelectedPeriod({ year: 2024, month: 2 }));
  await act(async () => old.resolve(analytics));
  expect(result.current.periodAnalytics).toBeNull();
  expect(result.current.loadingSummary).toBe(true);
  await act(async () => current.resolve({ ...analytics, monthlyExpense: 99 }));
  expect(result.current.periodAnalytics?.monthlyExpense).toBe(99);
  expect(result.current.loadingSummary).toBe(false);
});

it('reuses the visited month for both Home queries while requesting a fresh copy', async () => {
  const newAnalytics = deferred<PeriodAnalytics>();
  const newRecent = deferred<TransactionPageResponse>();
  const october = { ...analytics, monthlyExpense: 42, periodName: '10/2024' };
  const november = { ...analytics, monthlyExpense: 60, periodName: '11/2024' };
  let revisiting = false;
  vi.mocked(api.getPeriodAnalytics).mockImplementation((_year, month) => (
    month === 10 ? revisiting ? newAnalytics.promise : Promise.resolve(october) : Promise.resolve(november)
  ));
  vi.mocked(api.getTransactions).mockImplementation(params => {
    if (params?.size !== 5) return Promise.resolve(page);
    if (params.startDate?.startsWith('2024-10')) return revisiting ? newRecent.promise : Promise.resolve(page);
    return Promise.resolve({ ...page, content: [] });
  });
  const { result } = renderHook(() => useFinance(1));
  act(() => result.current.setSelectedPeriod({ year: 2024, month: 10 }));
  await waitFor(() => {
    expect(result.current.periodAnalytics).toEqual(october);
    expect(result.current.recentTransactions).toEqual([transaction]);
  });
  act(() => result.current.setSelectedPeriod({ year: 2024, month: 11 }));
  await waitFor(() => {
    expect(result.current.periodAnalytics).toEqual(november);
    expect(result.current.recentTransactions).toEqual([]);
    expect(result.current.loadingRecent).toBe(false);
  });

  revisiting = true;
  act(() => result.current.setSelectedPeriod({ year: 2024, month: 10 }));
  expect(result.current.periodAnalytics).toEqual(october);
  expect(result.current.recentTransactions).toEqual([transaction]);
  expect(result.current.loadingSummary).toBe(false);
  expect(result.current.loadingRecent).toBe(false);
  expect(api.getPeriodAnalytics).toHaveBeenLastCalledWith(2024, 10);

  const corrected = { ...transaction, amount: 43 };
  await act(async () => {
    newAnalytics.resolve({ ...october, monthlyExpense: 43 });
    newRecent.resolve({ ...page, content: [corrected] });
  });
  expect(result.current.periodAnalytics?.monthlyExpense).toBe(43);
  expect(result.current.recentTransactions).toEqual([corrected]);
});

it('discards cached months when a movement mutation refreshes the dashboard', async () => {
  const { result } = renderHook(() => useFinance(1));
  act(() => result.current.setSelectedPeriod({ year: 2024, month: 10 }));
  await waitFor(() => expect(result.current.loadingSummary || result.current.loadingRecent).toBe(false));
  act(() => result.current.setSelectedPeriod({ year: 2024, month: 11 }));
  await waitFor(() => expect(result.current.loadingSummary || result.current.loadingRecent).toBe(false));
  await act(async () => result.current.refreshAll());

  const newAnalytics = deferred<PeriodAnalytics>();
  const newRecent = deferred<TransactionPageResponse>();
  vi.mocked(api.getPeriodAnalytics).mockReturnValue(newAnalytics.promise);
  vi.mocked(api.getTransactions).mockImplementation(params => params?.size === 5 ? newRecent.promise : Promise.resolve(page));
  act(() => result.current.setSelectedPeriod({ year: 2024, month: 10 }));
  expect(result.current.periodAnalytics).toBeNull();
  expect(result.current.recentTransactions).toEqual([]);
  expect(result.current.loadingSummary).toBe(true);
  expect(result.current.loadingRecent).toBe(true);
  await act(async () => {
    newAnalytics.resolve({ ...analytics, monthlyExpense: 43 });
    newRecent.resolve(page);
  });
  expect(result.current.periodAnalytics?.monthlyExpense).toBe(43);
});

it('does not show cached monthly data to a different authenticated user', async () => {
  const { result, rerender } = renderHook(({ user }) => useFinance(user), { initialProps: { user: 1 } });
  await waitFor(() => expect(result.current.loadingSummary || result.current.loadingRecent).toBe(false));
  const incoming = deferred<PeriodAnalytics>();
  const incomingMovements = deferred<TransactionPageResponse>();
  vi.mocked(api.getPeriodAnalytics).mockReturnValue(incoming.promise);
  vi.mocked(api.getTransactions).mockImplementation(params => params?.size === 5 ? incomingMovements.promise : Promise.resolve(page));
  rerender({ user: 2 });

  expect(result.current.periodAnalytics).toBeNull();
  expect(result.current.recentTransactions).toEqual([]);
  expect(result.current.loadingSummary).toBe(true);
  await act(async () => {
    incoming.resolve({ ...analytics, monthlyExpense: 61 });
    incomingMovements.resolve({ ...page, content: [] });
  });
  expect(result.current.periodAnalytics?.monthlyExpense).toBe(61);
  expect(result.current.recentTransactions).toEqual([]);
});

it('ignores an error from a superseded request', async () => {
  const old = deferred<PageResponse<Transaction>>();
  vi.mocked(api.getTransactions).mockImplementation(params => params?.size === 5 || params?.search === 'new' ? Promise.resolve(page) : old.promise);
  const { result } = renderHook(() => useFinance(1));
  act(() => result.current.handleFilterChange({ search: 'new' }));
  await waitFor(() => expect(result.current.loadingTransactions).toBe(false));
  await act(async () => old.reject(new Error('Stale failure')));
  expect(result.current.error).toBeNull();
});

it('clears a recovered resource error without clearing another resource failure', async () => {
  vi.mocked(api.getTransactions).mockImplementation(params => params?.size === 5 ? Promise.resolve(page) : Promise.reject(new Error('Transaction outage')));
  vi.mocked(api.getPeriodAnalytics).mockRejectedValue(new Error('Analytics outage'));
  const { result } = renderHook(() => useFinance(1));
  await waitFor(() => expect(result.current.error).toContain('Transaction outage'));
  vi.mocked(api.getTransactions).mockResolvedValue(page);
  await act(async () => result.current.refreshAll());
  expect(result.current.error).toBe('Analytics outage');
  vi.mocked(api.getPeriodAnalytics).mockResolvedValue(analytics);
  await act(async () => result.current.refreshAll());
  expect(result.current.error).toBeNull();
});

it('keeps recent movements independent of search, custom dates and pagination', async () => {
  vi.mocked(api.getTransactions).mockImplementation(params => Promise.resolve(params?.size === 5 ? page : { ...page, content: [] }));
  const { result } = renderHook(() => useFinance(1));
  await waitFor(() => expect(result.current.recentTransactions).toHaveLength(1));
  act(() => result.current.handleFilterChange({ search: 'No matches', startDate: '2024-01-01T00:00:00', endDate: '2024-01-02T23:59:59' }));
  act(() => result.current.handlePageChange(3));
  await waitFor(() => expect(result.current.loadingTransactions).toBe(false));
  expect(result.current.transactionsPage?.content).toEqual([]);
  expect(result.current.recentTransactions).toEqual([transaction]);
  const recentCalls = vi.mocked(api.getTransactions).mock.calls.filter(([params]) => params?.size === 5);
  expect(recentCalls).toHaveLength(1);
  expect(recentCalls[0][0]).toEqual(expect.objectContaining({ page: 0, size: 5 }));
  expect(recentCalls[0][0]?.search).toBeUndefined();
});

it('does not publish old user results after the user changes', async () => {
  const old = deferred<PageResponse<Transaction>>();
  vi.mocked(api.getTransactions).mockReturnValue(old.promise);
  const { result, rerender } = renderHook(({ user }) => useFinance(user), { initialProps: { user: 1 } });
  vi.mocked(api.getTransactions).mockResolvedValue({ ...page, content: [] });
  rerender({ user: 2 });
  await waitFor(() => expect(result.current.loadingTransactions).toBe(false));
  await act(async () => old.resolve(page));
  expect(result.current.transactionsPage?.content).toEqual([]);
  expect(result.current.recentTransactions).toEqual([]);
});

it('prevents financial reads without an authenticated user', async () => {
  const { result } = renderHook(() => useFinance(0));
  await waitFor(() => expect(result.current.loadingSummary).toBe(false));
  expect(api.getTransactions).not.toHaveBeenCalled();
  expect(api.getPeriodAnalytics).not.toHaveBeenCalled();
  expect(api.getFinancialSummary).not.toHaveBeenCalled();
});

it('automatically retries email sync once on startup when previous sync failed with a recoverable code', async () => {
  vi.mocked(api.getGoogleAuthStatus)
    .mockResolvedValueOnce({
      connected: true,
      email: 'owner@example.test',
      lastSuccessfulSyncAt: '2026-10-30T10:00:00Z',
      lastSyncFailed: true,
      lastSyncFailureCode: 'TEMPORARY',
    })
    .mockResolvedValue({
      connected: true,
      email: 'owner@example.test',
      lastSuccessfulSyncAt: '2026-10-30T10:05:00Z',
      lastSyncFailed: false,
    });
  const syncSpy = vi.spyOn(api, 'syncEmails').mockResolvedValue({
    status: 'SUCCESS',
    scannedCount: 1,
    processedInBatch: 1,
    savedCount: 0,
    message: 'OK',
    transactions: [],
  });

  const { result } = renderHook(() => useFinance(1));
  await waitFor(() => expect(result.current.syncStatus?.lastSyncFailed).toBe(false));
  expect(syncSpy).toHaveBeenCalledOnce();
});

function emailBatch(status: string, scannedCount = 0, savedCount = 0): EmailSyncResponse {
  return { status, scannedCount, processedInBatch: scannedCount, savedCount, message: '', transactions: [] };
}

it('continues an empty batch and paces subsequent downloads from a single click', async () => {
  vi.useFakeTimers();
  const sync = vi.spyOn(api, 'syncEmails')
    .mockResolvedValueOnce(emailBatch('CONTINUING'))
    .mockResolvedValueOnce({ ...emailBatch('CONTINUING', 20, 2), unsupportedCurrencyCount: 3 })
    .mockResolvedValueOnce({ ...emailBatch('SUCCESS', 2, 1), unsupportedCurrencyCount: 1 });
  const { result } = renderHook(() => useFinance(1));
  let outcome!: ReturnType<typeof result.current.triggerEmailSync>;
  await act(async () => { outcome = result.current.triggerEmailSync(); });
  expect(result.current.syncBatches).toBe(1);
  await act(async () => { await expect(result.current.triggerEmailSync()).rejects.toThrow('en curso'); });
  await act(async () => { await vi.advanceTimersByTimeAsync(999); });
  expect(sync).toHaveBeenCalledOnce();
  await act(async () => { await vi.advanceTimersByTimeAsync(1); });
  expect(sync).toHaveBeenCalledTimes(2);
  expect(result.current.syncBatches).toBe(2);
  expect(result.current.isSyncing).toBe(true);
  await act(async () => { await vi.advanceTimersByTimeAsync(14_999); });
  expect(sync).toHaveBeenCalledTimes(2);
  await act(async () => { await vi.advanceTimersByTimeAsync(1); });
  expect(await outcome).toEqual({ status: 'SUCCESS', scannedCount: 22, savedCount: 3, unsupportedCurrencyCount: 4 });
  expect(result.current.isSyncing).toBe(false);
  expect(result.current.lastSyncUnsupportedCurrencyCount).toBe(4);
});

it('stops automatic continuation when the API says Gmail is paused', async () => {
  vi.useFakeTimers();
  const sync = vi.spyOn(api, 'syncEmails')
    .mockResolvedValueOnce(emailBatch('CONTINUING'))
    .mockResolvedValueOnce(emailBatch('PAUSED'));
  const { result } = renderHook(() => useFinance(1));
  let outcome!: ReturnType<typeof result.current.triggerEmailSync>;
  await act(async () => { outcome = result.current.triggerEmailSync(); });
  await act(async () => { await vi.advanceTimersByTimeAsync(30_000); });
  expect(await outcome).toMatchObject({ status: 'PAUSED' });
  expect(result.current.isSyncing).toBe(false);
  expect(sync).toHaveBeenCalledTimes(2);
});

it('cancels the next batch when the authenticated dashboard closes', async () => {
  vi.useFakeTimers();
  const sync = vi.spyOn(api, 'syncEmails').mockResolvedValue(emailBatch('CONTINUING'));
  const { result, unmount } = renderHook(() => useFinance(1));
  let outcome!: Promise<unknown>;
  await act(async () => { outcome = result.current.triggerEmailSync().catch(error => error); });
  expect(result.current.syncBatches).toBe(1);
  unmount();
  await act(async () => { await vi.advanceTimersByTimeAsync(15_000); });
  expect(await outcome).toHaveProperty('name', 'AbortError');
  expect(sync).toHaveBeenCalledOnce();
  expect(sync.mock.calls[0][0]?.aborted).toBe(true);
});
