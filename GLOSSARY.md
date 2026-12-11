# Savio₹ Personal Finance Ledger

The local-first personal finance context that turns bank, UPI, and card SMS alerts into an accurate monthly record of outflows, budgets, and commitments.

## Language

### Ledger and Money

**Transaction**:
A recorded financial movement in the ledger, whether an outgoing **Spend**, a **Transfer**, a **Self Transfer**, a **Credit Card Bill**, or a **Refund**.
_Avoid_: Expense (when referring to any row), Entry, Record, Item

**Spend**:
An outgoing **Transaction** paid to a **Merchant** or recipient that counts toward monthly consumption.
_Avoid_: Expense, Purchase, Debit, Outflow

**Net Spend**:
The total **Spend** for a period after subtracting settled **Refund** amounts and excluding **Self Transfer**, **Credit Card Bill**, **Blacklisted Merchant**, and manually excluded rows.
_Avoid_: Monthly Total, Gross Spend, Total Outflow

**Transfer**:
A person-to-person outgoing **Transaction** sent to an individual or unlabelled account, not a commercial **Merchant**.
_Avoid_: P2P, Wire, Remittance

**Self Transfer**:
A **Transaction** moving money between two of the user's own accounts; kept in the ledger for visibility and excluded from **Net Spend**.
_Avoid_: Internal Transfer, Own-Account Transfer

**Credit Card Bill**:
A **Transaction** paying off a credit card statement or card dues; kept in the ledger for payment tracking and excluded from **Net Spend** so card purchases are not counted twice.
_Avoid_: Card Payment, Card Repayment, Statement Payment

**Refund**:
A settled reversal or credit returning money from a prior **Spend**; when paired to an original **Spend**, it offsets that **Spend** instead of counting separately.
_Avoid_: Reversal, Credit Back, Chargeback, Settlement

**Refund Intimation**:
A preliminary notice that a **Refund** has been initiated or is processing; ignored until settlement arrives.
_Avoid_: Pending Refund, Refund Notice

### Merchants and Instruments

**Merchant**:
The business, vendor, or recipient named on a **Transaction**.
_Avoid_: Payee, Vendor, Store, Counterparty

**Alias**:
A user-chosen display name that replaces raw bank or gateway text for a **Merchant**.
_Avoid_: Nickname, Normalized Name, Display Label

**Merchant Rule**:
A saved mapping from a **Merchant** pattern to a **Category** and optional **Alias** that classifies matching future **Transaction** messages automatically.
_Avoid_: Auto-Rule, Category Rule, Tag Rule

**Category**:
The spending bucket assigned to a **Transaction** (such as Food & Dining, Groceries, or Bills & Utilities).
_Avoid_: Tag, Label, Bucket, Group

**Blacklisted Merchant**:
A **Merchant** whose **Transaction** records stay in the ledger while their rows are hidden and their amounts are excluded from **Net Spend**. Removing the **Merchant** from the blacklist makes those rows visible again.
_Avoid_: Ignored Merchant, Hidden Merchant, Muted Merchant

**Instrument**:
A specific payment source used for a **Transaction**, such as a named credit card, bank account, UPI handle, or cash wallet.
_Avoid_: Account, Card, Source, Funding Method

**Instrument Rule**:
A saved identity for an **Instrument** (bank name, card or account name, last four characters, and matching markers) used to group fragmented SMS references under one **Instrument**.
_Avoid_: Account Rule, Card Mapping

**Transfer Destination**:
The receiving party or account on a **Transfer**. When no recipient name is known, the ledger may display the destination account’s masked suffix.
_Avoid_: Funding Source, Instrument

### Budgets, Pacing, and Radar

**Monthly Budget**:
The user's target ceiling for **Net Spend** in a calendar month.
_Avoid_: Spend Cap, Monthly Limit, Budget Cap

**Monthly Salary**:
The user's configured monthly income reference for comparing monthly spending and savings.
_Avoid_: Monthly Budget, Default Salary

**Savings Goal**:
An optional user-set target for money to retain from **Monthly Salary** after **Net Spend**.
_Avoid_: Monthly Budget, Savings Balance

**Category Limit**:
A monthly ceiling for **Net Spend** within a single **Category** that triggers pacing alerts at 80% and 100%.
_Avoid_: Category Budget, Category Cap

**Safe Daily Spend**:
The remaining **Monthly Budget** after subtracting month-to-date **Net Spend** and unpaid **Recurring Commitment** amounts, divided by the days remaining in the month.
_Avoid_: Daily Allowance, Safe Pace

**Burn Pace**:
The status comparing current **Net Spend** against the **Monthly Budget** across the elapsed fraction of the month. It is available once a **Monthly Budget** is set.
_Avoid_: Velocity, Spend Rate

**Recurring Commitment**:
A manually tracked repeating bill or subscription predicted to recur each month and reserved against **Safe Daily Spend** until reconciled with a matching **Transaction**.
_Avoid_: Subscription, Upcoming Bill, Fixed Expense

**Anomaly Spike**:
A single countable **Spend** that significantly exceeds the user's historical trailing spending median.
_Avoid_: High-Value Alert, Outlier Spend

### Privacy and Recovery

**Inbox Sync**:
An incremental import of eligible SMS **Transaction** records into the ledger.
_Avoid_: Reset & Rescan, Restore

**Reset & Rescan**:
A rebuild of a selected calendar month's **Transaction** records from eligible SMS on the device. The rebuild replaces the existing records for that month, including manually added **Transaction** records.
_Avoid_: Inbox Sync, Restore

**Ledger Deletion**:
A recorded removal of a **Transaction** that prevents it from reappearing during **Inbox Sync** or restore. Undo reverses it, and a later **Reset & Rescan** supersedes earlier deletions for that month.
_Avoid_: Exclusion, Blacklisting, Reset

**Vault**:
A portable, passphrase-protected encrypted backup file containing the user's full ledger, deletion history, rules, and preferences for manual export or cross-device restore.
_Avoid_: Backup File, Export Archive

**Local Snapshot**:
An automatic device-bound encrypted recovery point stored privately on the phone so the user can recover without managing a passphrase.
_Avoid_: Auto-Backup, Local Backup, Rolling Backup

**Vault Lock**:
Biometric or device-credential gating that unmounts all financial views and pending actions until the user authenticates.
_Avoid_: App Lock, Biometric Overlay, Screen Lock

**Privacy Shield**:
Window-level capture protection that blocks screenshots, screen recordings, and task-switcher thumbnails of the app.
_Avoid_: Secure Flag, Screenshot Block
