# Savio₹ Personal Finance Ledger

Savio₹ keeps a monthly record of payments, refunds and bills from bank alerts and manual entries.

## Language

### Ledger and Money

**Transaction**:
A movement of money recorded in the **Ledger**. Purchases, transfers, bill payments and refunds are all transactions.
_Avoid_: Expense for every movement, Item

**Ledger**:
The personal history of **Transaction** records, including movements that do not count toward **Net Spend**.

**Spend**:
An eligible outgoing **Transaction**. It includes both **Merchant Spend** and eligible **Transfer** payments.
_Avoid_: Total outflow, All transactions

**Manual Transaction**:
A **Transaction** saved from a form, including a reviewed SMS draft. Its generated summary can differ from the original bank message.

**Merchant Transaction**:
A **Transaction** classified as a merchant purchase or credit. The merchant filter can show a **Refund** or a purchase with a **Manual Exclusion**, even when neither adds to **Spend**.
_Avoid_: Merchant Spend

**Merchant Spend**:
The portion of **Spend** paid to merchants. **Transfer** payments have a separate subtotal.

**Gross Spend**:
The total value of eligible outgoing **Transactions** before **Refunds**.
_Avoid_: Net Spend, Total outflow

**Net Spend**:
**Gross Spend** less applicable **Refunds**, with a minimum of zero for the period. A **Category** balance can still be negative.
_Avoid_: Gross spend, Total outflow

**Excess Refunds**:
The credit left when **Refunds** exceed **Gross Spend** in a group of payments. For example, a ₹100 merchant credit left over after all merchant purchases are offset reduces ₹300 in eligible **Transfers** to ₹200 in monthly **Net Spend**.

**Future-dated Transaction**:
A **Transaction** whose recorded time has yet to arrive. It remains visible in the **Ledger** and counts toward totals only when due and otherwise eligible.

**Pending Conversion**:
A **Transaction** whose amount is known in its original currency but unavailable in the ledger currency. Its value is unknown for totals in that currency.
_Avoid_: Zero spend

**Conversion Coverage**:
How much of a total can be calculated in the **Ledger** currency. Coverage is complete if no eligible amount is pending, partial if some are pending and unavailable if every eligible amount is pending.

**Converted Spend**:
The available portion of **Net Spend** when some eligible amounts await conversion. Figures based on it are provisional, and spending is unavailable when all eligible amounts are pending.

**Transfer**:
A payment to another person or destination account. An eligible transfer contributes to **Spend**, while a **Self Transfer** does not.
_Avoid_: P2P

**Self Transfer**:
A **Transaction** between the owner’s accounts that stays outside **Net Spend**.
_Avoid_: Internal transfer, Own-account transfer

**Credit Card Bill**:
A **Transaction** paying a card statement. It stays outside **Net Spend** because the original purchases count toward spending.
_Avoid_: Card payment, Card purchase

**Refund**:
A confirmed return of money, recorded as an adjustment to a purchase or as a separate credit. A separate credit offsets spending only when eligible.
_Avoid_: Refund intimation, Settlement

**Linked Refund**:
A **Refund** that reduces the original purchase once and sets a minimum for the total refund on that purchase. A December credit linked to a November purchase reduces November **Net Spend** when the credit posts.

**Standalone Refund**:
A **Refund** recorded separately from any purchase. An eligible December credit reduces December **Net Spend**, even if the purchase occurred in November.
_Avoid_: Linked Refund

**Refund Intimation**:
A notice that a return of money has started. It has no effect on **Net Spend** until settlement.
_Avoid_: Confirmed refund

### Merchants and Instruments

**Merchant**:
The business, vendor, or recipient named on a **Transaction**.
_Avoid_: Payee, Vendor, Store, Counterparty

**Alias**:
A user-chosen display name that replaces raw bank or gateway text for a **Merchant**.
_Avoid_: Nickname, Normalized Name, Display Label

**Merchant Rule**:
A saved match that assigns a **Category** and optional **Alias**. It can identify an exact merchant, a transfer reference, a word or phrase, or a regular expression.
_Avoid_: Auto-rule, Tag rule

**Category**:
A classification such as Groceries or Travel assigned to a **Transaction**. Differences in capitalization and surrounding spaces refer to the same category.
_Avoid_: Tag, Bucket

**Blacklisted Merchant**:
A **Merchant** whose full name matches a blocked name, ignoring case and surrounding spaces. Matching **Transaction** records remain stored but hidden from normal lists, totals and alerts until unblocked.
_Avoid_: Deleted merchant

**Manual Exclusion**:
A reversible mark on one **Transaction** that leaves it visible and outside **Net Spend**. Clearing the mark leaves other exclusions in force.

**Instrument**:
A specific payment source used for a **Transaction**, such as a named credit card, bank account, UPI handle, or cash wallet.
_Avoid_: Account, Card, Source, Funding Method

**Instrument Rule**:
A saved identity for an **Instrument** based on an issuer, account or card name, ending or SMS markers. Distinct marker-only rules can represent different instruments.
_Avoid_: Account rule, Card mapping

**SMS Marker**:
Text or a pattern that helps identify an **Instrument** in a bank message.
_Avoid_: Merchant rule, Account number

**Transfer Destination**:
The receiving party or account on a **Transfer**. When no recipient name is known, the ledger may display the destination account’s masked suffix.
_Avoid_: Funding Source, Instrument

### Budgets, Pacing, and Radar

**Monthly Budget**:
The user's target ceiling for **Net Spend** in a calendar month.
_Avoid_: Spend Cap, Monthly Limit, Budget Cap

**Monthly Salary**:
The monthly take-home income used to estimate the amount left after **Net Spend**.
_Avoid_: Monthly budget, Savings goal

**Savings Goal**:
An optional user-set target for money to retain from **Monthly Salary** after **Net Spend**.
_Avoid_: Monthly Budget, Savings Balance

**Category Limit**:
A monthly ceiling for an eligible **Category**, with warnings near 80%, at the limit and above it. When older limits disagree for the same name, the lowest positive limit applies until edited.
_Avoid_: Category budget, Category cap

**Safe Daily Spend**:
The nonnegative amount left from the **Monthly Budget** after **Net Spend** and unpaid **Recurring Commitment** estimates, divided by the days remaining including today.
_Avoid_: Average per day, Budget pace

**Budget Pace**:
A status comparing **Net Spend** with the **Monthly Budget** and the elapsed share of the month. It describes the current pace, while **Safe Daily Spend** is an amount.
_Avoid_: Burn pace, Velocity

**Recurring Commitment**:
An individually tracked bill or subscription. Its estimated payment reduces **Safe Daily Spend** while unpaid.
_Avoid_: Fixed expense

**Reconciliation**:
A link between one **Recurring Commitment** and a payment with a positive balance after **Refunds**. A confirmed link settles the whole estimate even when the amount or **Instrument** differs.

**Possible Duplicate**:
A second eligible **Transaction** at the same named **Merchant**, within two minutes and 20% of the **Transaction** under review. Two genuine purchases can meet both conditions.
_Avoid_: Confirmed duplicate

**Spike Alert**:
A warning for an eligible payment at or above the greater of 1,500 ledger currency units and four times the median positive amount after refunds per eligible payment over the preceding 30 days. The default baseline is 500 when no eligible history exists.
_Avoid_: Anomaly spike, Outlier spend

**Budget Pace Alert**:
A warning when **Net Spend** exceeds the expected share of the **Monthly Budget** by more than 30%. Checks begin on day four with at least four days between alerts within the same month.
_Avoid_: Velocity alert

**Live Bar**:
The ongoing notification for current monthly spending and budget pace. Its saved preference and Android delivery permissions are separate.
_Avoid_: Live HUD, Live status bar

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
A portable, passphrase-protected encrypted backup of the **Ledger**, deletion history, financial targets, currency, limits, rules, instruments and blocked names.
_Avoid_: Spreadsheet export, Local snapshot

**Local Snapshot**:
An encrypted recovery point saved on demand on this device. Up to three are retained, and older snapshots may require their original passphrase.
_Avoid_: Automatic backup, Portable Vault

**Restore**:
A merge of a **Vault** or **Local Snapshot** with the **Ledger** that respects newer deletions. An older backup can leave a deleted **Transaction** absent.
_Avoid_: Reset & Rescan, Full replacement

**Vault Lock**:
A requirement to authenticate with the device screen lock or biometrics before viewing financial information in Savior.
_Avoid_: Vault passphrase, Biometric-only lock

**Privacy Shield**:
A privacy setting that hides Savior in Recents and blocks screenshots of the app.
_Avoid_: Vault Lock
