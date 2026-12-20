# Cashflow rules

## What the product measures

The product measures recorded money movements, not available balances in bank
accounts. Records come from authorized automatic capture or explicit manual entry.
A receipt, notification or manual entry cannot establish a live account balance.

| Flow type | Meaning | Effect on expense metrics |
| --- | --- | --- |
| `EXPENSE` | Money paid out in a recognized operation | Included |
| `INCOME` | Money received in a recognized operation | Excluded |
| `INTERNAL_TRANSFER` | Movement between the user's own accounts | Excluded |

For a selected period, net flow is incoming money minus expenses. The legacy
summary field `netBalance` is this computed flow, not a bank balance. Internal
transfers are reported separately. Period and all-history totals must be labeled
according to their scope; do not combine them as if they cover the same dates.

An explicitly confirmed payment of the user's own credit card has
`operationType=OWN_CARD_PAYMENT` and `flowType=INTERNAL_TRANSFER`: purchases were already expenses when captured. Repayment
retains its positive amount and history but contributes to neither income nor
expenses/net flow. This is not a live card balance or debt calculation. Card
purchases and payments of third-party cards remain expenses. Recognition in each
provider adapter requires explicit own-card operation evidence, not just a bank,
contact name or the word "card". `UNKNOWN` operation metadata preserves existing
flow and does not mean that a movement is excluded from expenses. Historical rows default to `UNKNOWN`.
Own-card BCP email hashes retain their legacy pre-fix flow input so reprocessing
cannot create a second movement.

Analysis ranks up to five merchants in each view after aggregating all active
expenses in the authenticated user's selected period. The amount ranking sorts
by total expense descending, then by expense count descending. The frequency
ranking sorts by expense count descending, then by total expense descending.
Both use exact merchant names for grouping and sort by name ascending for the
final tie-break. Each merchant's percentage uses total period expenses.

Analysis also groups every expense by trimmed category name, merging null/blank
names into the uncategorized group. All groups, including historical categories,
contribute to period expenses; their percentages use that same expense total.
Displayed percentages are rounded to one decimal and may not sum to exactly 100.

## Evidence and amount

- A bank name or currency amount alone is insufficient evidence of a transaction.
- Automatic capture requires a supported source and an identifiable confirmation of a financial operation.
- Manual entry is an explicit authenticated assertion with `MANUAL` origin, not a fabricated provider receipt.
- Read the operation amount, not rewards, limits, advertising figures or unrelated amounts.
- Preserve positive amounts and represent direction with `flowType`.
- Reject conflicting evidence rather than silently assuming an expense.
- Java and Kotlin calculations use `BigDecimal`; persistence currently uses `NUMERIC(10,2)`.

The transaction contract stores amounts in soles (PEN) without a currency field.
Email parsers identify the operation currency from the receipt. Email ingestion
requires confirmed PEN before writing a movement, across expenses, income and
internal transfers. A recognized receipt with another or unknown currency is
counted as omitted and marked as processed for the current user. The scan can
continue and the original message stays in Gmail.

Historical email movements predating this check may include foreign currency.
Their amounts and hashes cannot identify the original currency. Any historical
review needs the receipt or its saved capture evidence, when available. Supporting
separate currencies or conversion requires an explicit accounting contract.

The `Tarjetas y cuentas` (`FinancialInstrument`) catalog is [retired](financial-instruments.md);
automatic `channel` and `cardLast4` detection remains active without changing amounts,
flows, identity or aggregate totals.

## Identity, tenancy and deduplication

[Manual movements](manual-transactions.md) use a per-user request UUID and payload
fingerprint for retry idempotency. A manual and an email/phone capture count
separately until an explicit signed review links them. The original manual then
remains as evidence but leaves the active ledger and all financial aggregates.
The capture's original date and category are retained; cross-month effects
are previewed. Undo restores manual counting and invalidates earlier reviews.
This does not provide automatic deduplication between email and phone captures.

Every financial record must belong to the authenticated user. The database's
unique `(transaction_hash, user_id)` index protects against inserting the same
hash twice for that user; matching hashes for different users are separate records.

Current hash inputs differ:

- Android Yape notifications (1.0.2+): Android event metadata and a fingerprint of flow, normalized amount, contact and any security code. Older rows keep their original capture-minute hashes. See [recovery and compatibility](../android/notification-recovery.md).
- BCP/Yape emails: flow, amount representation, normalized merchant/contact, operation identifier (or minute fallback) and date.

The same payment arriving through email and a notification may have different
hashes. The current index does not guarantee deduplication across these sources.
Treat changes to normalization, time inputs or scale as identity changes and test
their effect on retries and already-stored transactions.

## Dates and regression examples

Transaction timestamps currently use local date-times without offsets in the
API. Gmail converts its message time to `America/Lima`; Android uses the device's
local time. These are current implementation choices, not a timezone-neutral contract.

Useful anonymized regression cases include a confirmed payment, incoming yapeo,
internal transfer, repeated sync, unsupported package, promotional reward,
administrative limit change and ambiguous operation amount. Each case should
assert the financial result, not merely that parsing returned an object.
