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

const monthlyResponse = z.object({
  periodStart: z.iso.datetime({ local: true }),
  periodEnd: z.iso.datetime({ local: true }),
  currency: z.literal('PEN'),
  monthlyIncome: money,
  monthlyExpense: money,
  internalTransfersAmount: money,
});

function apiConfig() {
  const { FINTRACK_MCP_API_URL: origin, FINTRACK_MCP_TOKEN: token } = process.env;
  if (origin === undefined && token === undefined) return null;
  if (!origin || !token?.match(/^[\w-]+\.[\w-]+\.[\w-]+$/)) {
    throw new Error('Configura FINTRACK_MCP_API_URL y un FINTRACK_MCP_TOKEN válido.');
  }
  const url = URL.parse(origin);
  const loopback = url && ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname);
  if (!url || (url.protocol !== 'https:' && !(url.protocol === 'http:' && loopback))
      || url.username || url.password || url.pathname !== '/' || url.href !== url.origin + '/') {
    throw new Error('FINTRACK_MCP_API_URL debe ser un origen HTTPS o HTTP en localhost.');
  }
  return { url, token };
}

function toolError(message: string) {
  return { isError: true, content: [{ type: 'text' as const, text: message }] };
}

async function fetchMonthlySummary(config: NonNullable<ReturnType<typeof apiConfig>>, year: number, month: number) {
  const url = new URL('/api/v1/mcp/monthly-summary', config.url);
  url.search = new URLSearchParams({ year: String(year), month: String(month) }).toString();
  try {
    const response = await fetch(url, {
      headers: { Authorization: `Bearer ${config.token}`, Accept: 'application/json' },
      redirect: 'error',
      signal: AbortSignal.timeout(5000),
    });
    if (response.status === 401 || response.status === 403) {
      return { error: 'FinTrack rechazó el acceso. Genera un token MCP nuevo y reinicia el cliente.' };
    }
    if (response.status === 422) return { error: 'Ese mes todavía no ha comenzado.' };
    if (response.ok) {
      const summary = monthlyResponse.safeParse(await response.json());
      if (summary.success) return { summary: summary.data };
    }
  } catch {
    // Suppress transport details that can contain sensitive configuration.
  }
  return { error: 'No se pudo obtener un resumen válido de la API de FinTrack.' };
}

function formatCents(cents: bigint) {
  const absolute = cents < 0n ? -cents : cents;
  const decimals = String(absolute % 100n).padStart(2, '0');
  return `${cents < 0n ? '-' : ''}${absolute / 100n}.${decimals}`;
}

const config = apiConfig();

function createServer() {
  const server = new McpServer({ name: 'fintrack', version: '0.1.0' });
  server.registerTool('resumen_mensual', {
    description: 'Devuelve ingresos, gastos, transferencias propias y flujo neto de un mes de FinTrack.',
    annotations: { readOnlyHint: true, openWorldHint: config !== null },
    inputSchema: z.strictObject({
      anio: z.int().min(2001).max(9999),
      mes: z.int().min(1).max(12),
    }),
    outputSchema: z.object({
      esDemostracion: z.boolean(),
      moneda: z.literal('PEN'),
      desde: z.string(),
      hasta: z.string(),
      ingresos: money,
      gastos: money,
      transferenciasPropias: money,
      flujoNeto: money,
    }),
  }, async ({ anio, mes }) => {
    let period;
    if (config) {
      const result = await fetchMonthlySummary(config, anio, mes);
      if (!result.summary) return toolError(result.error);
      period = result.summary;
    } else {
      if (anio !== 2026 || mes !== 10) {
        return toolError('Los datos de prueba están disponibles para octubre de 2026.');
      }
      period = demonstration;
    }

    const incomeCents = BigInt(period.monthlyIncome.replace('.', ''));
    const expenseCents = BigInt(period.monthlyExpense.replace('.', ''));
    const summary = {
      esDemostracion: config === null,
      moneda: 'PEN' as const,
      desde: period.periodStart,
      hasta: period.periodEnd,
      ingresos: period.monthlyIncome,
      gastos: period.monthlyExpense,
      transferenciasPropias: period.internalTransfersAmount,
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
