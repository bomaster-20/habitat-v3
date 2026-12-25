# ADR-0003: Two-Tier Hybrid Plugin System & Immutable Goal-Lock Boundary

- **Status:** Accepted — `[VERIFY: Curbox API 3 vs AIDL v7 in Slice 1]`
- **Context:** Users may only need a subset of integrations, and external plugins must not introduce arbitrary code execution or lock-bypass loopholes.
- **Decision:**
  1. **Tier 1 (Built-in Dormant Spokes):** All `:int:*` modules compile in behind `:core:domain` port interfaces and stay **dormant/off by default** until enabled by the user.
  2. **Tier 2 (GitHub Extensions Hub):** Strictly **declarative** manifests/parser rules/configs with pinned SHA/hash verification. No dynamic DEX loading.
  3. **Immutable Locks (`:int:curbox`):** Expose zero "Turn Off Locks", pause, or bypass actions in either domain ports or Compose UI. Enforce caller verification on IPC handshakes.
  4. **Read-only Anki (`:int:anki`):** Vendor only `FlashCardsContract.kt` and restrict to `ContentResolver.query` calls.
- **Open Verification (Slice 1):** Confirm whether installed Curbox builds on S21 FE / Honor Pad 10 match `CURBOX_API.md` (AIDL v7) or an older/feature "API 3" tier before writing the final `.aidl` adapter.