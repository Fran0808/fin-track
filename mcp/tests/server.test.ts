import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { Client } from '@modelcontextprotocol/client';
import { StdioClientTransport } from '@modelcontextprotocol/client/stdio';

const serverPath = fileURLToPath(new URL('../src/server.js', import.meta.url));

test('the FinTrack MCP serves the monthly summary over stdio', { timeout: 10_000 }, async (t) => {
  const client = new Client({ name: 'fintrack-test', version: '0.1.0' });
  t.after(() => client.close());
  await client.connect(new StdioClientTransport({
    command: process.execPath,
    args: [serverPath],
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

test('queries FinTrack with the scoped token and fails closed on API errors', { timeout: 15_000 }, async (t) => {
  const token = 'synthetic.mcp.token';
  const requests: { method?: string; url?: string; authorization?: string }[] = [];
  const endpoint = createServer((request, response) => {
    requests.push({ method: request.method, url: request.url, authorization: request.headers.authorization });
    const url = new URL(request.url ?? '/', 'http://localhost');
    if (url.searchParams.get('month') === '10') {
      response.writeHead(401).end(token);
      return;
    }
    if (url.searchParams.get('month') === '11') {
      response.writeHead(302, { Location: '/redirected' }).end();
      return;
    }
    response.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify({
      periodStart: '2024-09-01T00:00:00',
      periodEnd: '2024-09-30T23:59:59.999999',
      currency: 'PEN',
      monthlyIncome: '90071992547409.93',
      monthlyExpense: '90071992547409.94',
      internalTransfersAmount: '300.00',
    }));
  });
  endpoint.listen(0, '127.0.0.1');
  await once(endpoint, 'listening');
  t.after(() => { endpoint.close(); });
  const address = endpoint.address();
  assert.ok(address && typeof address === 'object');
  const client = new Client({ name: 'fintrack-api-test', version: '0.1.0' });
  t.after(() => client.close());
  await client.connect(new StdioClientTransport({
    command: process.execPath,
    args: [serverPath],
    env: { FINTRACK_MCP_API_URL: `http://127.0.0.1:${address.port}`, FINTRACK_MCP_TOKEN: token },
  }));

  const result = await client.callTool({ name: 'resumen_mensual', arguments: { anio: 2024, mes: 9 } });
  assert.ok(!result.isError);
  assert.deepEqual(result.structuredContent, {
    esDemostracion: false,
    moneda: 'PEN',
    desde: '2024-09-01T00:00:00',
    hasta: '2024-09-30T23:59:59.999999',
    ingresos: '90071992547409.93',
    gastos: '90071992547409.94',
    transferenciasPropias: '300.00',
    flujoNeto: '-0.01',
  });
  assert.deepEqual(requests[0], {
    method: 'GET', url: '/api/v1/mcp/monthly-summary?year=2024&month=9', authorization: `Bearer ${token}`,
  });

  for (const mes of [10, 11]) {
    const failure = await client.callTool({ name: 'resumen_mensual', arguments: { anio: 2026, mes } });
    assert.equal(failure.isError, true);
    assert.equal(failure.structuredContent, undefined);
    assert.ok(!JSON.stringify(failure.content).includes(token));
  }
  assert.equal(requests.length, 3);
});
