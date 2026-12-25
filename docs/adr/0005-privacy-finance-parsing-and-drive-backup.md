# ADR-0005: On-Device Finance Parsing & Allow-List Google Drive Backups

- **Status:** Accepted (Pre-Slice 0, 2026-12-25)
- **Context:** Financial SMS alerts and personal API keys require strict isolation; deny-list backup filters silently leak newly added secret fields.
- **Decision:**
  1. `:int:finance-alerts` vendors only the lean AGPL-3.0 PennyWise `parser-core` logic—no Play Billing, no 1.5 GB LLM downloads, no default outbound currency APIs. Target Egypt debit/wallet flows (**CIB Arabic + InstaPay**, **Telda**, **myCIB debit**, **NBE Phone Cash**; no credit-card billing focus).
  2. Include a deterministic **deduplication engine** reconciling overlapping SMS and NotificationListener events (normalized amount + merchant/ref + time window hash) and strict negative-test fixtures (OTPs, declines, negations, unconfirmed refunds).
  3. Google Drive backups target **`appDataFolder`** exclusively using an encrypted, versioned **allow-list DTO (`HabitatBackupDto`)** that structurally cannot hold API keys or secrets. CI runs a poison-key unit test on every build.
- **Consequences:** Zero outbound telemetry on financial data and mathematically enforced secret exclusion in cloud backups.