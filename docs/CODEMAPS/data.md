<!-- Generated: 2026-12-14 | Files scanned: 93 | Token estimate: ~980 -->
# Data and Security Codemap

Room keeps the ledger on device. `backup_rules.xml` and `data_extraction_rules.xml` exclude it from backups.

## Room Database (`app/src/main/java/com/example/data/AppDatabase.kt`)

- Schema version: `15` (exported JSON at `app/schemas/com.example.data.AppDatabase/15.json`).
- `AppDatabase.MIGRATIONS` covers versions 1 through 15 without destructive fallback. `ProductionAuditFixesTest` checks migration SQL. `SchemaMigrationTest` upgrades exported schemas 7 through 14 and checks query plans.
- Entities and DAOs:
  - `VaultAlias` and `PendingRestore` preserve cross-device identities and recover settings after an interrupted restore via `ExpenseDao`.
  - `ExpenseEntity` (`expenses`, unique portableId and sender/timestamp/amount/smsId tuple, indexed by month and time, recurring status and time, timestamp, refundPurchaseId and smsId) -> `ExpenseDao`
  - `MerchantRuleEntity` (`merchant_rules`, unique index on `merchantPattern`) -> `MerchantRuleDao`
  - `InstrumentRuleEntity` (`instrument_rules`, indexed on `last4`) -> `InstrumentRuleDao`
  - `LedgerDeletion` (`ledger_deletions`, indexed on `smsFingerprint`) -> `ExpenseDao`; records deletion, undo, and monthly reset ordering.
- Repository: `ExpenseRepository.kt` owns SMS inbox sync (`syncMutex`), manual inserts, category assignment, rule/instrument CRUD, and batch cleanup.

`claimInboxSms` pairs a broadcast with its inbox ID by sender and trimmed body within 60 seconds. Distinct inbox IDs stay separate.

12 → 13 adds both restore tables. After restart, `finishPendingRestore` applies only committed settings.

Migration 11 → 12 adds `reconciledBillId` for a bill. `refundPurchaseId` identifies a purchase. Both refer to `portableId`.

13 → 14 indexes `refundPurchaseId`. 14 → 15 replaces the month index with `(monthKey, timestamp)` and `(isRecurring, timestamp)`.

## Preferences and Secrets

- `data/ExpensePreferences.kt`: Stores budget, salary, savings goal, currency, theme, lock timeout, privacy shield, blacklists, category limits, and Keystore-encrypted OpenRouter API key (fails closed when `AndroidKeyStore` is available).
- The blacklist matches trimmed names regardless of case. Hidden transactions remain in Room. `effectiveCategoryLimits` keeps the lowest positive limit across case variants.
- `security/SnapshotSecretStore.kt`: Wraps a 256-bit random local snapshot secret with an `AndroidKeyStore` AES-256-GCM key (`savio.local.snapshots.v1`).
- `security/AppSecurityManager.kt`: Manages `BiometricPrompt`, timeout state, and per-process internal intent signing tokens.

## Vaults and Exports (`app/src/main/java/com/example/util/`)

- `DatabaseBackupHelper.kt`:
  - Portable `.savior` `Vault`: GZIP-compressed JSON encrypted with `SAV2` AES-256-GCM + 120,000-iteration PBKDF2-HMAC-SHA256 (`SAV1` backward-compatible on restore), 25 MiB ciphertext and 50 MiB decompressed caps, finite non-negative numeric validation, atomic pre-validation before Room/prefs writes.
  - Save creates a device-bound `Local Snapshot` in private `filesDir/snapshots`. Retains up to three. Older snapshots may require their original passphrase.
  - Both backup types carry deletion records. Restore merges records, honors newer deletions and previews removals, linked adjustments, settings and rule changes before writing.
- `VaultSmsIndex.kt` checks nearby SMS matches in both directions within 60 seconds. Ambiguous matches and differing timestamps still stop restore.
- `ExcelExportHelper.kt` writes unencrypted SpreadsheetML `.xls` files in `cacheDir/exports/`, including hidden rows and saved messages. Pending and future rows omit net spend. Cleanup runs after five minutes and retries at startup.

`VaultPayload.kt` decodes backups. `VaultIdentities.kt` reconciles aliases and deletions. `DatabaseBackupHelper.kt` handles approval and rollback.
