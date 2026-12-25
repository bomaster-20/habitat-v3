# ADR-0006: Encrypted LAN QR-Code Pairing (Phone ↔ Tablet)

- **Status:** Accepted (Pre-Slice 0, 2026-12-25)
- **Context:** Syncing between **Galaxy S21 FE** and **Honor Pad 10** without a central backend requires secure local discovery that survives flaky Wi-Fi and AP isolation.
- **Decision:**
  1. Pair via an ephemeral QR code encoding local endpoint, public key, and one-time nonce/token.
  2. Establish a mutually authenticated, encrypted LAN session with explicit **lease TTL**, replay protection, and user-facing device revocation.
  3. Resolve concurrent edits deterministically (field-level LWW / revision counter).
  4. Degrade gracefully with clear offline messaging when Wi-Fi reports "no internet" or router AP isolation blocks peer traffic; never block local app usage.
- **Consequences:** Private, server-free phone ↔ tablet sync with predictable recovery when local networking fails.