// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { MyMoneyView } from '../src/components/views/MyMoneyView';
import type { PeriodAnalytics } from '../src/types';

const analytics: PeriodAnalytics = { periodName: 'JANUARY', monthlyExpense: 100, monthlyIncome: 200,
  internalTransfersAmount: 50, previousPeriodExpense: null, comparisonThroughDay: null, dailyExpenses: [],
  totalMovements: 5, lastExpenseMerchant: '', lastExpenseAmount: 0, lastExpenseDate: null, topChannel: '',
  topChannelAmount: 0, topChannelPercentage: 0, channelBreakdown: [{ channel: 'YAPE', amount: 100, percentage: 100, count: 2 }], topMerchants: [],
  categoryBreakdown: [{ category: 'Comida', amount: 80, percentage: 80, count: 2 }, { category: null, amount: 20, percentage: 20, count: 2 }] };
afterEach(cleanup);

it('opens the selected merchant by its exact name without changing the supplied data', () => {
  const select = vi.fn();
  render(<MyMoneyView analytics={{ ...analytics, topMerchants: [{ merchantName: 'Exact % Shop', totalAmount: 100, percentage: 100, transactionCount: 2 }] }}
    loading={false} selectedYear={2026} selectedMonth={1} onSelectMerchant={select} />);
  fireEvent.click(screen.getByRole('button', { name: 'Ver movimientos de Exact % Shop' }));
  expect(select).toHaveBeenCalledWith('Exact % Shop');
});

it('shows category amounts, shares and uncategorized expenses without duplicating HomeView cards', () => {
  render(<MyMoneyView analytics={analytics} loading={false} selectedYear={2026} selectedMonth={1} />);
  const section = screen.getByRole('region', { name: 'Gastos por categoría' });
  expect(within(section).getByText('Comida')).toBeDefined();
  expect(within(section).getByText('Sin categoría')).toBeDefined();
  expect(within(section).getByText('S/ 80.00')).toBeDefined();
  expect(within(section).getByText('20.0% del gasto')).toBeDefined();
  expect(screen.queryByRole('region', { name: 'Flujo de caja del período' })).toBeNull();
  expect(screen.queryByRole('heading', { name: '¿Cómo pagaste?' })).toBeNull();
  expect(screen.queryByText(/quedan fuera del total de gastos/i)).toBeNull();
});

it('opens category groups using their actual value, including null for uncategorized', () => {
  const select = vi.fn();
  render(<MyMoneyView analytics={analytics} loading={false} selectedYear={2026} selectedMonth={1} onSelectCategory={select} />);
  fireEvent.click(screen.getByRole('button', { name: 'Ver movimientos de la categoría Comida' }));
  expect(select).toHaveBeenLastCalledWith('Comida');
  fireEvent.click(screen.getByRole('button', { name: 'Ver movimientos de la categoría Sin categoría' }));
  expect(select).toHaveBeenLastCalledWith(null);
});

it('allows toggling between donut (anillo) and bars (barras) views', () => {
  const select = vi.fn();
  render(<MyMoneyView analytics={analytics} loading={false} selectedYear={2026} selectedMonth={1} onSelectCategory={select} />);
  const section = screen.getByRole('region', { name: 'Gastos por categoría' });
  const barsBtn = within(section).getByRole('button', { name: 'Barras' });
  const donutBtn = within(section).getByRole('button', { name: 'Anillo' });

  expect(donutBtn.getAttribute('aria-pressed')).toBe('true');
  expect(barsBtn.getAttribute('aria-pressed')).toBe('false');

  fireEvent.click(barsBtn);
  expect(barsBtn.getAttribute('aria-pressed')).toBe('true');
  expect(donutBtn.getAttribute('aria-pressed')).toBe('false');

  // Verify selecting a category still works in bars view
  fireEvent.click(screen.getByRole('button', { name: 'Ver movimientos de la categoría Comida' }));
  expect(select).toHaveBeenCalledWith('Comida');

  fireEvent.click(donutBtn);
  expect(donutBtn.getAttribute('aria-pressed')).toBe('true');
});

it('supports clicking on donut ring segments to filter category', () => {
  const select = vi.fn();
  render(<MyMoneyView analytics={analytics} loading={false} selectedYear={2026} selectedMonth={1} onSelectCategory={select} />);
  const segment = screen.getByRole('button', { name: /Ver movimientos de la categoría Comida: S.*80\.00 \(80\.0%\)/ });
  fireEvent.click(segment);
  expect(select).toHaveBeenCalledWith('Comida');
});

it('distinguishes loading, empty data and an older API', () => {
  const view = render(<MyMoneyView analytics={null} loading selectedYear={2026} selectedMonth={1} />);
  expect(screen.getByText('Calculando categorías...')).toBeDefined();
  view.rerender(<MyMoneyView analytics={{ ...analytics, categoryBreakdown: [] }} loading={false} selectedYear={2026} selectedMonth={1} />);
  expect(within(screen.getByRole('region', { name: 'Gastos por categoría' })).getByText('No hay gastos registrados en este período.')).toBeDefined();
  const legacy = { ...analytics };
  Reflect.deleteProperty(legacy, 'categoryBreakdown');
  view.rerender(<MyMoneyView analytics={legacy} loading={false} selectedYear={2026} selectedMonth={1} />);
  expect(screen.getByRole('alert').textContent).toContain('API actualizada');
});

const expensiveMerchants = [200, 180, 160, 140, 120].map((totalAmount, index) => ({
  merchantName: `Tienda ${index + 1}`, totalAmount, percentage: 100 * totalAmount / 805, transactionCount: 1,
}));

it('uses the frequency ranking from the full period and opens the matching merchant', () => {
  const onSelectMerchant = vi.fn();
  const frequentMerchant = { merchantName: 'Cafetería Diaria', totalAmount: 5, percentage: 0.6, transactionCount: 5 };
  render(
    <MyMoneyView
      analytics={{
        ...analytics,
        monthlyExpense: 805,
        topMerchants: expensiveMerchants,
        topMerchantsByFrequency: [frequentMerchant, ...expensiveMerchants.slice(0, 4)],
      }}
      loading={false}
      selectedYear={2026}
      selectedMonth={1}
      onSelectMerchant={onSelectMerchant}
    />
  );

  const section = screen.getByRole('region', { name: '¿Dónde gastaste más?' });
  expect(within(section).getAllByTestId('merchant-bar-fill')).toHaveLength(5);
  expect(within(section).getAllByRole('listitem')[0].textContent).toContain('Tienda 1');
  expect(within(section).queryByText('Cafetería Diaria')).toBeNull();

  fireEvent.click(within(section).getByRole('button', { name: 'Frecuencia' }));
  const [first] = within(section).getAllByRole('listitem');
  expect(within(first).getByTestId('merchant-bar-fill').style.width).toBe('100%');
  expect(within(first).getByText('5 consumos · 0.6% del gasto')).toBeTruthy();
  fireEvent.click(within(first).getByRole('button', { name: 'Ver movimientos de Cafetería Diaria' }));
  expect(onSelectMerchant).toHaveBeenCalledWith('Cafetería Diaria');
  fireEvent.click(within(section).getByRole('button', { name: 'Monto' }));
  expect(within(section).queryByText('Cafetería Diaria')).toBeNull();
});

it('keeps the amount ranking available when an older API omits frequency data', () => {
  render(<MyMoneyView analytics={{ ...analytics, topMerchants: expensiveMerchants }}
    loading={false} selectedYear={2026} selectedMonth={1} />);
  const section = screen.getByRole('region', { name: '¿Dónde gastaste más?' });
  expect(within(section).getAllByRole('listitem')).toHaveLength(5);
  expect(within(section).queryByRole('button', { name: 'Frecuencia' })).toBeNull();
});
