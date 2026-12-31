# FinTrack MCP

Local stdio server for querying FinTrack monthly cashflow. It runs in demo
mode when both API variables are absent.

## Connect ChatGPT web

The Spring API can also serve the read-only `resumen_mensual` tool at
`https://<fintrack-origin>/mcp` over Streamable HTTP. It uses the same cashflow
calculation and is disabled until OAuth is configured. See the
[remote MCP rollout](../docs/development/deployment.md#remote-mcp-for-chatgpt).

In an eligible ChatGPT web workspace with permission to add a custom MCP server,
open **Plugins → + → Add custom MCP server**, enter the HTTPS MCP URL and select
OAuth with the configured client ID and client secret. Use the exact callback
shown for that connection. After signing in to FinTrack and approving monthly
read access, check that `resumen_mensual` is discovered. Start a chat, select
**@FinTrack** and ask for the same year and month selected in the panel.
See [ChatGPT connection guidance](https://help.openai.com/en/articles/12584461-connecting-custom-mcp-servers-in-chatgpt).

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

## Connect your FinTrack account

1. Build with `npm.cmd --prefix mcp run build` from the repository root.
2. In the updated FinTrack panel, open **Fuentes de movimientos → Acceso MCP**
   and generate a token. It expires after 15 minutes.
3. Configure your MCP client to launch `node` with the absolute path to
   `mcp/dist/src/server.js`. Supply these variables to that process through
   the client's environment or secret configuration.

   | Variable | Value |
   | --- | --- |
   | `FINTRACK_MCP_API_URL` | Origin of the updated FinTrack API, such as `https://fintrack.example.test`. HTTP is accepted on loopback for local development. |
   | `FINTRACK_MCP_TOKEN` | Temporary token copied from FinTrack. |

Keep the token out of prompts, shared logs and versioned client settings.
After expiry, generate a new token and relaunch the client with it.
The integration requires both variables. Configuration and API errors surface
explicitly.

## Tool

`resumen_mensual` takes integer arguments `anio` and `mes`. The demo provides
October 2026 (`{"anio":2026,"mes":10}`). Other valid months return an explicit
error because there are no fixtures for them.

The result includes `esDemostracion`, the period, currency, income, expenses,
own transfers and net flow. Amounts are decimal strings in PEN.
The example returns S/ 1,199.50 of net flow from S/ 3,000.00 of income and
S/ 1,800.50 of expenses. Own transfers of S/ 400.00 are shown separately.

To compare a connected result with the panel, select the same year and month
in both and compare the period, income, expenses and own transfers. The tool
calculates net flow as income minus expenses.
See the [MCP API contract](../docs/architecture/contracts.md#mcp-monthly-summary).
