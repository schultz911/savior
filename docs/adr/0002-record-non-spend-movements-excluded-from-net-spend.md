# Record non-spend movements in the ledger while excluding them from Net Spend

Credit card bill payments, self transfers, blacklisted merchant transactions, and paired refund rows stay in Room. `SpendLedger` excludes them from `Net Spend` and budget pacing.

Since 3.1.5, the Dashboard, search, and Analytics also hide transactions for blacklisted merchants. Settings lists the merchant names. Removing a merchant from the blacklist restores its transaction rows because the records remain in Room.

## Considered Options

- **Drop non-spend SMS at ingestion**: Simplifies total queries, rejected because users need visibility into card bill payments, internal account movements, and paired refunds when auditing bank statements or resolving misclassified transfers.
- **Separate SQLite tables per movement type**: Enforces type separation at the schema level, rejected because reclassifying a transaction (for example, marking an unknown transfer as a self transfer or re-tagging a card payment) would require cross-table deletes and inserts, breaking stable transaction IDs and undo flows.

## Consequences

- Credit card purchases are counted when bought rather than when the statement is paid, preventing double-counting.
- Every UI surface, notification HUD, weekly digest, and alert must compute totals through `SpendLedger` instead of summing raw rows directly.
