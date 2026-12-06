# Separate device-bound local snapshots from portable passphrase-protected vaults

Savio₹ maintains two distinct encrypted recovery mechanisms: automatic `Local Snapshots` sealed with a hardware-backed Android Keystore secret in private internal storage, and user-exported `.savior` `Vault` files sealed with `SAV2` AES-256-GCM using 120,000-iteration PBKDF2-HMAC-SHA256 from a user passphrase, with `android:allowBackup="false"` and no cloud sync.

## Considered Options

- **Cloud sync or Android Auto Backup**: Seamless cross-device restore, rejected because it violates the core privacy guarantee that raw bank SMS history never leaves the user's device without explicit export.
- **Single hardcoded passphrase for local snapshots**: Simpler implementation (the legacy `SAV1` snapshot design), rejected because any attacker with external storage access could craft a spoofed snapshot using the public passphrase.

## Consequences

- `Local Snapshots` recover smoothly on the same device with zero passphrase friction, but cannot be decrypted after a factory reset or on a new phone.
- Users moving to a new device must export and restore a passphrase-protected `.savior` `Vault`.
- Once any device-bound snapshot exists in private internal storage, shared external storage is no longer scanned for legacy snapshots.
