# Project progress

Updated: December 20, 2026. This is the entry point for current work, not a release
history or a replacement for Git. Validate it against `git status` and the current
diff before resuming; working copies can contain newer or unrelated changes.

## Product baseline

FinTrack captures authorized Android notifications and user-scoped bank email,
then provides transaction classification and cashflow analysis.
See [README](../README.md), [architecture](architecture/overview.md) and
[development](development/local.md) for behavior, boundaries and execution.

| Area | Current evidence | Remaining acceptance |
| --- | --- | --- |
| Android capture | FinTrack 1.3.10 (23): provider-extension dispatch, release HTTPS, redirect protection and credential-backup exclusions; 83 JVM tests per debug/captureTest/release variant passed, APK metadata verified and `android-v1.3.10` published on GitHub Releases (`fintrack.apk`). Prior 1.3.2â€“1.3.9 reboot/Doze and cleanup evidence is retained in the detailed record. | Hosted CI for the latest commit, full lifecycle rerun, deployed HTTPS, real backup/transfer and physical/OEM acceptance remain. See [capture progress](android/capture-progress.md). |
| Backend/dashboard | Ingestion provenance and all three persistence suites passed against isolated PostgreSQL. The local runner and initializer reproduce setup/checks. See [validation evidence](development/persistence-progress.md). | Hosted CI has not run for the current uncommitted changes. No production migration, live OAuth or end-to-end synchronization was performed. |
| Agent knowledge | Shared root/module instructions and this progress index are intended to travel with the repository. | Local skills remain ignored pending selective review. Agent restart evaluations are not automated. |

## Current checkpoint: Remote FinTrack MCP with OAuth

- Codex, Spring API. The [remote MCP rollout](development/deployment.md#remote-mcp-for-chatgpt)
  adds optional Streamable HTTP on `/mcp`, OAuth discovery, Google sign-in
  with consent and a single monthly read scope. Its opaque tokens use
  PostgreSQL authorization storage. The local stdio path remains available.
- All 402 API tests passed on disposable PostgreSQL, including the real HTTP
  flow with simulated Google sign-in, PKCE, consent, refresh and revocation.
  The test checked dashboard parity and isolation between synthetic users.
  All six stdio regression tests passed. The dashboard built and its 190
  tests passed with a 15-second limit on the retry after an initial timeout.
- The OAuth storage migration was applied to the FinTrack Supabase project.
  Both tables and their indexes were verified. RLS restricts access to the
  backend role, and the Supabase Data API roles have no privileges on either
  table. Both tables were empty after migration.
- Publishing the code, configuring the exact OAuth callback in Render and
  comparing November 2026 from ChatGPT web are pending.

## Current checkpoint: Scheduled FinTrack wake-up

- Codex, deployment workflow. [GitHub Actions](../.github/workflows/fintrack-warmup.yml)
  is configured to wake the Render service at 07:55 and 15:55 America/Lima.
  It checks for the dashboard with a 120-second limit per request and retries
  once after a 60-second pause. The ten-minute cron-job.org schedule is
  documented for the 08:00–14:00 and 16:00–23:00 windows.
  See [deployment notes](development/deployment.md#scheduled-wake-up-on-render-free).
- The live dashboard returned HTTP 200 with both expected markers. The workflow's
  Bash step passed simulated first-attempt success, recovery on retry and
  failure after two timeouts. Activation on the default branch and the first
  hosted run remain pending.

## Current checkpoint: FinTrack MCP reads monthly totals from the API

- December 20, Codex, branch `fintrack-mcp`. The settings view issues a
  15-minute token for the [monthly summary route](architecture/contracts.md#mcp-monthly-summary).
  The local [MCP server](../mcp/README.md) uses it for one read-only tool,
  `resumen_mensual`, and keeps the October 2026 demo available without configuration.
- The disposable PostgreSQL run built the backend and passed 401 tests and
  eight migration checks. It compared the MCP route with dashboard period
  analytics and verified tenant isolation and rejection on other protected routes.
  The official MCP client passed six tests over stdio, including a simulated HTTP
  API, exact decimal arithmetic, rejected credentials and redirect handling.
  The dashboard passed 190 tests, lint and build. A Chrome smoke test issued
  a synthetic token and checked the panel at widths of 390 and 1440 pixels.
- The local MCP was tested against the deployed API using an authorized account
  for November 2026. The period, currency and all four totals matched the panel.

## Current checkpoint: Merchant frequency ranks the full expense period

- December 20, Codex, API and dashboard. Analysis returns separate lists of
  up to five merchants by amount and by frequency. Both rank active expenses
  in the authenticated user's selected period. The amount ranking remains
  available on an older API that omits the frequency field.
- PostgreSQL and dashboard regressions cover a merchant outside the amount
  ranking that leads by frequency. The API test also verifies ties, the share
  of period spending, and exclusion of other users, other periods, income
  and internal transfers. All 400 API tests and eight migration checks passed
  on disposable PostgreSQL. All 189 dashboard tests, lint and build passed.
- The automatic approval review could not launch the planned Chrome check
  because the usage limit was reached. Browser verification and deployment
  remain pending.

## Current checkpoint: Payment groups open their matching expenses

- December 20, Codex, dashboard and API. Selecting a group in `Medios de pago`
  opens its expenses for the same period, using the channel and stored card
  suffix. Missing and blank suffixes form one group per channel. Listing,
  totals and CSV apply the same filters. Removing or changing the payment
  filter clears the suffix.
- The dashboard regression reproduced two cards opening the same channel
  query. All 188 dashboard tests, lint and build passed. A Chrome check at
  1440 and 390 pixels exercised two cards on the same channel, their visible
  totals and their CSV requests with a simulated API.
- The authenticated HTTP regression on disposable PostgreSQL verified that
  the payment breakdown, paginated totals and CSV respect the selected
  channel and suffix. It covered leading zeros, historical spacing and case,
  missing suffixes, different flows and another user's card. All 399 API
  tests and eight migration checks passed. The API and dashboard update are
  verified locally and await deployment together.

## Current checkpoint: Weekly analysis opens the matching expense movements

- December 20, Codex, dashboard. Selecting a week starts a fresh expense
  query with that week's visible dates. Previous search, filters and sort
  are cleared, and the list starts on its first page. Daily and weekly
  drill-downs share the date-range filter logic.
- The dashboard regression reproduced the inherited income filter and
  search. It now verifies the expense-only query and date cutoff after leaving
  a later page of filtered income. All 185 dashboard tests, lint and build
  passed. Chrome at 1440 and 390 pixels exercised the compiled drill-down with
  a simulated API, using the keyboard on desktop and selecting the row on mobile.
- Verified locally. Deployment is pending.

## Current checkpoint: Analytics closes periods at the last stored microsecond

- December 20, Codex, API Analytics. Current and previous period end bounds use
  the last PostgreSQL microsecond of the final day. The API returns the same
  inclusive bounds it queries so Movements can reuse them.
- The PostgreSQL regression reproduced a February total of S/ 114.00 instead
  of S/ 14.25. It places one synthetic expense at the final microsecond of
  February 29 and another at midnight on March 1, then checks both periods,
  the comparison, expense breakdowns and the movement drill-down.
- Verified locally with 397 API tests and eight migration checks in disposable
  PostgreSQL, 184 dashboard tests, dashboard lint and build, and 18 script
  regression groups. Deployment is pending.

## Current checkpoint: Gmail imports movements in soles

- December 20, Codex, verified locally. Completed the first project-review
  fix. Gmail ingestion requires confirmed PEN before storing a movement.
  Recognized receipts with another or missing currency leave the financial
  ledger untouched and use the existing per-user processed marker so the
  Gmail scan can continue. The sync response, dashboard and logs report the
  number of omitted receipts without revealing receipt details.
- A synthetic authenticated HTTP test reproduced both USD and PEN being
  saved before the fix. With the fix, it verified the PEN-only total, the
  omission count, scan advancement, retry deduplication and isolation between
  two users. All 396 API tests and eight migrations passed on disposable
  PostgreSQL. All 184 dashboard tests, lint and build passed. The compiled
  dashboard showed the notice in Settings and the header at 1440 and 390 pixels
  using synthetic responses.
- Historical entries were left untouched. A follow-up audit needs receipt
  evidence linked to the user. Deployment and live Gmail validation are
  pending.

## Project review at 86d8264

- December 20, Codex review of the API, dashboard and Android. The findings
  below describe the reviewed revision.
- Email ingestion discards the detected currency, so USD amounts enter the
  same totals displayed as PEN. Address this first. Review how to identify
  affected historical entries before changing stored financial data.
- Analytics uses inclusive day and month cutoffs at nanosecond precision.
  The installed PostgreSQL JDBC driver rounds them to the following midnight,
  while the Movements month filter uses the last representable microsecond.
- Synthetic dashboard checks reproduced two filter issues. Selecting an expense
  week can keep an earlier income filter. Separate cards of the same channel
  open the same Movements query. Merchant frequency reorders only the five
  merchants selected by expense amount.
- Dashboard lint, build and 182 tests passed. The first run hit one test
  timeout. The isolated test file and a full run with four workers passed.
  Vite reported a 513 kB minified JavaScript chunk. The API passed 392 tests
  and eight migration checks against disposable PostgreSQL databases. Android
  passed 105 JVM tests per variant (debug, captureTest and release), and debug
  APK assembly succeeded. All 18 script
  regression groups passed. Live Gmail, devices and hosted CI remain unverified.

## Current checkpoint: Supabase table access restricted in production

- December 12, Supabase project FinTrack. Applied migration
  `20261212170930_revoke_fintrack_table_access_from_api_roles`, which revoked
  table grants for `anon` and `authenticated` on the eight FinTrack tables.
  The migration checks the API roles and the application's effective privileges
  in the same transaction. No role membership, sequence grants, RLS policies,
  default privileges or financial data were changed.
- Independently verified that neither API role can access the eight tables,
  `fintrack_app` retains CRUD access and all seven sequence permissions needed
  to generate IDs, and five JDBC connections remained open. PostgreSQL recorded
  six additional successful table reads under `fintrack_app` between two
  post-migration snapshots. The deployed web login loaded and unauthenticated
  Movements access was rejected. No post-migration database permission errors
  were found in the reviewed Render and PostgreSQL logs. The browser check had
  no authenticated session, and no production insert was tested.

## Current checkpoint: Movement totals follow the active filters

- December 12, dashboard scope (`TransactionTable`, `TransactionsView`, `App`,
  `useFinance`). Rows, the result count and totals come from the active query.
  A new query shows a loading state until it completes. If it fails, its retry
  action repeats the same query. The empty state is reserved for confirmed empty
  results.
- `finance-reliability.test.tsx` reproduced the stale total before the fix and
  now verifies a search with a delayed response, a failure and a successful retry.
  `npm test` (182 tests), `npm run lint` and `npm run build` passed. The compiled
  dashboard passed the same flow in Chrome at 1440 and 390 px with synthetic API
  data. No deployment was performed.

## Current checkpoint: Android capture review notice removal (1.9.1)

- December 12, Android scope (`DashboardScreen`, capture inbox DAO and diagnostics).
  Removed the review badge and list. The pending count covers only observations
  awaiting processing. Ambiguous observations still cannot create or upload a
  financial movement and appear only as generic events in capture diagnostics.
  The local database schema and retention behavior are unchanged.
- Updated `CaptureInboxTest` to verify that the pending count is scoped and drops
  after processing malformed captures without creating movements. A synthetic
  SQLite check passed for existing review rows and multiple owners. All 105 JVM
  tests passed per Android variant (debug, captureTest and release), and the debug
  and instrumentation APKs built successfully. The debug APK reports `1.9.1 (30)`
  and contains the generic diagnostic message without the old review controls.
  The dashboard build and 181 tests passed. The next acceptance check is to run
  `CaptureInboxTest` and inspect Home on an authorized test device. No device
  installation or publication was performed.

## Current checkpoint: Android Gradle CI reliability fix

- November 27, scope: Android build configuration (`android/settings.gradle.kts`,
  `android/gradle/gradle-daemon-jvm.properties`). Removed the unused
  `org.gradle.toolchains.foojay-resolver-convention` settings plugin (which
  caused cold CI runs to fail whenever `plugins.gradle.org` had transient errors)
  and removed `gradle-daemon-jvm.properties` (`toolchainVersion=25`) so Gradle
  uses the configured JDK directly without external Foojay downloads or Kotlin
  JVM 25 target fallback warnings.
- Verified locally: `.\gradlew.bat testDebugUnitTest testReleaseUnitTest`
  passed without external Foojay toolchain lookups or JDK 25 target warnings.

## Current checkpoint: Analysis view interactivity and pattern breakdowns

- November 27, scope: dashboard (`MyMoneyView`, `ExpenseHighlights`,
  `ExpenseTrendChart`). Made `Datos destacados` peak cards (`Mayor gasto
  registrado` and `Día con más gastos registrados`) clickable drill-downs into
  `Movimientos` and added zero-expense days count; added a dashed daily-average
  reference line in the `Diario` SVG chart and a new `Lun–Dom` weekday pattern
  breakdown in `ExpenseTrendChart`; added proportional progress bars and a
  `Monto | Frecuencia` sort toggle in `¿Dónde gastaste más?`.
- Verified locally: UI tests (`expense-highlights.test.tsx`,
  `expense-trend.test.tsx`, `analysis-view.test.tsx`), lint and production
  build.

## Current checkpoint: Android in-app self-update via GitHub Releases (1.9.0)

- November 27, scope: GitHub release script (`publish-android-release.sh`) and
  Android (`1.9.0 (29)`). Updated `publish-android-release.sh` to generate and
  upload `version.json` (`versionName`, `versionCode`, `downloadUrl`, `sha256`)
  alongside `fintrack.apk` on every release. Added `FileProvider`,
  `REQUEST_INSTALL_PACKAGES`, `AppUpdater` (checks GitHub Releases CDN directly
  so updates work even when Render is sleeping, enforces trusted HTTPS GitHub
  URL and SHA-256 verification before launching the Android package installer),
  unit tests in `AppUpdaterTest`, an update banner in `Inicio`, and an
  `Actualizaciones` card in `Ajustes`.
- Verified locally: `.\gradlew.bat testDebugUnitTest assembleDebug` passed
  (105 unit tests, `app-debug.apk`, version `1.9.0 (29)`). Release workflow
  publication (`version.json` + signed `fintrack.apk`) and physical device
  in-app update test remain pending.

## Current checkpoint: Android quick manual movement entry (1.8.0)

- November 27, scope: API (`JwtAuthFilter`) and Android (`1.8.0 (28)`). Allowed
  `X-Device-Token` on `POST /api/v1/transactions/manual` (write-only, keeping
  reconciliation/read endpoints web-only; covered in `JwtAuthFilterTest`). Added
  offline-first manual entry in Android (`ManualEntry`, `ManualEntryTest`,
  `ManualTransactionDto`, `ApiClient.createManual`, `TransactionSynchronizer`
  routing `manual:<uuid>` hashes to `/manual` with idempotent `requestId`),
  floating `+` button and `ManualEntryBottomSheet` on `Inicio`/`Movimientos`,
  and human payment-method labels in `ChannelDisplay`.
- Verified locally: backend `JwtAuthFilterTest` and Android
  `.\gradlew.bat testDebugUnitTest assembleDebug` passed (`app-debug.apk`,
  version `1.8.0 (28)`). Physical device and release APK acceptance remain
  pending.

## Current checkpoint: Movements table sorting by amount and date

- November 27, scope: API and dashboard (`TransactionController`, `api.ts`,
  `TransactionsView`, `TransactionTable`). Added allowlisted `sort` parameter
  (`transactionDate,desc|asc`, `amount,desc|asc`) on `GET /api/v1/transactions`
  with `400` rejection for unknown sort keys, and added interactive `Fecha` and
  `Importe` column sort headers with `aria-sort` in `TransactionTable`.
- Verified locally: backend `TransactionReviewControllerTest`, UI tests, lint
  and production build.

## Current checkpoint: dashboard Block A interactivity improvements

- November 27, scope: dashboard (`HomeView`, `App`, `useFinance`,
  `TransactionDetailModal`, `PeriodSelector`). Made Home summary cards
  (`Gastos del mes`, `Entradas del mes`) and `Mayor rubro` clickable drill-downs
  into `Movimientos`, added an actionable uncategorized-expenses banner on Home,
  added a quick `Agregar movimiento` button in Home opening
  `ManualTransactionModal`, added previous/next movement navigation buttons and
  `Alt+↑/↓` + `J/K` shortcuts in the `Movimientos` detail sidebar, and added an
  `Ir al mes actual` shortcut inside `PeriodSelector`.
- Verified locally: UI tests (including new regression tests in
  `home-interactivity.test.tsx`, `transaction-sidebar.test.tsx` and
  `navigation-accessibility.test.tsx`), lint and production build.

## Current checkpoint: Android UI/UX refresh and reliability controls (1.7.0)

- November 25, scope: Android (`1.7.0 (27)`). Aligned Android theme palette with
  the web dashboard (`Canvas #F5F6F8`, `BrandBlue #2C4F99`, `Ink`, `Muted`,
  `Line` and semantic soft status tones), upgraded bottom `NavigationBar` icons
  with selected pill and filled states, unified Home capture/sync status into a
  compact status card with 2-step setup checklist, added `ChannelDisplay`
  human-readable channel formatting (`ChannelDisplayTest`), semantic movement
  status badges, `ModalBottomSheet` movement details, `PullToRefreshBox` on
  Home/Movements, battery optimization status + settings shortcut in Ajustes,
  and batch confirmation (`assignAllReviewedEntries`) for unassigned movements.
- Verified locally: `./gradlew.bat testDebugUnitTest assembleDebug` passed
  (`app-debug.apk`, version `1.7.0 (27)`). Visual/device inspection and release
  APK signing/deployment remain pending.

## Current checkpoint: dashboard UI consistency and Rules visual polish

- November 25, scope: dashboard (`App`, `SyncStatus`, `HomeView`, `MyMoneyView`,
  `TransactionsView`, `CategoriesView`, `ClassificationRulesView`, `index.css`).
  Hid the duplicated desktop section title in the sticky header (retained on
  mobile), compacted the header mobile-pairing action, grouped `SyncStatus` into
  a clean pill with tighter line spacing, unified the `<h1>` scale across all
  views (`text-2xl font-semibold sm:text-3xl`), replaced the remaining legacy
  `violet-accent` wallet color in `HomeView` with `positive` (removing the
  unused token), modernized `ClassificationRulesView` with semantic status pills,
  priority badges, colored category chips and structured action buttons, and
  replaced hidden scrollbars with subtle thin scrollbars in `index.css`.
- Verified locally: UI tests, lint and production build. Visual browser
  inspection pending via `npm run dev` in `ui`.

## Current checkpoint: SettingsView layout and provider-neutral styling

- November 25, scope: dashboard (`SettingsView`, `PhoneReceptionPanel`). Replaced
  the duplicated `Configuración` heading with `Fuentes de movimientos`, arranged
  the Gmail and Android phone source cards in a responsive 2-column desktop grid
  (`lg:grid-cols-2 lg:items-start`), replaced the legacy Yape-associated
  `violet-accent` color on the phone card/button with FinTrack's `brand` palette,
  moved Gmail status refresh to an accessible icon button beside the status badge,
  and aligned the `PhoneReceptionPanel` block with the Gmail details panel.
- Verified locally: 175 UI tests, lint (0 errors) and production build (`vite build`).
  Visual browser inspection pending via `npm run dev` in `ui`.

## Current checkpoint: LoginView copy and layout refinement

- November 25, scope: dashboard (`LoginView`). Replaced generic landing copy with
  FinTrack-specific, provider-independent messaging (`Tus gastos al día, sin
  anotarlos a mano.`), structured the three core value pillars with icons and
  concise descriptions (automatic/manual capture, own-transfer separation,
  classification rules), added the Google mark to the sign-in button, and
  expanded the login card with concise privacy/trust notes (read-only bank
  receipts, no bank passwords, optional Android pairing).
- Verified locally: 175 UI tests, UI lint (0 errors, existing warnings in other
  files) and production build (`vite build`) passed. Visual browser inspection
  was not performed in this session; reload the UI (`npm run dev` in `ui`) to
  review desktop and mobile layouts.

## Current checkpoint: Scotiabank Peru and Plin provider support

- November 24, scope: API and Android (Phase 3). Added `ScotiabankEmailParser` with
  strict `from:` Gmail discovery clauses (`scotiabank.com.pe`, `scotiabank.pe`),
  official domain allowlist, `SCOTIABANK_`-prefixed hash seeds,
  `TARJETA_CREDITO_SCOTIABANK`, `TARJETA_DEBITO_SCOTIABANK` and
  `SCOTIABANK_TRANSFERENCIA` in `ChannelType`, and support for Scotiabank cards,
  transfers, own-card repayments (`OWN_CARD_PAYMENT`) and `PLIN`. Added
  `ScotiabankNotificationParser` for `com.scotiabank.peru` in `standard` Android
  builds (`1.6.0 (26)`), scoped to incoming Plin push notifications so card/transfer
  emails from Gmail are not duplicated. No database migration required.
- Verified locally: 361 database-free backend tests (`verify-all.ps1`), 175 UI tests,
  UI lint and production build, Android unit tests (`debug`, `release`, `captureTest`)
  and APK assemblies (`debug`, `release`). Remaining acceptance: live Gmail/push format
  validation with real Scotiabank receipts, hosted CI and Render/APK deployment.

## Current checkpoint: GitHub repository overview

- November 25, scope: public description, topics and documentation. GitHub
  highlights the Peruvian cash flow workflow and supported receipt sources. The
  README opens with the dashboard and APK links, then covers provider support,
  architecture, and local setup. The interactive Archify overview links to the
  current source snapshot and is generated in the local `.archify` directory.
- The README embeds the Archify SVG in the architecture section and starts
  with the project heading. Verified the live metadata, dashboard and APK links,
  README references, Archify gates, and embedded SVG loading in light and dark
  browser modes. The SVG and README update await a Git push.

## Current checkpoint: BBVA Peru and Plin provider support

- November 24, scope: API and Android (Phase 2). Added `BbvaEmailParser` with strict
  `from:` Gmail discovery clauses (`bbva.com`, `bbva.pe`, `bbvacontinental.pe`),
  official domain allowlist, `BBVA_`-prefixed hash seeds, `BBVA_TRANSFERENCIA` in
  `ChannelType`, and support for BBVA credit/debit cards, transfers, own-card
  repayments (`OWN_CARD_PAYMENT`) and `PLIN`. Added `BbvaNotificationParser` for
  `com.bbva.nxt_peru` in `standard` Android builds (`1.5.0 (25)`), scoped to
  incoming Plin push notifications so card/transfer emails from Gmail are not
  duplicated. No database migration required.
- Verified locally: 354 database-free backend tests (`verify-all.ps1`), 175 UI tests,
  UI lint and production build, Android unit tests (`debug`, `release`, `captureTest`)
  and APK assemblies (`debug`, `release`). Remaining acceptance: live Gmail/push format
  validation with real BBVA receipts, hosted CI and Render/APK deployment.

## Current checkpoint: Interbank and Plin provider support

- November 24, scope: API and Android (Phase 1). Added `InterbankEmailParser`
  with strict `from:` Gmail discovery clauses (`interbank.pe`, `interbank.com.pe`,
  `netinterbank.com.pe`), transactional subdomain allowlist (excluding `novedades`
  and `eecc`), `INTERBANK_`-prefixed hash seeds, `INTERBANK_TRANSFERENCIA` in
  `ChannelType`, and support for Interbank credit/debit cards, transfers, own-card
  repayments (`OWN_CARD_PAYMENT`) and `PLIN`. Added `InterbankNotificationParser`
  for `pe.com.interbank.mobilebanking` in `standard` Android builds (`1.4.0 (24)`),
  scoped to incoming Plin push notifications so card/transfer emails from Gmail are
  not duplicated. No database migration required.
- Verified locally: 347 database-free backend tests (`verify-all.ps1 -SkipUi -SkipAndroid`),
  175 UI tests, UI lint and production build, and Android debug unit tests/APK assembly.
  Remaining acceptance: live Gmail/push format validation with real Interbank receipts,
  hosted CI and Render/APK deployment.

## Current checkpoint: monthly overview loading

- November 23, scope: dashboard. Inicio loads monthly totals and payment channels
  independently of recent movements. Placeholders reserve card space on the first
  visit. Each query keeps up to six periods per signed-in user and refreshes saved
  responses in the background on revisit. Movement changes and web Gmail sync
  invalidate the period cache. See the [dashboard guide](../ui/README.md#monthly-overview-loading).
- Verified locally: 175 dashboard tests, the production build and lint with
  existing warnings. Chrome at 1440, 390 and 320 pixels verified both response
  orders, stable card heights and cached month navigation using simulated data.
  Publishing and verification on Render remain pending.

## Current checkpoint: Android release publishing

- November 23, scope: GitHub Actions and installer delivery. The Android Release
  workflow tests, packages, signs and verifies one `fintrack.apk` per Android
  version on `main`. It publishes each new version as latest and checks the
  previous certificate and version code. See [Android releases](android/releases.md).
- Verified locally: 83 release tests, the unsigned 1.3.10 build (23), and a
  signed APK with a disposable certificate. A simulated GitHub API covered the
  first publication, missing secrets, an existing release, retrying a draft,
  a valid version increase, and rejection of a reused version code or new key.
- GitHub published [Android 1.3.10](https://github.com/Fran0808/fin-track/releases/tag/android-v1.3.10).
  The stable download returned HTTP 200 with `fintrack.apk`. The published
  release and future releases use the title **FinTrack Android**. `VITE_ANDROID_APK_URL` is now configured in Render for dashboard builds.

## Current checkpoint: Android onboarding in the dashboard

- November 23, scope: dashboard. The pairing dialog presents the Android
  installer and QR instructions first. Manual setup exposes separately copyable
  fields, and replacing a code still requires confirmation. The download uses
  a configured HTTPS link to a signed APK. See [installer configuration](development/deployment.md#android-installer-download).
- Verified locally: 170 UI tests, production build with and without a synthetic
  URL, and lint with existing warnings. Chrome verified the dialog at 1440,
  390 and 320 pixels wide with synthetic data, including the disclosure, scroll,
  Escape dismissal and focus return. `VITE_ANDROID_APK_URL` is configured in Render; deploying the latest commits and verifying the live download on Render remain pending.

## Current checkpoint: bank and wallet extensions

- November 23, scope: API, dashboard, and Android. The registered email readers
  supply Gmail search terms, and a saved page token belongs to one search window
  and page size. Android dispatches by explicitly authorized package and readers
  supply their channel. The API publishes shared channel labels and kinds and
  lists the current user's channels for movement filters. Existing channel codes
  are preserved. See [provider extension](architecture/overview.md#provider-extension).
- Verified locally: 369 backend tests with disposable PostgreSQL, SQL migration
  regressions, the backend package, and 109 focused authentication cases after
  adding coverage of the new endpoint. The dashboard passed 163 tests and its
  production build; lint reported existing warnings. Android passed 83 JVM tests
  in each of debug, captureTest and release. Android instrumentation tests compiled.
  APK metadata confirmed 1.3.10 (23).
- Publish the API and dashboard together. This change needs no database migration.
  Hosted CI, live Gmail synchronization and physical Android acceptance remain.
  New readers discover messages from the current mailbox cursor; historical
  imports require controlled reprocessing.

## Current checkpoint: stable movement details

- November 21, scope: dashboard. Known origins appear immediately and a capture
  shows the reconciliation card below its category once a linked manual entry
  is available. The docked detail preserves table column widths and scrolling.
- Verified locally: 158 UI tests, lint with warnings and the production build.
  Chrome checks at 1920, 1440, 1280 and 390 pixels used simulated data and delayed
  responses to cover the Home modal, the movement sidebar and narrow drawer,
  linked and unlinked captures, and switching rows while a request is pending.
- Next: publish the change through GitHub and verify the dashboard on Render.
- Follow-up: the movement detail keeps `Registro` visible when the origin
  request returns an email receipt reference. Verified with 163 UI tests,
  including a delayed response, the production build and lint with warnings.

## Current checkpoint: resumable Gmail synchronization

- November 21, scope: backend, database and dashboard. Gmail imports save their
  search window, page and retry time per connected user. Each execution bounds
  its downloads. The dashboard shows pending work and the retry time.
- Verified locally: 367 backend tests, SQL migration regressions on disposable
  PostgreSQL, 160 dashboard tests, lint with warnings and production builds.
  Simulated Gmail requests covered resumption and cooldown. Persistence tests
  covered isolation between users and rejecting stale writes.
- Production rollout requires the
  [Gmail checkpoint migration](../scripts/migrations/20261121_gmail_scan_checkpoint.sql)
  before deploying the backend. Applied in Supabase. Render deployed `cd5351f`
  and the saved page advanced on a manual attempt. A full sweep remains pending.
- Follow-up: partial progress now updates the attempt timestamp and clears a
  prior error. The dashboard displays the result next to the action and uses
  the same pending and pause states in the header and settings.
  Verified locally with 367 backend tests, migration regressions, 160
  dashboard tests, lint with existing warnings and production builds. Publish
  the follow-up and verify a manual batch in Render. Render logs on `c47491f`
  confirmed two successful continuations still required separate clicks.
- Manual synchronization now continues through pending batches from a single
  click while the authenticated dashboard is open. It shows completed batches,
  spaces requests, and stops on provider pause, error, completion or logout.
  Verified locally with 163 UI tests, including simulated batches, pauses and
  cancellation, plus the production UI build and lint with existing warnings.
  Remaining acceptance: publish and verify a single manual session in Render.

## Current checkpoint: Gmail synchronization failures and overlapping requests

- November 21, owner/scope: current chat. Manual and scheduled Gmail scans now
  share a per-user guard within one API instance. A concurrent manual request
  returns `409`, and the scheduler skips an active scan without writing a failure.
  The Gmail client recognizes quota-related `403` responses as rate limits and
  logs only the status and allowlisted reason. The email API returns specific
  messages for provider failures. See the [source diagnostics](domain/source-diagnostics.md).
- Verified locally: 363 backend tests and eight SQL migration regressions passed
  using disposable PostgreSQL and disabled email scheduling. The backend package,
  157 dashboard tests and production dashboard build passed. Gmail responses were
  simulated, including quota and access denials, overlapping requests and recovery.
- Remaining acceptance: publish the patch and verify the new diagnostics on
  Render if Gmail rejects another request. The original provider reason could not
  be recovered from the previous logs.

## Current checkpoint: dashboard and API on the same Render origin

- November 19, owner/scope: current chat. The Docker image builds the Vite
  dashboard and embeds it in the Spring Boot JAR. The authentication filter
  permits read requests for the dashboard and its static files.
- Verified locally: 321 backend tests without a database, 157 dashboard tests,
  production dashboard build and lint with existing warnings. The packaged JAR
  started with the `prod` profile against disposable PostgreSQL and Gmail
  scheduling disabled. The dashboard and its assets returned `200`, the
  anonymous transactions endpoint returned `401`, and the Google OAuth entry
  returned an authorization URL with a secure session cookie.
- Remaining acceptance: Docker engine unavailable for the local image build.
  Deploy the commit in Render and verify Google sign-in and the migrated
  dashboard on the configured HTTPS origin. See [deployment](development/deployment.md).

## Current checkpoint: keyboard shortcut navigation for transaction search

- November 4, owner/scope: current chat; user-selected search usability enhancement (Option B).
  Added global `/` shortcut in `TransactionFilters` to immediately focus and select the transaction
  search input from anywhere on the page (ignored while typing in other form fields). Rendered
  subtle `<kbd>/</kbd>` key badge inside the input when empty. Added `Escape` handling to clear active
  search text or blur the search field when already cleared.
- Verified for automated UI scope: 157 tests across 27 test files passed; production UI build succeeded
  in 557ms (`npm run build --prefix ui`).

## Current checkpoint: descriptive csv export naming by period and filters

- November 4, owner/scope: current chat; user-selected export file naming improvement (Option 4).
  Replaced generic timestamped filename (`fintrack_movimientos_YYYY-MM-DD.csv`) with contextual,
  descriptive filenames generated by `formatExportFilename()` in `formatters.ts`. Files now reflect
  the active scope:
  - Monthly view: `fintrack_movimientos_<mes>_<aÃ±o>.csv` (e.g. `fintrack_movimientos_octubre_2026.csv`).
  - Filtered by merchant/category: includes sanitized slugs (e.g. `_starbucks_`, `_comida_y_bebidas_`).
  - Filtered by flow type: includes `_gastos_`, `_entradas_` or `_transferencias_`.
  - Custom range/day: `_YYYY-MM-DD_al_YYYY-MM-DD.csv` or `_YYYY-MM-DD.csv`.
  - All history: `_historico_YYYY-MM-DD.csv`.
- Verified for automated UI scope: 156 tests across 27 test files passed; production UI build succeeded
  in 570ms (`npm run build --prefix ui`).

## Current checkpoint: collapse rule priority under progressive disclosure

- November 4, owner/scope: current chat; user-requested simplification of rule creation forms.
  Moved numeric priority input into a collapsible `<details>` section labeled "Opciones avanzadas"
  with a concise micro-explanation ("Menor nÃºmero se evalÃºa primero cuando coinciden varias reglas.")
  both in `CreateClassificationRuleModal` (transaction details) and `ClassificationRulesView` (management).
  Default remains 100 so regular rule creation requires no extra inputs or cognitive overhead.
- Verified for automated UI scope: 151 tests across 27 test files passed; production UI build succeeded
  in 569ms (`npm run build --prefix ui`).

## Current checkpoint: automatic email sync recovery on transient failures

- November 4, owner/scope: current chat; user-reported false red email sync indicator on app startup.
  Added single-retry resilience in `EmailIngestionService` for `TEMPORARY` transport errors and
  stale `AUTH_REQUIRED` (401) access tokens (forcing a token refresh via `GoogleOAuthService.refreshAccessToken()`
  before recording a sync failure). On the frontend (`useFinance.ts`), if the initial status check
  reports a recoverable failure (`lastSyncFailed: true` excluding `AUTH_REQUIRED`, `ACCESS_DENIED`,
  and `RATE_LIMITED`), the hook automatically triggers a silent recovery sync once per session, and
  retries status lookup after 3s if the initial status request fails during startup.
- Verified for automated backend and UI scope: 310 backend tests passed (`verify-all.ps1 -SkipUi -SkipAndroid`),
  151 UI tests across 27 test files passed, and production UI build succeeded (`npm run build --prefix ui`).

## Current checkpoint: weekly expense trend horizontal pacing breakdown

- October 30 / November 4, owner/scope: current chat; user-requested redesign of weekly expense trend.
  Replaced vertical column cards with a horizontal pacing breakdown list (Option 1), refined to match
  FinTrack's native bar style (`h-2.5 rounded-full` CSS bars without SVG aspect-ratio distortion)
  and `divide-y` list layout. Always renders all calendar weeks of the selected month (`Sem 1` to
  `Sem 4/5`) so in-progress months retain full visual structure; only shows the "Mayor" badge and
  dashed average marker when multiple weeks have activity. Retains drill-down to transactions via
  `onSelectWeekRange`, keyboard navigation (left/right/enter) and screen reader announcements.
- Verified for automated UI scope: 150 tests across 27 test files passed; production build passed
  in <1s (`npm run build --prefix ui`). No financial operations, credential rotation, service
  restarts, git commit or git push executed.

## Current checkpoint: provider-independent mobile pairing copy

- October 30, owner/scope: current chat; requested mobile pairing modal wording.
  Removed the legacy listener/provider name; title, description, steps, manual
  code and regeneration confirmation now focus on linking FinTrack to the user
  account. Instructions reference QR connection instead of the obsolete Android
  button label. QR payload, credential handling and endpoints are unchanged.
- Verified for automated UI scope: 149 tests passed with two workers and a
  workspace temporary directory; build, lint (existing warnings, no errors),
  documentation links and diff checks passed. Browser/visual acceptance and
  real phone pairing were not performed. Reload the modal for visual acceptance;
  `npm run dev` remains available from `ui`. No financial operations, credential
  rotation, service restarts, staging, commit or commit proposal.

## Current checkpoint: readable header email status

- October 30, owner/scope: current chat; user-reported clipped header text.
  Email status no longer uses ellipsis; the last successful synchronization is
  shown on a separate line. Longer status messages can wrap. Unavailable status
  and active synchronization hide the historical timestamp.
- Verified for automated UI scope: 149 tests, production build, lint (existing
  warnings, no errors), documentation links and scoped diff checks passed.
  Browser/visual acceptance remains pending; no dashboard tab was available in
  the browser inventory. Reload the UI for visual acceptance; `npm run dev`
  remains available from `ui`. Existing unrelated changes preserved.
  No financial operations, service restarts, staging, commit or commit proposal.

## Current checkpoint: concise phone settings card

- October 30, owner/scope: current chat; user-requested phone card copy cleanup.
  Removed the pairing badge and permanent technical explanations, shortened the
  reception labels and pairing action. Follow-up: troubleshooting stays visible
  as plain text, reception refresh uses an accessible icon beside the heading,
  and both source cards stack at every width with independent natural heights.
  Their shared column is horizontally centered, capped at 42rem (672px) and
  shrinks on narrow screens.
  The existing regeneration confirmation retains its warning.
  Behavior documented in [source diagnostics](domain/source-diagnostics.md).
- Verified for automated UI scope: all 148 tests passed with two workers and a
  workspace temporary directory; production build, lint (warnings in other
  components, no errors), documentation links and scoped diff checks passed.
  Browser/visual acceptance was not performed.
- Next: reload Settings for visual acceptance. Standard `npm run dev` remains
  available from `ui`. Existing CSS changes preserved; no debug code added,
  service restart, financial operations, staging, commit or commit proposal.

## Current checkpoint: flat category architecture and UI animations

- Redesigned weekly expense evolution breakdown cards:
  - Replaced raw SVG bars in weekly mode with an interactive 5-column financial card grid in `ExpenseTrendChart`.
  - Solved text collisions (Y-axis vs bar labels) and disproportionate emptiness by giving each week a dedicated container card with header (Sem X, date range), vertical fill gauge track (`h-32 rounded-xl bg-canvas`), bold amount, and percentage share.
  - Added subtle "Mayor" tag on the peak week of the month and smooth hover/focus elevation with "Ver â†’" action link.
  - Improved daily chart SVG geometry with top margin protection to prevent high-amount bar collision with the maximum value label.
  - Checks: 150 UI Vitest tests passing, production build passed (583ms).

- Weekly expense evolution chart (Diario | Semanal):
  - Replaced the little-used cumulative line mode with a dedicated "Semanal" mode in `ExpenseTrendChart`, offering a clean `[ Diario | Semanal ]` segmented control.
  - Aggregates daily expenses into 4â€“5 proportional weekly bars (Sem 1: 1â€“7, Sem 2: 8â€“14, Sem 3: 15â€“21, Sem 4: 22â€“28, Sem 5: 29â€“31) with precise cent summation, visible values on top, and percentage shares.
  - Enables direct drill-down: clicking or pressing Enter on a weekly bar filters Movimientos for that exact week's date range.
  - Updated regression coverage in `tests/expense-trend.test.tsx`.
  - Checks: 150 UI Vitest tests passing, production build passed (590ms).

- Smooth PeriodSelector transition between Seguimiento and GestiÃ³n:
  - Added functional 200ms ease-out horizontal collapse/expansion animation (`max-w-64 opacity-100 scale-100` vs `max-w-0 opacity-0 scale-95 pointer-events-none invisible -mr-3 sm:-mr-5`) for `PeriodSelector` in `App.tsx`.
  - Replaced abrupt unmount/mount with a smooth glide when navigating between Seguimiento (where the date selector is active) and GestiÃ³n (where it is hidden), smoothly translating the separator and user profile without jarring jumps.
  - Checks: 149 UI Vitest tests passing, production build passed (592ms).

- Unified application shell layout and header alignment:
  - Harmonized `<header>` and `<main>` inner containers in `App.tsx` to use consistent `max-w-[1440px] mx-auto lg:px-10` across all views (including Movements).
  - Eliminated horizontal header jumping/shifting when switching between Movements and other views (Home, Analysis, Categories, etc.).
  - Checks: 149 UI Vitest tests passing, production build passed (563ms).

- Home monthly net balance summary card:
  - Added dedicated 3rd metric card in `HomeView` displaying exact "Balance neto" (`income - expense`) with decimal precision.
  - Dynamically indicates "SuperÃ¡vit en el perÃ­odo" (`A favor` badge in positive green) or "Salidas superan a las entradas" (`En contra` badge in negative), plus comparison with previous period net balance when available.
  - Adjusted summary layout to responsive 3-column grid (`md:grid-cols-3`).
  - Added regression test in `tests/dashboard-interactions.test.tsx`.
  - Checks: 148 UI Vitest tests passing, production build passed (566ms).

- Movement table instant tab transitions & flicker elimination:
  - Implemented per-flow tab memory cache and instant derivation in `TransactionTable`: switching between "Todos", "Gastos", "Entradas" and "Transferencias" renders immediately with the correct matching rows and summary numbers instead of flashing mismatched stale data.
  - Removed disruptive "Actualizando..." text under the header that was causing vertical layout jitter.
  - Added accessible pulsing skeleton placeholder rows during cold loads to prevent layout collapse.
  - Added `animate-pop` to the `Limpiar filtros` button in `TransactionFilters` to eliminate toolbar jumps.
  - Checks: 147 UI Vitest tests passing, production build passed (589ms).

- UI Micro-interactions and Animation Harmonization:
  - Collapsible CSS grid accordion animation (250ms) for the advanced filters toolbar in Movements.
  - Smooth 200ms segmented control button transitions in Movements (flow filter) and Analysis (donut/bars view).
  - Standardized scale-and-fade entrance (`modal-animate`, 200ms cubic bezier) across system modal dialogs: Manual Transaction, Pair Device, Create Rule, and Category Modals.
  - Subtle directional period transition (`period-animate`, 160ms) when navigating months in the top PeriodSelector.
  - Interactive confirmation feedback (`animate-pop`, 200ms) on category classification save badge.
  - Checks: 147 UI Vitest tests passing, production build passed (687ms).

- Movement details sidebar transition and direct cell actions:
  - Synchronized container space transition (`transition-[padding-right] duration-[250ms] ease-out`) with the Anime.js sidebar slide, eliminating the empty blank void during open/close.
  - Softened animation curve and timing (`ease: 'outCubic'`, duration reduced to 250ms) to remove harsh initial acceleration and deceleration.
  - Row click shows movement detail directly, and clicking the active movement toggles the sidebar closed with smooth exit animation.
  - Dedicated pencil edit button in row actions opens sidebar in edit mode directly; removed back arrow and redundant pencil icon from sidebar header in edit mode.
  - Persistent sidebar: selecting another movement while the sidebar is already open updates content in place without re-sliding the panel.
  - Responsive header icon: replaced `X` with `ChevronRight` in sidebar mode matching the movement table row chevrons.
  - Symmetrical exit animation via `triggerClose` and `onClosing` event callback.
  - Checks: 147 UI Vitest tests passing, production build passed (575ms).

- Subcategory retirement: removed the unused `parent_id` / `subcategories` hierarchy
  across backend and frontend in favor of a clean, flat category model.
  - Backend (`api`): removed `@ManyToOne parent` relation and `idx_category_parent` from `Category`,
    dropped `parentId` from `CategoryRequest`, `CategoryResponse` and `CategoryRepository`,
    simplified `CategoryService.list()` into direct unnested queries, and updated `CategoryServiceTest`
    (8 unit tests passing).
  - Schema (`scripts/migrations`): removed `parent_id` column and index from `categories` definition.
  - Frontend (`ui`): removed `parentId` and `subcategories` from `Category` / `CategoryRequest` interfaces,
    removed parent-category selectors from `CategoryModal`, streamlined `CategoriesView` into a direct
    grid without tree/accordion overhead, and removed redundant `flatMap` calls in `CreateClassificationRuleModal`,
    `ManualTransactionModal`, `ClassificationRulesView`, and `useCategories`.
  - Checks: 147 UI tests passing, TypeScript production build passed (636ms), backend unit & controller
    suites passed with 0 errors.

## Earlier checkpoint: simpler Movements hierarchy

- Sidebar follow-up: user-requested click-any-cell detail in Movements now uses
  a right-hand native nonmodal dialog at desktop widths (1280px+) with reserved
  content space and selected-row highlighting. Narrow screens use a native modal
  drawer; Inicio keeps its centered modal. A labeled chevron supports keyboard
  opening, native close restores focus, and row changes are blocked while saving.
  Shared classification/correction/history/reconciliation/rule flows retained;
  table columns respond to available container width beside the sidebar.
  Checks: 144 UI tests, lint (8 existing warnings), production build and doc
  references passed. Built UI in Edge with synthetic API responses verified
  1920/1280/390px layouts, row switching, keyboard/focus, resize, busy selection,
  classification save, correction/history and rule navigation, and Inicio modal.
  A browser-reproduced Escape issue from an open native picker was fixed and
  covered: an option-originated key closes the picker before the sidebar.
  Screenshots inspected. No live API/database access or backend/schema changes.
  No existing service restart, staging, commit or push. Reload UI for acceptance.
  Clarified row-click behavior: the sidebar now starts directly in financial
  editing (amount/date/flow) with the merchant identified, retaining explicit
  review/reason/history. Creation results and Inicio still open their detail
  view. Read-only reconciled manuals retain detail access. All 144 UI tests,
  build and lint (8 existing warnings) passed; direct row editing and per-row
  values checked in Edge at desktop/mobile sizes with synthetic API responses.

- Latest user follow-up: page subtotals are permanently visible at the footer;
  removed their disclosure. `Sin categorÃ­a` uses a gray bordered badge with the
  same full rounding as other categories at both layouts, and the creation
  action is named `Agregar movimiento`.
  Verified: 140 UI tests, lint (8 existing warnings), production build and
  document references passed. Edge with synthetic API responses checked
  1920/1024/390px layouts, visible subtotals, manual form opening and existing
  filters/pagination. No backend/schema changes or financial data access.

- Comparison follow-up: user-approved combination of compact reference controls
  and FinTrack financial clarity. Only Movements uses the full content width;
  search/actions share its header, dates collapse behind an applied-scope label,
  and desktop rows align categories in a separate column with time below date.
  Narrow layouts keep category under the merchant; mobile also shows its date.
  Financial totals, identity, filters, CSV and manual/correction flows retained.
  Status: verified for frontend scope. All 140 UI tests, lint (8 existing
  warnings), production build and document references passed. Built UI in Edge
  with synthetic API responses checked 1920/1024/390px layouts, date dismissal,
  day/all-history/flow/search filters, stable totals across pages and optional
  page subtotals. Screenshots inspected; local table scrolling is retained where
  needed. No live API/database access, backend/schema changes, service restart,
  staging or commits. Reload UI for acceptance; other engines not exercised.

- Owner/scope: current chat; user-requested faster interpretation of Movements.
  Removed redundant header copy and the separate `Registro` heading, combined
  count/applied period/all-result totals in one strip, compacted the date row,
  and moved page subtotals to a closed native disclosure at the table footer.
  Pagination shows the visible row range. A single selected day is shown once.
  Filters, all-result financial scope, source badges and CSV behavior retained.
- Status/checks: verified for frontend scope. All 139 UI tests, lint (9 existing
  warnings), production build and documentation checks passed. Built UI in Edge
  with synthetic API responses verified 1440/390px layouts, totals stable across
  pages, optional page subtotals, flow/day/all-history filters, empty search and
  no page errors/overflow. Four final screenshots inspected; other engines and
  live API not exercised. No backend/schema changes or financial database access.
- Next: reload UI and review the focused UI commit. Standard `npm run dev`
  startup remains available. No debug code, service restart, staging or commit.

## Current checkpoint: reviewed movement corrections

- October 29 detail follow-up: removed the separate classification card and
  permanent save instruction. Category is integrated below movement evidence;
  save is visible only while changed, and the adjacent list-plus icon opens
  the contextual rule with tooltip/accessibility label. Confirmed saved values
  update the local baseline; failed writes retain the draft. No API changes.
  All 139 UI tests, lint (9 existing warnings), production build and document
  references passed. Built UI in Edge with synthetic API responses verified
  initial/edited desktop and mobile layouts, conditional save, keyboard rule
  opening, prefilled draft/cancel and Escape without overflow or page errors.
  No financial database access, existing service restart, staging or commits.
  Follow-up: replaced the correction/history back text with a left-arrow icon,
  keeping tooltip/accessibility name. All 139 UI tests, build, lint and Edge
  desktop/mobile keyboard return checks passed with synthetic API responses.

- Owner/scope: current chat; user-approved amount/date/flow correction with a
  pencil icon, reason, explicit before/after review and paginated history icon.
  See [behavior and contract](domain/transaction-corrections.md).
- Status: verified for isolated end-to-end scope. Atomic audit/effective-value
  writes, tenant-scoped locks, revision checks and UUID retry protection. Both
  sides of reconciliation require explicit unlinking first; old reconciliation
  previews are invalidated even after restoring the same corrected values.
- Checks: 339 backend tests (all three disposable persistence suites), eight SQL
  regressions, 137 UI tests, production build, lint (9 existing warnings), 18
  script regression groups and documentation references passed. The initializer
  was then kept atomic in one transaction and verified by the final built UI â†’
  packaged API â†’ fresh PostgreSQL scenario in Edge at 1440/390px. Review,
  confirmation, history, cross-period totals, income/transfers, identity,
  idempotency, stale requests, tenant/web-only access and keyboard dismissal
  passed; six screenshots inspected. Temporary runtime processes stopped and
  fixture removed. Hosted CI and other browser engines not run.
- Authorized local rollout: verified `finance_db` on localhost:5432 as postgres,
  created/validated an ignored custom-format backup, applied the additive audit
  schema and verified COMMIT/metadata and preservation of the transaction count.
  No existing financial row changed. Backup/result recorded privately under
  `logs/`. Existing services were not restarted; restart the API and reload the
  UI to use corrections. No staging, commit or push. Standard `npm run dev`
  startup remains available; no debug code added.

## Current checkpoint: retirement of Tarjetas y cuentas and HomeView transfer note cleanup

- Owner/scope: current chat; user-requested UI cleanup in `Inicio` (`HomeView`
  payment methods card) and complete removal of the `Tarjetas y cuentas`
  (`FinancialInstrument`) feature across UI, backend API, database schema and
  local `finance_db`. See [cards and accounts retirement](domain/financial-instruments.md).
- Implemented:
  - Removed the `... en transferencias propias, excluidas de gastos.` footer note
    from the `Medios de pago` card in `HomeView`, and focused the monthly
    financial summary in `HomeView` on `Gastos del mes` (first) and
    `Entradas del mes` (second) with `% respecto al mes anterior` comparisons,
    daily spend average, top expense category, previous-month reference and
    movement count. Grouped sidebar navigation into Seguimiento and GestiÃ³n with
    active pill indicator, made the top header sticky with backdrop blur, added
    subtle layered elevation to .surface cards, and added quick previous/next
    month steppers to PeriodSelector. Unified semantic category color chips
    across TransactionTable and HomeView recent movements, with distinct dashed
    styling for uncategorized expenses. Added semantic variation badges (+% vs. mes ant.) in HomeView summary cards and made payment channels clickable to filter movements. Unified Transactions toolbar with integrated segmented flow control, floating date popover, and compact active filter chips with individual dismiss buttons. Redesigned CategoriesView with unified semantic palette colors, refined surface card layout, polished subcategory badges, and modern action controls.
  - Removed all `FinancialInstrument` UI views/components (`InstrumentsView`,
    `InstrumentForm`, `InstrumentAssignment`), navigation entries (`tarjetas`),
    manual-entry/reconciliation product fields, `INSTRUMENT` review filter, API
    client methods and shared TypeScript types. Automatic payment channel and
    card-suffix detection (`channel`, `cardLast4`) remains intact.
  - Removed all backend `FinancialInstrument` entities, repositories, services,
    controllers, DTOs, enums (`Bank`, `InstrumentType`), `PendingReason.INSTRUMENT`,
    and `Transaction.financialInstrument` / `ManualTransactionRequest.financialInstrumentId`.
  - Updated `20261014_empty_database.sql` and added repeatable migration
    `20261028_remove_financial_instruments.sql` plus disposable regression
    `test_remove_financial_instruments.sql` in `test-persistence.ps1` and CI.
  - Reorganized `AnÃ¡lisis` (`MyMoneyView`, `ExpenseComparison`, `ExpenseHighlights`, `ExpenseTrendChart`):
    removed duplicated `Salidas / Entradas / Flujo neto`, `Â¿CÃ³mo pagaste?` and
    internal-transfer footer text (already shown in `Inicio`); placed
    `ComparaciÃ³n de gastos registrados` and `Datos destacados` in matching
    side-by-side `surface` cards above `Gastos por dÃ­a`, and `Gastos por categorÃ­a`
    beside `Â¿DÃ³nde gastaste mÃ¡s?` below the chart; improved the daily chart's
    x-axis with clean 5-day tick markers and day numbers. Added interactive
    SVG CategoryDonutChart with Anillo / Barras toggle, slice/legend hover
    synchronization, dynamic center metrics, category color coding, and accessible
    click-through to movement drill-downs, plus proportional horizontal bars and percentage badge in ExpenseComparison and clickable daily expense bars/points in ExpenseTrendChart.
  - Simplified TransactionDetailModal and TransactionOriginPanel: removed the
    manual Es un pago de mi tarjeta action button, retired the unused backend
    PATCH /api/v1/transactions/{id}/own-card-payment endpoint and client helpers, removed the separate
    Origen del movimiento card and redundant Tipo row, and consolidated
    Medio, Fecha y hora, Origen and Referencia/Registro into a compact 2-column
    grid so the movement detail modal fits without vertical scrolling.
- Authorized local rollout (October 28, 2026): after explicit user confirmation for
  irreversible schema removal, backed up `finance_db` (`localhost:5432`, `postgres`)
  to ignored `logs/finance_db_pre_20261028_remove_financial_instruments.dump`
  (verified with `pg_restore --list`), applied `20261028_remove_financial_instruments.sql`
  and verified that `financial_instruments` and `transactions.financial_instrument_id`
  were dropped while all 54 stored transactions remained intact.
- Verification: 330 backend tests with all three disposable persistence suites
  and seven SQL migration regressions (`test-persistence.ps1`) passed; 126 UI
  tests, lint (9 warnings, 0 errors), production build, 18 script regression
  groups (`test-scripts.ps1`) and documentation checks (`test-docs.ps1`) passed.

## Current checkpoint: manual registration and explicit reconciliation

- October 29 selector follow-up: reused `CustomSelect` for manual type, payment
  method and category. No API or ledger changes. All 130 UI tests, lint (9
  warnings) and build passed; Edge with synthetic API responses verified
  desktop/mobile appearance and selection, review and submission of an income
  with wallet method and a past operation date. No live financial writes.
- October 29 follow-up: fixed manual dialog dismissal during React StrictMode
  development effect replay. The queued close event from cleanup must not dismiss
  a reopened dialog. Regression failed before the one-line fix; 130 current UI
  tests, lint (9 warnings) and production build passed. Edge against temporary
  Vite with synthetic API responses verified opening, Escape, close/reopen,
  mobile layout, review and submission; no financial database was accessed.
- Owner/scope: current chat; evaluation finding 1 with user-approved explicit
  reconciliation when an email/phone capture exists or arrives later. See
  [manual behavior and rollout](domain/manual-transactions.md).
- Implemented: owned expense/income creation with decimal input and payload-bound
  request identity; Manual origin, generic methods and optional active owned
  category/product. Read-only signed ten-minute review of up to 50 same-amount/
  flow captures within three days, ordered row locks, one manual per capture,
  preserved evidence and explicit reversible links. Both preview and undo are
  bound to revisions; stale requests cannot redo/undo a newly reviewed link.
- Ledger: linked manuals leave listings, filter totals, recent/pending results,
  analytics/breakdowns/charts/comparisons, historical rule application and CSV.
  Physical evidence, capture fields, hashes and original manual values remain.
  No automatic email/phone/manual deduplication or currency conversion is added.
- UI: review before saving, stable intent on uncertain-response retry, visible
  manual badge/origin, explicit comparison and cross-month effect, retained
  antecedent, undo warning and navigation to the retained capture. Native dialog
  cancellation/focus restoration and read-only archived records checked.
- Verification: 371 backend tests with four disposable persistence suites and
  six SQL regressions passed; 136 UI tests, lint (same 9 warnings), production
  build, 18 script regression groups and documentation checks passed. Hosted CI
  not run. Full-tree verification does not certify each proposed intermediate commit.
- Feature runtime before the HTTP compatibility follow-up: built UI â†’ packaged API
  â†’ fresh synthetic PostgreSQL passed in
  Edge at 1440px/390px for expense/income creation, loss of a committed response
  and retry, preview/cancel/confirm, cross-month totals, preserved classification,
  original evidence, undo/re-review, tenant/web-only security and filter/CSV
  exclusion. Eight screenshots inspected; no browser errors or horizontal overflow.
  Early automation selector waits and final capture-navigation regression corrected.
- HTTP button follow-up: opening the modal previously crashed where
  crypto.randomUUID is unavailable (ordinary HTTP). Reproduced with a failing
  regression, replaced only UUID generation with cryptographic getRandomValues,
  and verified 136 UI tests, lint/build and a real non-secure HTTP Edge origin.
  Opening, review and submission passed against synthetic mocked API responses,
  with UUID-v4 formatting and no browser errors or database access. Backend unchanged;
  full PostgreSQL E2E was not repeated for this frontend-only fix.
- Status: verified for the feature and HTTP follow-up scopes above. Temporary browser/API/HTTP/PG
  processes stopped and disposable data removed. Existing evaluator/title/progress
  edits preserved; no staging, commit, push, real ingestion or device installation.
- Authorized local rollout (October 28, 2026): user delegated routine additive
  migrations to the agent instead of executing commands manually. Confirmed
  finance_db at localhost:5432 (loopback, postgres); created an ignored private
  custom-format backup and validated its archive listing before applying the
  [manual migration](../scripts/migrations/20261028_manual_transactions.sql).
  COMMIT and all four columns, three constraints and two indexes verified by
  metadata-only queries. No financial entries edited and no services restarted.
  Detailed local evidence: ignored logs/manual-transactions-live-migration-result.json.
- Preference/next: agent handles routine non-destructive migrations with verified
  target and backup; keep SQL versioned for reproducibility and regression tests.
  Start/restart the updated API under separate authorization, then reload Movements.
  Five ordered atomic groups and a checkpoint-only patch are in ignored `logs/manual-transactions-commit-proposal.md`.

## Current checkpoint: source synchronization diagnostics

- Owner/scope: current chat; evaluation finding 7 only. Settings separates email
  synchronization from phone reception, with safe recovery advice and independent
  source status. See [semantics and rollout](domain/source-diagnostics.md).
- Implemented: additive nullable metadata, fixed email failure codes and completion
  times, preserved last success and monotonic concurrent results. Scheduled/explicit
  scans share the result path; partial ingestion is explicitly incomplete.
  Accepted single/batch phone sync and retries record reception transactionally;
  rejected/rolled-back batches and email do not advance it. Historical data is not
  guessed and phone payloads remain compatible. Device/anonymous reads rejected.
- UI: separate Correo/TelÃ©fono, independent phone loading/error/retry, status refresh,
  reauthorization only with supporting evidence, legacy/unavailable states and
  mobile date layout. No heartbeat, device identity or pending-queue inference.
- Verification: 334 backend tests with all four disposable persistence suites and
  five SQL migration regressions passed; 118 UI tests, lint (same 9 warnings),
  production build, 18 script groups and documentation checks passed. Hosted CI
  not executed. Full final-tree checks do not certify each proposed intermediate commit.
- Runtime: built UI â†’ packaged API â†’ fresh synthetic PostgreSQL passed in Edge at
  1440px and 390px for authorization failure, preserved success, phone reception/
  retry, invalid batch, tenant/security boundaries, independent source failures,
  status retries and partial-result messaging. No browser errors or horizontal
  overflow. Screenshots inspected; final mobile date refinement verified.
- Status: verified for isolated end-to-end scope. Temporary browser, API, HTTP
  server and PostgreSQL stopped and data removed. No live database access/migration,
  existing-service restart, real email import, device installation, staging, commit
  or push performed. Earlier evaluator/title/progress changes preserved. User
  reports previous origin migration and commits done.
- Next: confirm/back up intended database, apply the
  [diagnostics migration](../scripts/migrations/20261027_source_diagnostics.sql)
  before deploying/restarting the new API, then reload Settings. Four atomic
  groups and a checkpoint-only staging patch are in ignored
  `logs/source-diagnostics-commit-proposal.md`.

## Current checkpoint: movement capture origin

- Owner/scope: current chat; show first-capture origin in movement detail using
  `Correo` and `TelÃ©fono`, registration time and an explicit operation reference
  when recorded. See [origin evidence and rollout](domain/transaction-origin.md).
- Implemented: `UNKNOWN`/`EMAIL`/`PHONE` metadata persisted at trusted ingestion
  entry points; explicit parser receipt metadata separate from legacy hash input;
  authenticated owned-only no-store detail endpoint with no raw bodies, sender
  identity, device credentials or security codes. Existing sync/list/CSV DTOs and
  financial/hash semantics remain unchanged. Retries/corrections preserve evidence.
- Schema: additive [capture-origin migration](../scripts/migrations/20261025_transaction_capture_origin.sql)
  defaults historical rows to unknown without guessing from diagnostic channels.
  Bootstrap, isolated runner, SQL regression and CI definition updated; migration
  tested on disposable databases only. No live migration or source backfill.
- UI: independent origin panel with loading/error/retry/legacy states and stale
  response protection. Registration time is distinct from operation/phone-event
  time. Reference is optional; this feature does not detect or report duplicates.
- Verification: 315 backend tests with four disposable PostgreSQL suites and four
  SQL regressions passed; 108 UI tests, lint (same 9 warnings), production build,
  18 script regression groups and documentation checks passed. Hosted CI not run.
- Runtime: final built UI â†’ packaged API â†’ fresh synthetic PostgreSQL passed in
  Edge at 1440px and 390px. Verified email/phone/unknown detail, registration versus
  operation dates, reference/privacy limits, missing-API retry, tenant isolation,
  anonymous/device rejection, ignored request-origin spoofing, batch/replay and
  correction preservation. Inspected six source/viewport screenshots; no horizontal
  overflow or browser errors. Mobile registration date layout checked after refinement.
- Status: verified for isolated end-to-end scope. Temporary browser, API, HTTP
  server and PostgreSQL stopped; disposable data removed. Existing evaluation,
  other progress and title changes preserved. No live financial access, migration,
  existing-service restart, staging, commit or push. Next: user confirms/backs up
  the intended database, applies the new migration, updates API and reloads web.
- Delivery: four atomic groups proposed: storage/migration checks; parser receipt
  normalization with regressions; trusted ingestion/read API with tests/contracts;
  UI panel with tests/docs and this isolated checkpoint. Existing checks cover the
  final working tree; intermediate proposed revisions were not executed separately.

## Current checkpoint: reviewed historical rule application

- Owner/scope: current chat; apply an existing enabled rule to historical
  uncategorized income/expenses through an explicit preview and confirmation in
  `Reglas`, respecting existing literal matching and priority. No bulk selection
  added to Movements and no automatic historical writes on rule creation/edit.
- Implemented: bounded 200-row all-history previews, signed ten-minute selections,
  tenant-scoped row locking, classification-preserving retries and conflict review.
  Only category assignments change. New arrivals, transfers, already classified
  rows and other users' data cannot expand or overwrite the reviewed selection.
- UI: native dialog with merchant/date/type/amount, cancel/review/confirm states,
  explicit batch/empty/error explanations, disabled paused/inactive rules and
  dashboard refresh after success. Contracts, feature guide and classification
  domain behavior updated. No schema or Android payload changes.
- Verification: 303 backend tests with all four fresh disposable PostgreSQL suites
  and three SQL regressions passed; 102 UI tests, lint (same 9 warnings) and
  production build passed. Documentation reference and diff checks passed.
- Runtime: built UI â†’ packaged API â†’ fresh synthetic PostgreSQL passed in Edge
  at 1440px and 390px. Verified preview/cancel/confirm, Escape/focus restoration,
  empty/paused states, priority/transfer/tenant exclusions, exact selections,
  preserved intervening classifications, new arrivals excluded, replay and expired/
  altered previews. Two simultaneous confirmations changed each row once; a
  205-match fixture applied exactly 200 and left five for another preview.
  Screenshots inspected; no horizontal overflow or browser errors. Initial focus
  regression fixed; temporary-server CORS corrected before final runtime pass.
- Status: verified for isolated end-to-end scope. Temporary browser, API, HTTP
  server and PostgreSQL stopped; disposable data removed. Existing evaluation,
  other progress checkpoints and title changes preserved. No live financial
  changes, existing-service restart, staging, commit or push. Next: user deploys/
  restarts the updated API and reloads UI, then uses `Reglas â†’ Aplicar al historial`.
  This feature needs no additional migration; no further feature started.
- Delivery: user prefers smaller atomic commits. Proposed order: shared matching
  refactor, historical API with security/persistence tests and contracts, then UI
  with regression coverage, domain/feature docs and this isolated checkpoint.
  Existing checks cover the final working tree; intermediate commit revisions
  were not separately executed. No staging or commits performed by the agent.

## Current checkpoint: Android unused-file cleanup

- Owner/scope: Android cleanup chat; remove unused template tests, resources,
  keep-rules, redundant module `.gitignore` files, unused catalog version entry,
  commented template code and untracked build logs/IDE caches under `android/`.
- Changed paths: `android/.gitignore`, `android/app/.gitignore` (deleted),
  `android/emitter/.gitignore` (deleted), `android/gradle/libs.versions.toml`,
  `android/app/build.gradle.kts`, `android/app/src/main/java/com/financemanager/listener/ui/theme/Type.kt`,
  `android/app/src/main/keepRules/rules.keep` (deleted),
  `android/app/src/main/res/values/colors.xml` (deleted),
  `android/app/src/test/java/com/financemanager/listener/ExampleUnitTest.kt` (deleted),
  `android/app/src/androidTest/java/com/financemanager/listener/ExampleInstrumentedTest.kt` (deleted),
  [capture progress](android/capture-progress.md) and this checkpoint.
- Verification: 82 JVM unit tests per `debug`, `captureTest` and `release` variant
  passed (zero failures/errors/skips); `assembleDebug`, `assembleRelease`,
  `assembleCaptureTest` and `assembleCaptureTestAndroidTest` succeeded;
  `scripts/android/build-apk.ps1` verified `FinTrack 1.3.9 (22)` (`SHA-256: B65DA7BD8962654F997711359A57F7C617820B6EE21D35935F9EF7DB9150C067`).
  Documentation links and `git diff --check` passed.
- Status: verified for stated scope. No device installation, emulator execution,
  backend/UI modification, commit or push performed. Concurrent UI/API/docs changes
  preserved. Next: user reviews and commits the Android cleanup group.
## Current checkpoint: movement filter totals

- Owner/scope: current chat; resolve finding 4 of the end-user evaluation only.
  Listing adds authenticated, decimal expense/income/internal-transfer totals for
  the complete filter using its exact specification and a repeatable-read
  transaction. Pagination and existing response fields remain compatible.
- UI: separate `Total del filtro` and `Esta pÃ¡gina`; the selected flow controls
  the displayed metrics. Empty results show zeros, loading remains distinct and
  older APIs without summary show an unavailable state. No page subtotal is
  presented as a complete-filter total.
- Changed paths: transaction summary DTO/repository fragment and listing service;
  frontend types/API/hook, transaction table/view, regression tests, UI feature
  guide and contracts. No schema or Android payload changes.
- Verification: 284 backend tests with all four disposable PostgreSQL suites and
  three SQL migration regressions passed; 95 UI tests, lint (same 9 warnings) and
  production build passed. Final UI run used `npm test -- --maxWorkers=2
  --testTimeout=15000` under concurrent machine load, including stale-summary
  regression coverage. Documentation reference and diff checks passed.
- Runtime: built UI â†’ packaged API â†’ fresh synthetic PostgreSQL passed in Edge
  at 1440px and 390px: paging, all-history, income/transfers, empty search,
  category/merchant/combined filters, foreign-user exclusion and anonymous/device
  rejection. Income-view screenshots inspected; no horizontal overflow.
- Status: verified for isolated end-to-end scope. Temporary browser/API/HTTP
  servers and PostgreSQL clusters stopped; temporary databases removed. Initial sandbox/temp
  and overloaded parallel-test attempts required isolated reruns; runtime startup
  needed a larger timeout and bounded JVM resources. No live financial access,
  existing-service restart, staging, commit or push. Original evaluation files,
  title edit and concurrent Android changes preserved. Next: user deploys/restarts
  API and reloads UI to see this additive change. No next feature started.

## Checkpoint: end-user usefulness evaluation

- Owner/scope: end-user evaluation chat; read-only exploration of the user's
  authenticated local web session. See [findings and limits](ui/end-user-evaluation-2026-10-25.md).
- Status: verified for the observed UI/session only. Monthly expense pages and
  entries reconciled with summaries; category/merchant drill-down, historical
  month selection, all-history search and keyboard chart exploration checked.
- Findings: no visible manual-entry/general-correction path, historical
  classification effort, page-only summaries, unexplained comparison drivers,
  missing detail provenance and incomplete source diagnostics. No application
  fixes, financial writes, manual ingestion, service restart, commit or push.
- Changed paths: evaluation report, dashboard guide link and this checkpoint.
  No identifiable financial records copied. Concurrent application changes were
  preserved; the review does not certify their revision or deployment.
- Limits/next: no saved-edit, capture, bank-statement, CSV or mobile acceptance.
  Select one improvement, then verify it end to end before the next. Repeat
  affected scenarios after concurrent UI changes. Documentation checks apply.

## Current checkpoint: provider-independent operations

- Owner/scope: current chat; normalize own-card operation meaning independently
  of bank/wallet/contact text, plus the user's explicit provider scalability rule.
- Implemented: optional ingestion and stored/response `operationType` (`UNKNOWN`
  or `OWN_CARD_PAYMENT`); own-card payments require neutral flow. Provider parsers
  produce shared evidence; email ingestion forwards it. Existing payloads/retries
  remain valid, hashes are unchanged and confirmations survive stale category
  edits. Generic authenticated confirmation preserves the owned movement's data.
- UI: action eligibility/labels use operation metadata, with confirm/cancel before
  mutation for unknown expenses/transfers. Existing neutral records stay neutral
  without guessing meaning from names. Old APIs without the field hide the action.
- Schema: additive [operation migration](../scripts/migrations/20261025_transaction_operation_type.sql)
  defaults historical rows to unknown and enforces neutral own payments; no live
  data migration was run. The empty-database schema and isolated runner are updated.
- Verification: 281 backend tests with all four disposable PostgreSQL suites and
  three SQL regressions passed; 89 UI tests, lint (same 9 warnings), production
  build, 83 Android debug JVM tests and debug assembly passed. Android 1.3.8 (21)
  metadata checked; older Android requests remain compatible, no install performed.
  18 script regression groups and documentation/diff checks passed.
- Runtime: final built UI â†’ packaged API â†’ fresh PostgreSQL passed in headless
  Edge at 1440px/390px. Verified generic bank/wallet fixture confirmation/cancel,
  neutral totals, history/hash preservation, idempotency, legacy request replay,
  normalized ingestion and rejection of foreign IDs/income/invalid type/flow.
  Screenshots inspected; no overflow. Temporary processes/data stopped/removed.
- Instructions: one root scalability constraint, architecture-owned detail and
  dated source/review entry. Existing user exit checklist preserved.
- Status: verified for isolated scope. Next: back up/confirm intended database,
  apply incremental migration before deploying/restarting API, then reload web.
  No existing-service restart, live financial access, agent staging/commit/push.
  Unrelated ui/index.html and concurrent docs/ui evaluation changes are preserved;
  an isolated progress staging patch excludes the other chat's checkpoint.

## Checkpoint: own-card repayments

- Owner/scope: current chat; exclude confirmed BCP own-card repayments from
  expenses/income/net flow while preserving movement history and legacy hashes.
  Purchases and third-party card payments retain their existing expense flow.
- Changed: BCP parser/fixtures; authenticated per-ID repair in transaction service
  and controller; detail action and shared row/detail flow label; API/UI/domain
  documentation. No enum, schema, Android payload or existing hash migration.
- Verification: 274 backend tests, including all four isolated PostgreSQL suites
  and both migration regressions, passed. Coverage includes legacy hash replay,
  preservation of amount/date/category/product, idempotent repair, tenant isolation,
  unauthorized/device rejection and exclusion from expense metrics/CSV. 87 UI
  tests, lint (same 9 warnings) and production build passed.
- Browser verification: built UI â†’ packaged API â†’ fresh PostgreSQL passed in
  headless Edge at 1440px and 390px. Two synthetic legacy repayments were repaired
  explicitly; history/count/hash were preserved, totals refreshed and expense
  ranking/CSV excluded them. Anonymous, foreign-ID and ordinary-expense attempts
  were rejected. Screenshots inspected; no horizontal overflow. Temporary browser,
  API/HTTP servers and PostgreSQL stopped and removed. Doc links/diff checks passed.
- Status: verified for isolated scope. No existing service restart or live
  financial read/write performed. Next: deploy/restart the updated API, reload UI
  and use `Es un pago de mi tarjeta` on the existing payment's detail. No migration.
  Unrelated AGENTS.md and ui/index.html edits are preserved/excluded from commit
  proposals; no agent staging, commit or push. UI/domain docs reflect the feature;
  no debug code added and the standard `npm run dev` startup remains available.

## Checkpoint: four Analysis improvements

- Owner/scope: current chat; category drill-down, daily/cumulative chart, explicit
  period comparison and factual expense highlights, implemented sequentially.
- Step 1 verified: category and uncategorized drill-down preserve exact grouping,
  dates, user, expense flow, paging and CSV. 260 backend tests including all four
  persistence suites plus both migration regressions passed in disposable PostgreSQL;
  76 UI tests, lint (same 9 warnings), production build and doc/diff checks passed.
  Full built UI â†’ packaged API â†’ fresh PostgreSQL browser check passed in headless
  Edge at desktop/mobile sizes for both named/uncategorized groups and CSV.
  Temporary processes/fixtures stopped and removed before starting step 2.
- Step 2 verified: daily bars default with an accumulated-line toggle, zero-spend
  days and keyboard/pointer exploration. 79 UI tests, lint (same 9 warnings),
  production build and doc/diff checks passed. Full desktop/mobile Edge â†’ real
  API â†’ disposable PostgreSQL check passed for both chart modes and category
  drill-down. Temporary processes/fixtures stopped and removed before step 3.
- Step 3 verified: server-provided current/prior dates, decimal expense difference
  and amounts shown explicitly without percentages or division by zero. 262 backend
  tests with disposable persistence/migrations, 82 UI tests, lint (same 9 warnings),
  production build and doc/diff checks passed. Full desktop/mobile browser check
  verified dates, current/prior amounts, difference and exclusion of another user's
  prior expenses. Temporary processes/fixtures stopped and removed before step 4.
- Step 4 verified: largest owned individual expense (merchant/date/amount) and peak
  expense day (date/sum), with deterministic ties and empty/future states. 263
  backend tests with all four persistence suites and both migration regressions,
  84 UI tests across 18 files, lint (same 9 warnings), production build and doc/diff
  checks passed. Final full Edge desktop/mobile â†’ packaged API â†’ fresh PostgreSQL
  scenario passed all four features together, including period/user/flow exclusions,
  keyboard chart exploration and CSV. Screenshots inspected; no horizontal overflow.
  Temporary browsers, API/HTTP servers and databases stopped and removed.
- Status: all four suggestions implemented and verified sequentially for isolated
  end-to-end scope. User deploys/restarts the updated API/UI; no migration required.
  No live financial access, existing-service restart, agent commit or push.
  The unrelated ui/index.html title change is preserved and excluded from staging patches.

## Checkpoint: compact native combo boxes

- Owner/scope: current chat; shared styled native pickers for CustomSelect and the
  two visible rule-category selects. Existing colors/type retained; selection uses
  a soft brand tint/checkmark, bounded 18rem scrolling and viewport-aware placement.
  Closed controls have stable height. CSS feature detection preserves the ordinary
  native picker on unsupported browsers; hidden period fallbacks are unchanged.
- Checks: 73 UI tests across 15 files, lint (same 9 warnings), TypeScript/Vite build,
  diff and documentation links passed. Final built UI verified in headless Edge
  at 1440Ã—1000 and 390Ã—844 against an isolated API/PostgreSQL fixture with 32
  synthetic categories and a product. Verified actual 288px picker height,
  viewport width, modal layering, keyboard End/Enter selection, Escape closing
  only the picker, preserved category drafts, required form validation and native
  fallback after disabling the CSS enhancement. Desktop/mobile screenshots inspected.
  Temporary browser, API, HTTP server and database were stopped and removed.
- Status/next: verified for stated browser scope. User reloads the frontend and
  commits the focused change. Other browser engines were not run; unsupported
  engines retain platform menus. No backend changes, live data operations, existing
  service restart, commit or push. The unrelated ui/index.html title edit was preserved.

## Checkpoint: consistent mouse cursors

- Owner/scope: current chat; shared `cursor: pointer` styles for enabled actions,
  links, selects, checkbox/radio controls and labels; disabled controls retain
  unavailable/busy/default cursors. Text fields keep their editing cursor, with
  a hand only on the date picker icon. Removed redundant native-button utilities
  and misleading hand cursors from hover-only charts. No icons or layout changes.
- Checks: 73 UI tests, lint (same 9 warnings), TypeScript/Vite build, diff and
  documentation checks passed. AST audit found click handlers only on native
  buttons/dialogs. Built UI checked in headless Edge across seven views, movement/
  rule dialogs and mobile navigation, using a temporary API and synthetic database.
  Verified native disabled fieldsets, checkbox labels, wait overrides, links,
  summaries, text inputs and the calendar indicator's native computed cursor.
  Ad hoc browser harness selector/pseudo-style issues were corrected; final run
  passed. All temporary processes and database fixtures stopped and removed.
- Status/next: verified for isolated browser scope; user reloads the web and
  commits the focused UI/doc change. No backend changes, existing-service restart,
  live financial access, agent commit or push.

## Checkpoint: category analysis and merchant drill-down

- Owner/scope: current chat; add period expense category aggregates and a visible
  category breakdown, followed by exact merchant drill-down into Movements.
  No schema, Android sync or visual foundation changes.
- Sequence: category breakdown first passed 255 backend tests, 69 UI tests and a
  full desktop/mobile browser â†’ real API â†’ disposable PostgreSQL check. Only then
  was merchant drill-down implemented, retaining server-provided analysis bounds,
  clearing conflicting filters and preserving scope in paging/CSV.
- Final checks: 257 backend tests with all four persistence suites and both SQL
  regressions passed in disposable PostgreSQL; 73 UI tests across 15 files, lint
  (same 9 warnings), TypeScript/Vite build and documentation/diff checks passed.
  Isolated headless Edge ran the built frontend against the packaged API and a
  fresh synthetic database at 1440Ã—1100 and 390Ã—844: categories/uncategorized totals,
  exact merchant selection, date bounds, exclusion of similar names/other users/
  income/transfers, CSV and removable filtering passed. Screenshots inspected;
  no horizontal overflow. Temporary API, browser, database and HTTP server stopped
  and removed. Browser fixture/scenario were ad hoc; permanent regressions are
  in the UI tests and ClassificationPersistenceTest.
- Status/next: verified for isolated end-to-end scope. User restarts/deploys the
  updated API/UI to see the additions; no migration required. No existing service
  restart, real financial access, live mutation, agent commit or push.

## Checkpoint: Analysis merchant ranking

- Owner/scope: current chat; correct the backend top-five merchant query to select
  total expense descending before applying its limit. Count and name resolve ties;
  the dashboard already renders the API order. No frontend or schema change.
- Checks: Java 21 offline persistence runner passed 254 backend tests, all four
  persistence suites and both SQL migration regressions in disposable PostgreSQL.
  The new analytics regression verifies a large single expense outranks frequent
  small purchases, top-five selection, tie order, decimal totals and exclusion of
  other users, income, own transfers and dates outside the selected month.
  Temporary cluster stopped/removed; diff and documentation links checked.
- Status/next: verified for isolated backend scope; restart/deploy the updated API
  with authorization to see the corrected order. No live-data changes, existing
  service restart, browser acceptance, commit or push. Recommendations for category
  breakdown, merchant drill-down and explicit period comparisons were not implemented.

## Checkpoint: retire transaction tags and notes

- Owner/scope: current chat; remove tags/notes from entity/DTO/update logic,
  contact/category search, filters, table, CSV and shared client types. Category
  editing/rules remain; Android sync is unchanged. New bootstrap schema omits both
  columns; an explicit incremental migration is prepared for existing databases.
- Status: implemented; verified with synthetic data. See
  [deployment order and migration](domain/transaction-metadata-retirement.md).
- Checks: 67 UI tests across 14 files, TypeScript/Vite build and lint (same 9
  warnings) passed. Java 21 offline persistence runner passed 253 backend tests,
  including all four persistence suites, plus provenance and new metadata SQL
  regressions in six fresh disposable databases. Metadata migration ran twice,
  preserving amounts/owners/instruments/categories and per-user uniqueness.
  Temporary PostgreSQL stopped and its fixtures were removed. All 18 script
  regression groups passed; diff and documentation links checked.
- Limits/next: no real financial database migration or existing-service restart,
  browser/mobile visual acceptance, agent commit or push. Deploy API/UI together,
  back up any historical metadata needed, then authorize/apply the migration on
  the intended database. No live data was deleted; no further feature started.
  Subsequently the user reported successful backup and migration (`COMMIT`) on
  the local database; that operational result was not independently inspected.

## Dashboard checkpoint: integrated movement review

- Owner/scope: current chat; replace Pendientes navigation with review filters in
  Movimientos and contextual rule creation. Status: implemented; automated checks
  passed, end-to-end/browser acceptance pending. See [behavior](domain/classification.md)
  and [contract](architecture/contracts.md).
- Paths: transaction controller/service/CORS and their tests; UI navigation,
  movement/date filters, finance hook, API client, rule dialog, detail and tests.
  Updated UI README. The unrelated AGENTS.md change was preserved.
- Checks: 67 UI tests across 14 files; TypeScript/Vite build passed. Lint completed
  with 9 warnings (8 pre-existing, one for guarded pagination correction after a
  server response). 241 database-free backend tests passed with email scheduling
  disabled and an unreachable database URL. HTTP 200 confirmed updated menu,
  review-filter and detail modules served by local Vite; this is not visual QA.
- Limits: no browser/mobile or live API end-to-end acceptance, persistence suite,
  financial mutations, migration, service restart, commit or push. Unit/HTTP tests
  use synthetic mocks. The API suite needed execution outside the process sandbox
  after Mockito stalled there.
- Next action: deploy/restart the updated API with authorization, then check review
  filters, CSV and rule-dialog focus/cancellation at desktop/mobile sizes. The UI
  rejects review responses from an API lacking the matching capability header.
  No additional feature work before that end-to-end verification.

## Current checkpoint: Android transport and credential-backup policy

- Owner: current chat; scope: release HTTPS, redirect/token protection and backup
  exclusions without changing financial ownership or pairing storage identities.
- Status: implemented and verified for local policy/artifact scope; 1.3.7 (20).
- Changes: Android network security configuration, central request policy,
  actionable HTTPS diagnostic, backup exclusions and release checks in CI. See
  [capture progress](android/capture-progress.md).
- Checks: 81 JVM tests per debug/captureTest/release variant, including loopback
  HTTP rejection, allowed debug HTTP, untrusted TLS rejection and pending-row
  preservation. All APK variants and isolated instrumentation assembled; actual
  manifests and optimized release XML policies were inspected.
- Limitations: no APK installation, real-backend request, backup restore/transfer,
  lifecycle rerun or hosted CI execution. Signing/production deployment is separate;
  prior remote backups are not deleted by the new exclusion policy.
- Next action: user reviews/commits the focused groups, checks hosted CI and then
  performs authorized physical-device/provider and deployment acceptance.
  No agent commit or push was performed. The prior backend/setup
  evidence remains in [its record](development/persistence-progress.md).

## Frontend review checkpoint

- Owner/scope: frontend review/fix chat; dashboard behavior, navigation and usability.
  Status: fixes implemented; automated verification passed for stated scope;
  visual acceptance pending.
  See [findings and evidence](ui/frontend-review-2026-10-23.md).
- Changes: query-scoped resources and errors, separate Home recent movements,
  preserved classification drafts, fresh category catalogs, explicit CSV failures,
  native selects/mobile menu, URL section navigation and responsive movement table.
  Updated UI README and review report; permanent regressions added under ui/tests.
- Checks: final run passed 60 UI tests across 12 files, including 14 new
  regressions, using a workspace temporary directory. Lint completed with 8
  remaining warnings (12 before the fixes); TypeScript/Vite production build,
  diff whitespace and documentation link checks passed. No financial operations.
- Limitations: integrated browser could not reach local Vite (connection timeout);
  no visual/mobile acceptance or real backend/OAuth/financial operations performed.
- Next action: perform visual/keyboard acceptance with synthetic data and review
  the proposed commit groups in the report. No commit or push.

## Frontend visual foundations checkpoint

- Owner/scope: current chat; first incremental visual layer after restoring the
  original layout. Status: implemented; automated/delivery checks passed; user
  visual acceptance pending before further redesign.
- Changes: shared palette keeps the blue family (#2c4f99) with clearer neutral
  text. At the user's request, original Aptos/Segoe UI families, display variants
  and small-label typography are restored; Manrope/Onest packages are removed.
  Sidebar, Home and AnÃ¡lisis lose slogans and redundant descriptions. Card/grid
  structure, financial logic, semantic flow colors and navigation are unchanged.
  The auth test now identifies the monthly region rather than marketing copy.
- Paths: ui/src/index.css, package manifests, SidebarNavigation, HomeView,
  MyMoneyView, auth-session test and UI README. No real screenshot data copied.
- Checks after restoring fonts: 60 UI tests across 12 files passed; lint completed
  with the same 8 warnings; TypeScript/Vite build passed without bundled fonts.
  Comparing index.css against the original baseline leaves only palette changes.
  Text contrast checked: muted text/canvas 5.25:1 and white/brand 7.82:1. HTTP 200
  from localhost:5173 confirmed the restored font stacks and retained palette;
  the prior concise Home delivery check remains applicable.
- Limitations: no desktop/mobile screenshot or full visual acceptance. No backend
  changes, financial operation, service restart, agent commit or push.
- Next action: user reviews retained colors/copy with original typography in the UI;
  keep structural work separate until this layer is accepted.

## Dashboard navigation checkpoint: remove budgets

- Owner/scope: current chat; remove the unplanned budget feature. Status:
  implemented and verified for automated/delivery scope; visual acceptance pending.
- Changes: removed Presupuestos, the empty PrÃ³ximamente group, its route/type,
  App branch and unused PlaceholderView/export. Desktop/mobile share the menu.
  Legacy budget URLs use the existing unsupported-view fallback to Inicio.
- Checks: 61 tests passed, including a retired-link/navigation regression; lint
  completed with the same 8 warnings; TypeScript/Vite build and diff checks passed.
  HTTP 200 from localhost:5173 confirmed the updated menu and navigation modules.
- Limits/next: no screenshot, financial changes or service restart; user reviews
  the shorter menu and commits the focused group. No agent commit or push.

## Next priorities

1. Complete remaining Android acceptance using the detailed capture record.
2. Review and selectively version reusable local skills; do not publish personal
   configuration or private fixtures wholesale.
3. Repeat [the five-question evaluation](development/agent-evaluation.md) in a fresh
   clone after the user commits/transfers this follow-up; the existing-checkout
   evaluation is recorded, but is not fresh-clone evidence.

## Task continuity

Follow the [checkpoint protocol](development/agent-workflow.md#checkpoints-and-concurrency).
This file records current state; keep historical evidence in the owning area record.
