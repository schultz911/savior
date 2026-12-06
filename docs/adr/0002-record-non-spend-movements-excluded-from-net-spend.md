# Record non-spend movements in the ledger while excluding them from Net Spend

Credit card bill payments, self transfers, blacklisted merchants, and paired refund rows are persisted alongside countable spends in the primary Room ledger, but excluded from `Net Spend` and budget pacing by a single shared calculation layer (`SpendLedger`).

## Considered Options

- **Drop non-spend SMS at ingestion**: Simplifies total queries, rejected because users need visibility into card bill payments, internal account movements, and paired refunds when auditing bank statements or resolving misclassified transfers.
- **Separate SQLite tables per movement type**: Enforces type separation at the schema level, rejected because reclassifying a transaction (for example, marking an unknown transfer as a self transfer or re-tagging a card payment) would require cross-table deletes and inserts, breaking stable transaction IDs and undo flows.

## Consequences

- Credit card purchases are counted when bought rather than when the statement is paid, preventing double-counting.
- Every UI surface, notification HUD, weekly digest, and alert must compute totals through `SpendLedger` instead of summing raw rows directly.
