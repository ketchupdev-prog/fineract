# Open Banking & ISO 20022 – Implementation in ketchup-portals

**Purpose:** Short pointer for this repo (Fineract) to where Open Banking and ISO 20022 are implemented. Fineract does **not** call banks or build ISO messages; the Buffr G2P backend (ketchup-portals) does.

---

## Where it lives

| Area | Location | Notes |
|------|----------|--------|
| **Open Banking** | ketchup-portals | Real Data Provider calls; **no mocks**. 503 when not configured. |
| **ISO 20022** | ketchup-portals | pain.001 (payment initiation), pacs.002 (payment status); **no mocks**. |
| **NAMQR** | ketchup-portals | `POST /api/v1/mobile/qr/generate`, `.../qr/validate`; Token Vault when configured. |
| **Fineract** | This repo | Ledger, vouchers, wallets, PIN. Called by ketchup-portals **after** bank/Token Vault success. |

---

## Docs and code (ketchup-portals)

- **Doc:** `ketchup-portals/docs/OPEN_BANKING_AND_ISO20022.md` — env vars, flows, no-mocks policy.
- **Open Banking client:** `ketchup-portals/src/lib/open-banking-client.ts` — getBanksFromProvider, createConsentWithProvider, exchangeCodeWithProvider, fetchWithMtls.
- **ISO 20022:** `ketchup-portals/src/lib/iso20022.ts` — buildPain001(), parsePacs002().
- **NAMQR:** `ketchup-portals/src/lib/namqr.ts`; routes under `src/app/api/v1/mobile/qr/`.

---

## Flow

1. **Mobile** uses ketchup-portals for: Open Banking (banks, consent, token-exchange), NAMQR generate/validate, and (when built) cash-out/voucher redeem.
2. **ketchup-portals** talks to Data Provider (Open Banking + mTLS), builds pain.001 for bank transfer, parses pacs.002 for status.
3. **After** bank or Token Vault success, ketchup-portals calls **Fineract** (this repo) for ledger updates via:
   - **POST /api/v1/mobile/fineract/vouchers/{id}/redeem** — voucher redemption (id = Fineract voucher ID).
   - **POST /api/v1/mobile/fineract/wallets/{id}/withdraw** — wallet debit for cash-out (id = Fineract wallet ID).
   Env: `FINERACT_BASE_URL`, `FINERACT_USERNAME`, `FINERACT_PASSWORD`, `FINERACT_TENANT_ID`. 503 when not set. See **FINERACT_PRD_ALIGNMENT.md** §6.

---

See also: `FINERACT_PRD_ALIGNMENT.md` (§3 Open Banking, §4 ISO 20022, §5 NAMQR, §6 checklist).
