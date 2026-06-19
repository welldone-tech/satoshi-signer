# Transaction Review — Flow card (grouped, address-first ledger)

Design spec for the **Flow** card on the Transaction Review screen
(`TransactionReviewScreen.kt`, `FlowCard`). Originated as a design-handoff note
against the `src/review.jsx` prototype; the behaviors below are what the Android
app implements against real parsed-PSBT data. Implemented in SIG-17.

## Summary
The old Flow card was a flat list of rows (input summary → external outputs → change →
fee) where change and external destinations looked alike, addresses were secondary, and
there were no output identifiers. It's been reworked into a grouped, address-first
ledger that mirrors what the signer actually verifies on the Trezor.

## Behavior spec

### 1. Grouped by who gets paid
Outputs are split into two sections, regardless of their vout order in the PSBT:
- **Sending** — external outputs (recipients).
- **Returns to you** — change *and* any other internal/self outputs.

An output is "internal" if it pays a key the device owns. Grouping is purely
presentational; the true vout is preserved on each row. This means change sitting at any
vout (e.g. BIP-69 ordering) is handled, and **multiple internal outputs** are supported
(section shows a `· N` count when >1).

### 2. Address-first rows
Each row leads with the **address** as the primary (monospace) line — it's the thing
being verified — with amount + fiat on the right and a secondary caption below.
External rows no longer show a human label (we have no contact/labeling system yet);
caption is empty unless the address is first-time (see #5).

### 3. Output numbering = on-device confirmation order
- Only **external sends** are numbered, and numbered **sequentially (1..N)** in vout
  order — *not* by raw vout index.
- Rationale: the number is a cross-check against the Trezor's confirmation prompts. The
  device only prompts for external outputs; change/internal are auto-verified against
  its own keys and never displayed. Numbering by raw vout would show confusing gaps.
- **Internal "Returns to you" rows are not numbered** — they get a return arrow (`↩`)
  instead, since the user doesn't confirm them on the device.
- Numbering only appears when there is **more than one** external send; a single
  recipient uses a plain send arrow (no index, no `· N` count). The card adapts between
  the simple single-destination case and the multi-destination ledger.

### 4. Inputs visually subordinated
The **From your wallet** rows (inputs) are dimmed (muted address + filled chip) so the
outputs read as the bright, primary content. Inputs are context; outputs + fee are what
must be verified.

### 5. First-time address flag
External outputs paying a never-before-seen address show a `First-time address` warning
caption (amber). Derived from address history, not a user label.

> **Deferred (SIG-17):** the app has no address-history source yet, so the amber per-row
> "First-time address" caption is deferred to a follow-up ticket together with the
> history source it requires. (A separate sanity-check *warning* row, fed through
> `state.warnings`, is unrelated and unchanged.)

### 6. Change/internal row caption
Each internal row shows `↩ change · <derivation path>` or `↩ your wallet · <path>`
(green), distinguishing literal change from other self-sends, with the real address
shown above (consistent with external rows). The earlier duplicated "your wallet" label
and the parenthetical "Change (your wallet)" are gone.

## Implementation notes (SIG-17)
- **"Internal" detection comes from the PSBT's BIP32 derivations**, not a hand-set data
  flag: `parse_psbt` flags an output `is_mine` when one of its output derivations carries
  a master fingerprint that also appears on the inputs (the same key-ownership signal
  change detection already used). `is_change` is the subset that also sits on the internal
  chain (`path[-2] == 1`); `is_change ⊆ is_mine`. The owned derivation's full path is
  surfaced as `derivation_path` (e.g. `m/84'/0'/0'/1/4`). No descriptor/device round-trip
  and no `signer.py`/trezorlib change — ownership is a parse-time display concern.
- **Sequential send numbering** is the index within the external-send list, which is in
  vout order (the parser preserves vout order). It matches the order the connected device
  prompts for external outputs.
- **No raw vout index is displayed**, by design (§3): rows are ordered in vout order
  *within* each group, but the global PSBT vout order is not surfaced and there is no raw
  vout marker. The device only prompts for external outputs, so a raw vout would show
  confusing gaps; the 1..N send numbering — not raw vout — is the cross-check against the
  device prompts. True vout is preserved in the data (`outputs` list order) for correct
  ordering/grouping, not for display.
- **External labels** are intentionally omitted until a contacts/labeling feature exists.
- The **amount hero / totals** exclude every wallet-owned output (`is_mine`), so funds
  returning to the wallet (change *and* self-sends) are not counted as "sent".
- The redesigned rows leave room for a **fiat sub-line per row** + a BTC rate on the
  amount hero — wired by the separate fiat follow-up (SIG-18).
