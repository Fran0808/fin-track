import assert from 'node:assert/strict';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { Client } from '@modelcontextprotocol/client';
import { StdioClientTransport } from '@modelcontextprotocol/client/stdio';

test('the FinTrack MCP serves the monthly summary over stdio', { timeout: 10_000 }, async (t) => {
  const client = new Client({ name: 'fintrack-test', version: '0.1.0' });
  t.after(() => client.close());
  await client.connect(new StdioClientTransport({
    command: process.execPath,
    args: [fileURLToPath(new URL('../src/server.js', import.meta.url))],
  }));

  await t.test('discovers one read-only tool', async () => {
    const { tools } = await client.listTools();
    assert.deepEqual(tools.map((tool) => tool.name), ['resumen_mensual']);
    assert.equal(tools[0].annotations?.readOnlyHint, true);
  });

  await t.test('returns exact demo amounts and keeps internal transfers out of net flow', async () => {
    const result = await client.callTool({ name: 'resumen_mensual', arguments: { anio: 2026, mes: 10 } });
    assert.ok(!result.isError);
    assert.deepEqual(result.structuredContent, {
      esDemostracion: true,
      moneda: 'PEN',
      desde: '2026-10-01T00:00:00',
      hasta: '2026-10-31T23:59:59.999999',
      ingresos: '3000.00',
      gastos: '1800.50',
      transferenciasPropias: '400.00',
      flujoNeto: '1199.50',
    });
  });

  await t.test('rejects an invalid month', async () => {
    const result = await client.callTool({ name: 'resumen_mensual', arguments: { anio: 2026, mes: 13 } });
    assert.equal(result.isError, true);
    assert.match(JSON.stringify(result.content), /mes/);
  });

  await t.test('reports when a valid month has no demo data', async () => {
    const result = await client.callTool({ name: 'resumen_mensual', arguments: { anio: 2026, mes: 11 } });
    assert.equal(result.isError, true);
    assert.match(JSON.stringify(result.content), /octubre de 2026/);
  });
});
