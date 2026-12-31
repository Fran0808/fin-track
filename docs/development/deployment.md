# Production deployment

Use the `prod` Spring profile. Development Compose defaults intentionally permit
local HTTP and schema updates; they are not a production configuration.

## Required environment

Configure private environment variables through the hosting provider. Never commit
the resolved values. See [.env.example](../../.env.example) for local names.

| Variable | Production requirement |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DATABASE_JDBC_URL` | PostgreSQL JDBC URL for the confirmed target, with provider-required TLS options, for example `jdbc:postgresql://host:5432/fintrack?sslmode=verify-full`. |
| `DB_USER`, `DB_PASSWORD` | Dedicated application role and its password; restrict network access to the API. |
| `JWT_SECRET` | Private random secret of at least 32 UTF-8 bytes; required in all environments. Preserve an existing secure secret to preserve sessions. |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Credentials for the production Google OAuth application; configure the consent screen and permitted users/scopes. |
| `APP_SERVER_PUBLIC_URL` | Public HTTPS API origin, such as `https://fintrack.example.com`. |
| `GOOGLE_REDIRECT_URI` | Exact registered URL, such as `https://fintrack.example.com/api/v1/auth/google/callback`. |
| `FRONTEND_SUCCESS_URL` | `https://fintrack.example.com?auth=google_connected` |
| `FRONTEND_ERROR_URL` | `https://fintrack.example.com?auth=google_error` |
| `CORS_ALLOWED_ORIGINS` | Explicit HTTPS origins separated by commas; include `https://fintrack.example.com`, without a trailing slash, path or wildcard. |
| `GMAIL_SYNC_ENABLED` | `false` until intentional real ingestion is authorized. |
| `GMAIL_SYNC_BATCH_SIZE` | Gmail page size, default 20. Authenticated sync caps it at 30 and saves the page size for any pending scan. |
| `APP_BUSINESS_ZONE` | `America/Lima` by default, used for calendar-period comparisons. |
| `DB_POOL_SIZE` | Default 5 connections per API instance; fit this to the database quota. |
| `PORT` / `SERVER_PORT` | HTTP listening port; `PORT` takes precedence. |

The production profile refuses missing credentials, insecure public URLs, wildcard
CORS and schema modes other than `validate`. It disables SQL statement output and
uses secure, HttpOnly, SameSite=Lax session cookies. Startup validation supplements
deployment review; it cannot verify provider credentials or connectivity.

## HTTPS and browser sessions

Serve the dashboard, `/api` and the Google callback through **one public HTTPS
origin**. The service image builds `ui/dist` and embeds it in the Spring Boot JAR.
Spring serves the dashboard at `/` and Vite's generated files under `/assets/`.
The application uses `/` for both login and the authenticated dashboard.

For Render, use a Docker Web Service with the repository root as the build
context and `docker/Dockerfile.api` as the Dockerfile path. Use the assigned HTTPS
origin for `APP_SERVER_PUBLIC_URL` and the OAuth URLs above. If a separate proxy
terminates HTTPS, preserve the session cookie, keep the API's internal port
private and trust forwarded headers only from that proxy. Avoid logging query
strings or request bodies on authentication routes.

OAuth state lasts ten minutes and is bound to the initiating browser. The callback
places a single-use code in the URL fragment; the dashboard removes it immediately
and exchanges it within sixty seconds using the same session. The JWT is returned
in JSON and retained by the existing dashboard Bearer-token mechanism. Deploy the
backend and dashboard together; the old `?token=` callback is no longer accepted.

Start with one API instance. OAuth sessions are currently held in memory: restarts
interrupt pending logins. Multiple replicas need shared sessions or sticky routing
before enabling them. No cloud deployment or real Google sign-in is performed by
the repository tests.

## Android installer download

The phone pairing dialog offers a direct APK download when the dashboard is
built with `VITE_ANDROID_APK_URL`. Point it at a stable HTTPS URL for the signed
release APK. The [Android release workflow](../android/releases.md) publishes
`fintrack.apk` to GitHub Releases. The path `/releases/latest/download/fintrack.apk`
follows the latest published release of the public repository. This URL is public
build configuration. Keep credentials and temporary access tokens out of it.

Set the variable in **Environment** on the Render service that builds the
dashboard and choose **Save, rebuild, and deploy** after publishing the code.
The Dockerfile passes it to the Vite build. For local development, set it in
`ui/.env.local` and restart Vite. When the URL is missing or invalid, the dialog
shows that downloads are unavailable and allows users to pair an installed app.

## Database preparation

Production validates the schema and never alters it automatically. Back up an
existing database and confirm its host, database and role before applying SQL.

For a **new empty database only**, initialize all current tables and indexes with
[the initial schema](../../scripts/migrations/20261014_empty_database.sql):

```powershell
psql -X -v ON_ERROR_STOP=1 -d fintrack -f scripts/migrations/20261014_empty_database.sql
```

Provide the confirmed host/user and credentials securely, for example through
PostgreSQL's password file. The script runs transactionally and deliberately fails
if an application table already exists. Do not run it against an existing installation.

For an existing installation, retain all rows and apply only needed incremental
changes: [category migration](local.md#transaction-category-migration),
[classification rules](../domain/classification.md) and
[financial instruments](../domain/financial-instruments.md#schema-preparation-and-verification).
Do not temporarily enable Hibernate `update` in production to bypass validation.
Apply the [ingestion provenance migration](../../scripts/migrations/20261021_ingestion_provenance.sql)
before deploying this backend to an existing validated schema. It adds nullable
user references to raw logs and processed-email markers, and a transaction reference
to raw logs. It preserves rows and existing hashes without guessing historical
ownership. New writes populate these references; historical nulls remain unknown.
The script is repeatable for the expected legacy schema; it does not repair
pre-existing columns with incompatible types or missing constraints. No migration
is applied by the agent as part of ordinary verification.
Hibernate validation does not inspect every index/check: verify the unique
`idx_tx_hash_user` index and absence of the old `transactions_category_check` too.
The new code uses user-scoped processed-email keys in the existing column; old
markers remain and emails can be re-read once, with movement hashes preserved.

## Operation metadata rollout

For an existing installation, apply
[20261025_transaction_operation_type.sql](../../scripts/migrations/20261025_transaction_operation_type.sql)
before starting the new API. It adds `operation_type` with default `UNKNOWN` and
checks that `OWN_CARD_PAYMENT` uses neutral flow. It does not reclassify historical
payments or change hashes/amounts/dates. It is repeatable for the expected prior
schema; no automatic application at startup. Existing clients omitting the field
remain compatible. The current empty-database initializer already includes it.

With the intended host/database/user confirmed and backed up, supply their
connection options privately and run from the root:

```powershell
psql -X -W -v ON_ERROR_STOP=1 -f scripts/migrations/20261025_transaction_operation_type.sql
```

Set explicit `-h`, `-p`, `-U`, `-d` options or the corresponding PostgreSQL
connection environment variables for that target; do not rely on arbitrary
defaults. Enter the password privately. Restart the updated API, reload the web UI, and confirm
any known historical repayment through its detail. Old neutral transfers remain
neutral even while their operation is `UNKNOWN`; this is not a reason to re-import
emails or rewrite transaction hashes. Rolling back application code can retain
the additional column; do not drop it and lose explicit confirmations.

## Gmail synchronization rollout

Before deploying this version on an existing database, apply
[20261121_gmail_scan_checkpoint.sql](../../scripts/migrations/20261121_gmail_scan_checkpoint.sql)
to the confirmed database. The migration adds nullable columns to
`google_oauth_tokens` and preserves existing credentials and sync state.
The empty database initializer already includes those columns.

## Reliability and limits

Authenticated email ingestion requires that user's Google authorization. Global
IMAP settings are retained for legacy tooling, with no authenticated fallback.
Gmail scans save their page and the end of their search window in PostgreSQL.
Each run processes at most one page with pending messages and checks at most
five completed pages. A rate limit pauses manual and scheduled attempts for
five minutes initially, doubling up to one hour on repeated limits. On an
expired page token, the next run replays the same window and skips processed
messages. Failed downloads or writes leave their page pending. The cursor
advances through the completed window even when every message was already marked.
Email parsing and hashing use the full body; only the optional stored diagnostic
copy is capped at 65536 characters, so large HTML templates remain ingestible.
Unsupported formats can still be marked processed and require controlled reprocessing
when support is added. Large historical scans can span several executions.
A manual sync processes one batch and returns its saved movement summaries.

PostgreSQL transaction-level advisory locks serialize equal user/hash ingestion.
Batch locks are acquired in stable order. The existing unique index remains the
final constraint. Input and export limits are in [the API contract](../architecture/contracts.md).
Cross-source deduplication still depends on matching hashes; this change does not
merge different email and Android identities automatically.

## Remote MCP for ChatGPT

The optional Streamable HTTP endpoint uses the current FinTrack HTTPS origin
and OAuth authorization code with S256 PKCE. Spring Security handles OAuth.
FinTrack uses its existing verified Google login and asks for consent for
`fintrack.monthly.read`. The existing local token issuer uses a separate
credential and authentication path.

1. Apply [the OAuth storage migration](../../scripts/migrations/20261228_mcp_oauth.sql)
   to the confirmed database, using the usual production schema procedure.
   The two tables store OAuth authorizations and consent through restarts.
   The migration enables row-level security and removes the Supabase Data API
   roles' access to both tables. It grants access to the dedicated
   `fintrack_app` database role when present. For another backend role
   without ownership or BYPASSRLS, grant only SELECT, INSERT, UPDATE and
   DELETE on those tables and add policies restricted to that role.
2. In private Render settings, set `MCP_REMOTE_ENABLED=true`, a dedicated
   `MCP_OAUTH_CLIENT_ID`, the matching bcrypt hash as
   `MCP_OAUTH_CLIENT_SECRET_HASH` (including the Spring `{bcrypt}` prefix),
   and `MCP_OAUTH_REDIRECT_URI` to the exact callback shown by the ChatGPT
   connector. Use a dedicated random connector secret and enter its plaintext
   only in ChatGPT's secure OAuth configuration. Keep all resolved credentials
   out of Git, chat and logs. The issuer is `APP_SERVER_PUBLIC_URL` as an
   HTTPS origin without a trailing slash.
   With Docker, `docker run --rm -it httpd:2.4-alpine htpasswd -nBC 12 fintrack-chatgpt`
   prompts privately for the secret. Prefix the hash after the colon with
   `{bcrypt}` before saving it in Render.
3. Deploy the same service and check the protected resource metadata at
   `/.well-known/oauth-protected-resource/mcp`. An anonymous request to
   `/mcp` must return 401 with the metadata location. Follow the
   [ChatGPT setup instructions](../../mcp/README.md#connect-chatgpt-web)
   and compare the four totals with the panel for the same month.

Access tokens last 15 minutes and are valid for `/mcp` only. OAuth renewal
rotates refresh tokens. ChatGPT can revoke the grant through the OAuth
revocation endpoint when using the configured client credentials.

## Scheduled wake-up on Render Free

The [FinTrack warm-up workflow](../../.github/workflows/fintrack-warmup.yml) makes
a public GET to the dashboard at 07:55 and 15:55 America/Lima. Each request
waits up to 120 seconds. If the first fails or returns a page without the
FinTrack dashboard markers, the workflow waits 60 seconds and tries once more.
It sends no credentials.

Set the cron-job.org schedule in America/Lima to
`*/10 8-13,16-22 * * *`, with requests from 08:00 through 13:50 and from
16:00 through 22:50. It maintains activity in those two windows. The GitHub
workflow only wakes the service before each window. Scheduled GitHub runs
can be delayed. After merging to the default branch, use **Actions → Warm up
FinTrack → Run workflow** to check the result independently of the two
scheduled runs.

## Verification and rollout

Use the local [persistence runner](../../scripts/checks/test-persistence.ps1) to
reproduce all three opt-in suites and the repeatable incremental migration tests
in a newly created temporary PostgreSQL cluster. Actual local results and their
limits are recorded in [validation evidence](persistence-progress.md).

Run [the documented checks](local.md#backend-verification) against disposable
databases. `DeploymentPersistenceTest` applies the empty schema and starts a
production-profile context with fake credentials, validating concurrent retries,
tenant isolation, batches and cursor updates. CI provisions fresh databases for
this test, `AppTests` and classification, each in its own disposable
database. Reusing the deployment test schema intentionally fails initialization.

Build the service image from the repository root with
`docker build -f docker/Dockerfile.api -t fintrack .`. It builds the dashboard with
Node.js 24 and packages the API with Java 21. The runtime uses America/Lima and
caps the heap at 60% of available container memory. Allow additional memory for
threads and the JVM and set resource limits in the hosting provider.

After deployment, verify that `/` serves the dashboard, its assets load, and an
anonymous request to `/api/v1/transactions` returns `401`. Then verify Google
login/replay rejection, two-user isolation and a
synthetic device sync on the actual HTTPS domain. Authorize any real ingestion
separately, then verify it before enabling the scheduler. Keep database backups and
test restoration. Reverse-proxy behavior, provider TLS, real Google consent and
phone connectivity require checks on the selected host.
