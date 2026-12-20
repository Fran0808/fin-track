# FinTrack MCP

Prototype for reading a synthetic FinTrack monthly summary over MCP. The
server runs locally over stdio and needs neither credentials nor a running
FinTrack API.

## Run the protocol test

From the repository root with Node.js 24:

```powershell
npm.cmd --prefix mcp ci
npm.cmd --prefix mcp test
```

The test launches the compiled server with the official MCP client, discovers
the tool and calls it over stdio. A host can launch the same server with
`node mcp/dist/src/server.js` from the repository root. For development,
`npm.cmd --prefix mcp run dev` starts the server from TypeScript.

## Tool

`resumen_mensual` takes integer arguments `anio` and `mes`. The demo provides
October 2026 (`{"anio":2026,"mes":10}`). Other valid months return an explicit
error because there are no fixtures for them.

The result marks the data as a demonstration and includes the period, currency,
income, expenses, own transfers and net flow. Amounts are decimal strings in PEN.
The example returns S/ 1,199.50 of net flow from S/ 3,000.00 of income and
S/ 1,800.50 of expenses. Own transfers of S/ 400.00 are shown separately.

The next stage is to back this tool with the authenticated, read-only
[period analytics endpoint](../docs/architecture/contracts.md#period-analytics)
and compare its response with FinTrack for the same month.
