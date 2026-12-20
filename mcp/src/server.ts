import { McpServer } from '@modelcontextprotocol/server';
import { serveStdio } from '@modelcontextprotocol/server/stdio';
import * as z from 'zod/v4';

const demonstration = {
  periodStart: '2026-10-01T00:00:00',
  periodEnd: '2026-10-31T23:59:59.999999',
  monthlyIncome: '3000.00',
  monthlyExpense: '1800.50',
  internalTransfersAmount: '400.00',
};

const money = z.string().regex(/^-?\d+\.\d{2}$/);

function formatCents(cents: bigint) {
  const absolute = cents < 0n ? -cents : cents;
  const decimals = String(absolute % 100n).padStart(2, '0');
  return `${cents < 0n ? '-' : ''}${absolute / 100n}.${decimals}`;
}

function createServer() {
  const server = new McpServer({ name: 'fintrack', version: '0.1.0' });
  server.registerTool('resumen_mensual', {
    description: 'Devuelve ingresos, gastos y flujo neto de un mes con datos ficticios de FinTrack.',
    annotations: { readOnlyHint: true, openWorldHint: false },
    inputSchema: z.strictObject({
      anio: z.int().min(2001).max(9999),
      mes: z.int().min(1).max(12),
    }),
    outputSchema: z.object({
      esDemostracion: z.literal(true),
      moneda: z.literal('PEN'),
      desde: z.string(),
      hasta: z.string(),
      ingresos: money,
      gastos: money,
      transferenciasPropias: money,
      flujoNeto: money,
    }),
  }, async ({ anio, mes }) => {
    if (anio !== 2026 || mes !== 10) {
      return {
        isError: true,
        content: [{ type: 'text', text: 'Los datos de prueba están disponibles para octubre de 2026.' }],
      };
    }

    const incomeCents = BigInt(demonstration.monthlyIncome.replace('.', ''));
    const expenseCents = BigInt(demonstration.monthlyExpense.replace('.', ''));
    const summary = {
      esDemostracion: true as const,
      moneda: 'PEN' as const,
      desde: demonstration.periodStart,
      hasta: demonstration.periodEnd,
      ingresos: demonstration.monthlyIncome,
      gastos: demonstration.monthlyExpense,
      transferenciasPropias: demonstration.internalTransfersAmount,
      flujoNeto: formatCents(incomeCents - expenseCents),
    };
    return {
      structuredContent: summary,
      content: [{ type: 'text', text: JSON.stringify(summary) }],
    };
  });
  return server;
}

await serveStdio(createServer);
