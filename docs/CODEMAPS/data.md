<!-- Generated: 2026-12-10 | Files scanned: 79 | Token estimate: ~670 -->
# Data and Security Codemap

All financial records remain on-device (`android:allowBackup="false"`, full exclusions in `backup_rules.xml` and `data_extraction_rules.xml`).

## Room Database (`app/src/main/java/com/example/data/AppDatabase.kt`)

- Schema version: `11` (exported JSON at `app/schemas/com.example.data.AppDatabase/11.json`).
- Migrations: `MIGRATION_1_2` through `MIGRATION_10_11` (fail-loud; no destructive fallback; verified against real SQLite in `ProductionAuditFixesTest`).
- Entities and DAOs:
  - `ExpenseEntity` (`expenses`, indexed on `smsId`, `timestamp`) -> `ExpenseDao`
  - `MerchantRuleEntity` (`merchant_rules`, unique index on `merchantPattern`) -> `MerchantRuleDao`
  - `InstrumentRuleEntity` (`instrument_rules`, indexed on `last4`) -> `InstrumentRuleDao`
  - `LedgerDeletion` (`ledger_deletions`, indexed on `smsFingerprint`) -> `ExpenseDao`; records deletion, undo, and monthly reset ordering.
- Repository: `ExpenseRepository.kt` owns SMS inbox sync (`syncMutex`), manual inserts, category assignment, rule/instrument CRUD, and batch cleanup.

## Preferences and Secrets

- `data/ExpensePreferences.kt`: Stores budget, salary, savings goal, currency, theme, lock timeout, privacy shield, blacklists, category limits, and Keystore-encrypted OpenRouter API key (fails closed when `AndroidKeyStore` is available).
- Merchant blacklist entries are preferences. Matching transactions stay in Room, including when hidden from Dashboard, search, Analytics, and recurring bill candidates.
- `security/SnapshotSecretStore.kt`: Wraps a 256-bit random local snapshot secret with an `AndroidKeyStore` AES-256-GCM key (`savio.local.snapshots.v1`).
- `security/AppSecurityManager.kt`: Manages `BiometricPrompt`, timeout state, and per-process internal intent signing tokens.

## Vaults and Exports (`app/src/main/java/com/example/util/`)

- `DatabaseBackupHelper.kt`:
  - Portable `.savior` `Vault`: GZIP-compressed JSON encrypted with `SAV2` AES-256-GCM + 120,000-iteration PBKDF2-HMAC-SHA256 (`SAV1` backward-compatible on restore), 25 MiB ciphertext and 50 MiB decompressed caps, finite non-negative numeric validation, atomic pre-validation before Room/prefs writes.
  - Automatic `Local Snapshot`: Rolling device-bound files in private `filesDir/snapshots`; stops scanning external storage once any internal device snapshot exists.
  - Both backup types carry deletion records. Restore previews removals and checks approval again if the affected rows change.
- `ExcelExportHelper.kt`: Streams XML SpreadsheetML `.xls` off the main thread to `cacheDir/exports/` (scoped via `file_paths.xml`), with formula neutralization and XML escaping on every cell.
