# Fineract vs Buffr G2P PRD – Open Banking, ISO 20022 & NAMQR

**Purpose:** Map Buffr G2P PRD (§14 NAMQR & Open Banking, §17 ISO 20022 & Open Banking API) to **Fineract** (core banking / ledger) vs **Buffr G2P backend** (mobile API, bank gateway, Token Vault). Ensures full PRD compliance when both are implemented.

**PRD source:** `buffr-g2p/mobile/docs/PRD.md` (v1.23).

**Gap closure status:** Fineract implementation is **complete** for PRD-aligned ledger/voucher/wallet/PIN; optional items (trust account debit, SmartPay/IPS sync) are **deferred**. Mobile app has **closed** NAMQR (TLV parse, CRC Tag 63), 2FA, and Open Banking consent (OAuth + WebView). **Open Banking**, **ISO 20022**, and **NAMQR** generate/validate are **implemented in ketchup-portals** with **no mocks** (503 when not configured). **Flow orchestration** (voucher redeem and cash-out calling Fineract after Token Vault/bank success) is implemented in ketchup-portals via `POST /api/v1/mobile/fineract/vouchers/{id}/redeem` and `POST .../fineract/wallets/{id}/withdraw`; 503 when Fineract is not configured.

---

## 1. Responsibility split

| Layer | Role | PRD sections |
|-------|------|--------------|
| **Fineract** | Core banking: vouchers, wallets, ledger, G2P lifecycle, audit | Voucher/wallet data; redemption tracking; wallet PIN; trust-account tracking (optional) |
| **Buffr G2P backend** | Mobile API (`/api/v1/mobile/*`), Open Banking proxy, ISO 20022 conversion, NAMQR/Token Vault | §17.1–17.5, §14.3, §9.4 |
| **Mobile app** | NAMQR TLV encode/decode, CRC, Signed QR, OAuth redirect, 2FA | §14.1, §4.5, §11.8 |

Fineract does **not** call banks or the Token Vault. The Buffr backend orchestrates: it calls Fineract for voucher/wallet operations and, for bank cash-out, calls the bank (Open Banking PIS) then debits the wallet in Fineract.

---

## 2. What Fineract implements (PRD-aligned)

- **G2P vouchers:** Create, redeem (to wallet / external), expire; redemption audit trail; `GET /v1/vouchers/{id}/redemptions`.
- **Wallets:** Create, deposit, withdraw, transfer, freeze, unfreeze, close; balance and transactions; **PIN** (setPin / verifyPin, 4-digit, lock after 5 failures).
- **Ids:** External IDs for Buffr (`buffr_voucher_{id}`, `buffr_user_{userId}`) for sync with Buffr backend/Neon.
- **API:** REST under `/v1/vouchers`, `/v1/wallets`, `/v1/walletproducts`, `/v1/voucherproducts`, `/v1/wallets/{id}/transactions`.

This covers the **ledger and lifecycle** side of PRD G2P flows (voucher redemption methods, wallet cash-out from balance). It does **not** implement Open Banking, ISO 20022, or NAMQR/Token Vault.

---

## 3. Open Banking (PRD §17.1, §17.4, §14.2)

Implemented in **ketchup-portals** (Buffr G2P backend), not in Fineract. **No mocks:** real Data Provider calls with mTLS (QWAC) and Open Banking headers; 503 when not configured.

| Requirement | Where | Status |
|-------------|--------|--------|
| Response shape `data` / `links` / `meta` | ketchup-portals when calling banks | **Implemented** |
| Headers: `Authorization: Bearer`, `x-v`, `ParticipantId`, `x-fapi-interaction-id` | ketchup-portals → Data Provider | **Implemented** (`src/lib/open-banking-client.ts`) |
| mTLS with QWAC for TPP ↔ Data Provider | ketchup-portals (`fetchWithMtls`, optional cert/key) | **Implemented** |
| OAuth 2.0 / OIDC, PAR, PKCE, token exchange | ketchup-portals + mobile (redirect, consent WebView) | **Implemented** |
| Endpoints: `GET /api/v1/mobile/open-banking/banks`, `POST .../consent`, `POST .../token-exchange` | ketchup-portals | **Implemented** |

**Fineract** stays the system of record for wallet and voucher balances; it does not call banks. See **ketchup-portals/docs/OPEN_BANKING_AND_ISO20022.md** for env and usage.

---

## 4. ISO 20022 (PRD §17.3)

Implemented in **ketchup-portals** when talking to banks/clearing, not in Fineract. **No mocks:** build pain.001 for payment initiation; parse pacs.002 for status.

| Buffr flow | ISO 20022 message | Direction | Owner |
|------------|-------------------|-----------|--------|
| Bank transfer (cash-out) | pain.001 (Payment Initiation) | TPP → Bank | ketchup-portals: `src/lib/iso20022.ts` buildPain001(); send to bank with mTLS + OAuth |
| Bank transfer status | pacs.002 (Payment Status) | Bank → TPP | ketchup-portals: parsePacs002(); optionally notify Fineract |
| Account statement (AIS) | camt.052 / camt.053 | Bank → TPP | ketchup-portals if using bank for trust account info |
| Incoming credit | pacs.008 / camt.054 | Bank → TPP | ketchup-portals: on notification, credit wallet via Fineract if applicable |

**Fineract:** no ISO 20022. Backend converts between internal API (e.g. `POST /wallets/{id}/cashout` with method=bank) and bank’s ISO 20022. See **ketchup-portals/docs/OPEN_BANKING_AND_ISO20022.md**.

---

## 5. NAMQR (PRD §14.1, §14.3)

Implemented in **ketchup-portals** (Token Vault, generate/validate) and **mobile** (TLV, CRC, Signed QR), not in Fineract.

| Requirement | Where | Status |
|-------------|--------|--------|
| QR generate (TLV, Token Vault NREF) | ketchup-portals: `POST /api/v1/mobile/qr/generate` | **Implemented** |
| QR validate (Token Vault) | ketchup-portals: `POST /api/v1/mobile/qr/validate` | **Implemented** |
| Payee-presented flows (Till/Agent/Merchant/ATM, NamPost/SmartPay) | Backend + app: validate scanned NAMQR, then complete redemption/cash-out | Backend + app |
| Signed QR (Tag 66), ListVAE/ListKeys | Backend + app | Backend + app |
| CRC (Tag 63) on scan | Mobile | Per PRD §4.5 |

Fineract stores voucher and wallet state; it does not generate or validate NAMQR payloads.

---

## 6. Implementation checklist (PRD §14.3 + §17)

### Fineract (this repo)

- [x] Voucher lifecycle (create, redeem, expire) and redemption audit
- [x] Wallet lifecycle and transactions (deposit, withdraw, transfer, freeze, unfreeze, close)
- [x] Wallet PIN (setPin / verifyPin, lock after 5 failures)
- [x] `GET /v1/vouchers/{id}/redemptions`
- [x] External IDs for Buffr sync
- [ ] Trust account debit on redemption — **Optional (deferred);** can be driven by Buffr backend
- [ ] SmartPay / IPS sync — **Optional (deferred);** orchestrated by Buffr backend

**Fineract gaps:** None for PRD core. Optional items above are not blocking.

### Buffr G2P backend (ketchup-portals)

*Open Banking, ISO 20022, and NAMQR are implemented in ketchup-portals (no mocks).*

- [x] **Open Banking:** Responses to bank: `data` / `links` / `meta`; headers `x-v`, `ParticipantId`, `x-fapi-interaction-id` — **ketchup-portals**
- [x] **Open Banking:** mTLS (QWAC) + OAuth 2.0 for all calls to Data Provider — **ketchup-portals**
- [x] **Open Banking:** Endpoints: list banks, create consent, token exchange (§17.2, §17.6) — **ketchup-portals**
- [x] **ISO 20022:** pain.001 builder, pacs.002 parser; map bank transfer (cash-out) → pain.001; handle pacs.002 — **ketchup-portals** (`src/lib/iso20022.ts`)
- [x] **NAMQR:** `POST /api/v1/mobile/qr/generate` (TLV, Token Vault NREF) — **ketchup-portals**
- [x] **NAMQR:** `POST /api/v1/mobile/qr/validate` — **ketchup-portals**
- [x] **Flows:** Voucher redeem (wallet/NamPost/SmartPay) and cash-out (bank/till/agent/merchant/ATM) call Fineract for ledger updates after Token Vault / bank success — **ketchup-portals** (`POST /api/v1/mobile/fineract/vouchers/{id}/redeem`, `POST .../fineract/wallets/{id}/withdraw`; `src/lib/fineract-client.ts`)

### Mobile app (buffr-g2p)

- [x] **NAMQR:** TLV parse (in `scan-qr.tsx`), CRC (Tag 63) in `utils/crc.ts` (TLV-aware per F6), abort non-NAMQR before Token Vault (F7). Signed QR (Tag 66) verification optional per §4.5.
- [x] **Open Banking:** OAuth redirect, consent WebView (`components/OpenBankingConsentWebView.tsx`), `services/oauth.ts`; deep link and token storage per §11.8.
- [x] **2FA:** TwoFAModal; verification_token used for redeem, cash-out, send, group send/request, loan apply (§11.4.13).

**Mobile gaps:** None for this checklist. The mobile app wires to the backend endpoints and flows above; no open backend gaps for this checklist.

---

## Part B – Full implementation reference (PSD-1, PSD-3, PSD-12, ETA 2019, NAMQR)

The following sections contain the **full text of regulatory and NAMQR requirements** relevant for implementation. Use them as the single source when implementing Fineract, Buffr backend, or mobile app behaviour.

---

### B.1 PSD-1 – Licensing and authorisation of payment service providers (Bank of Namibia, Gazette 8308, 15 Feb 2024)

**Definitions (excerpts for implementation):**

- **Electronic money** means monetary value as represented by a claim on its issuer, which is (a) stored electronically, magnetically or digitally; (b) issued on receipt of funds (legal tender) of an amount equivalent to the monetary value issued; (c) accepted as a means of payment by persons other than the issuer; and (d) redeemable on demand for cash in Namibia Dollar.
- **Payment instruction** means an order to make a payment or transfer funds.
- **Payment instrument** means any device, procedure or process licensed or authorised by the Bank by which a payment instruction is issued for the purpose of obtaining money, making payments or transferring funds.
- **User** means any person that uses a payment service in their capacity as a payer or a payee or both.

**§10.4 Consumer protection requirements (binding):**

- 10.4.1 A draft or final **consumer protection policy** explaining how the payment service provider will reduce the risk of fraud or other forms of user abuse, including: (a) clarification of the roles and responsibilities of the payment service provider, agents, and users; (b) **sufficient and accessible information to users on their rights and responsibilities**; and (c) **a clear description of available payment services and the fees or charges** for using these services.
- 10.4.2 The draft written or electronic **agreement** entered into with every user must at minimum: (a) include the identity of the user; (b) **provide clear guidance on the user's right to redemption, including conditions and fees for redemption**; and (c) **include information on available redress procedures for complaints together with the address and contact information** of the payment service provider.

**§16.6–16.11 Complaints (binding):**

- Within six (6) months after commencing business, establish a **user care system** to address complaints. Prior to that, provide adequate means for users to file complaints; complaints must be **addressed within fifteen (15) days** from receipt.
- Complaints may be lodged in writing, within **ninety (90) days** from the date of occurrence.
- Acknowledge all complaints to the complainant.
- Where a complainant is not satisfied, provide the option of pursuing an **identified escalation process** by which the decision may be examined by a suitably qualified person.
- **§16.13 Liability:** A payment service provider is **liable for any fraudulent payment transaction**, whether before or after the user informs the payment service provider of any potential or suspected fraud, **except where** (a) the user acts fraudulently; or (b) the user acted negligently and did not take reasonable steps to keep safe its personalised security credentials.

**Implementation:** App and backend must expose fees/charges, redemption rights, complaints process, contact details, and escalation path per §10.4 and §16. Legal copy in `legalTerms.ts` (or equivalent) and in-app screens (Fees and charges, Contact us, Help centre) must align.

---

### B.2 PSD-3 – Issuing of electronic money (Bank of Namibia, Gazette 7064, 28 Nov 2019)

**Definitions:**

- **Electronic money (e-money)** means monetary value as represented by a claim on its issuer, that is (a) stored electronically; (b) issued on receipt of funds; (c) accepted as a means of payment by persons other than the issuer; and (d) redeemable upon demand for cash in Namibia Dollar.
- **Outstanding electronic money liabilities** means the aggregate of all unredeemed e-money funds held in individual wallets, business and agent wallets.
- **Trust account** means an account under the control of an e-money issuer held at a licensed banking institution for and on behalf of e-money users who have exchanged cash for e-money.

**§11.1 Characteristics of e-money (binding):**

- E-money wallets and transactions must be **denominated in Namibia Dollar** and e-money balances **redeemed at par value**.
- E-money issuers **may not pay interest** to customers for funds held on e-money wallets; loyalty bonus or reward points may **not** be converted into cash or e-money.
- Customer funds in e-wallets are **not** "deposits"; must be treated as **accounts payable** for accounting purposes.
- E-money issuers are **not permitted to offer credit or intermediate** e-money customer funds.

**§11.2 Safe storage of customer funds (binding):**

- Open and maintain a **trust account** with a banking institution for pooling funds received from customers and agents in exchange for e-money.
- E-money funds in the trust account **may not** form part of the issuer's assets or liabilities and **may not** be used to meet any debt obligation.
- Funds **may not be comingled** with funds of any other natural or legal person other than e-money users or agents on whose behalf the funds are held.
- **At all times, the aggregate value of the pooled funds must equal at least 100% of the value of all outstanding e-money liabilities.** Reconcile **daily**; address any deficiencies within **one (1) business day**.
- Annually within 30 days of the next calendar year, furnish the Bank with **proof of compliance** to this section.

**§14 Customer protection (binding):**

- 14.3 **All fees and charges** related to e-money services must be **transparently displayed** in the e-money issuers' outlets, transacting platforms, banking halls and websites, and must **not** be misleading or bundled so that customers pay exactly the price that is publicly displayed.
- 14.4 Display at all premises and those of agents **information on how customers can bring disputes and complaints**, including contact details or other accessible methods for expeditious resolution.

**§11.4 Dormant wallets:**

- Consider dormant if **no transaction for six (6) consecutive months**. Notify customer **one (1) month before** the 6-month period. **No fees or interest** on dormant wallets. Handle funds per 11.4.5 (return to account, or to sender, or separate account for three years then scheme development per reporting).

**Implementation:** If Buffr/Ketchup issues e-money, backend and/or Fineract must support trust-account tracking, 100% backing, no interest on wallet balance, and transparent fees/redemption in app and legal terms.

---

### B.3 PSD-12 – Operational and cybersecurity standards (Bank of Namibia, Gazette 7984, effective 1 July 2023)

**Definitions:**

- **Two-factor authentication** means a two-step verification method which provides users with two different authentication factors to verify themselves.
- **Recovery Time Objective (RTO)** means the longest acceptable length of time that a computer, system, network, or application can be down after a disaster happens.
- **Recovery Point Objective (RPO)** means the maximum acceptable amount of data loss after an unplanned data loss incident, expressed as an amount of time.
- **Encryption** means the process of converting information or data into a code which is only accessible with a defined digital key, to prevent unauthorized access.
- **Tokenisation** means a process by which sensitive information and data elements are replaced by dynamic tokens of no intrinsic value.

**§12 Safety standards (binding):**

- **12.1** **Encryption or tokenisation or masking** of transmission of data across **open and public networks** is required in line with best practice standards.
- **12.2** **Prior to the effecting of any payment transaction during payment initiation on a payment instrument, website, and mobile application, two-factor authentication must be required. This means two-factor authentication is required for every payment.**

**§11.13–11.15 Incident reporting (binding):**

- **11.13** All **successful cyberattack** incidents must be **reported to the Bank within 24 hours** for the preliminary notification of the cyber incident.
- **11.14** After that, the entity must conduct an **impact assessment** on the successful cyberattack and **report to the Bank within one (1) month** from the time the incident becomes known.
- **11.15** The reporting must at least indicate any **financial loss, data loss and availability loss**.

**§11.9–11.11 Resilience (binding):**

- Design and periodically test payment systems and processes to enable **safe resumption of critical operations within two (2) hours** of a disruption.
- Response, resumption, and recovery plans must support **Recovery Point Objective of at least 5 minutes**.
- Test response, resumption, and recovery plans **at least twice every year** for critical systems.

**§13 Risk indicators and tolerance levels:**

| Risk indicator | Tolerance level |
|----------------|-----------------|
| Uptime or availability of critical systems | 99.9% |
| Recovery time objective | Within two (2) hours |
| Recovery point objective of critical systems | 5 minutes |
| Test response, resumption, and recovery plans | Two successful tests in a year |

**Implementation:** Mobile enforces 2FA for every payment (TwoFAModal, verification_token). Backend must encrypt/tokenise data in transit; implement incident reporting to Bank (24h + 1-month impact report); design for RTO ≤ 2h, RPO ≤ 5min; run recovery tests twice per year.

---

### B.4 ETA 2019 – Electronic Transactions Act 4 of 2019 (relevant for implementation)

**§17 Legal recognition of data messages:** No statement, representation, expression of will, transaction or communication is without legal effect, validity or enforceability **solely** on the ground that it is in the form of a data message.

**§24 Retention of electronic records (binding):** Where a law requires that certain documents, records or information be retained, the requirement is met by **electronic record retention** if:

- (a) the electronic record is a data message;
- (b) the record is retained in the format in which it was generated, sent or received, or in a format which can be demonstrated to represent accurately the information generated, sent or received;
- (c) the record is retained in a form that enables the **identification of the origin and destination** of an electronic record or data message and **the date and time** when it was first generated, sent or received and the date and time it was first retained; and
- (d) it complies with any other prescribed requirement.

**§25 Admissibility and evidential weight of data messages and computer evidence:** Computer evidence is not inadmissible solely because it is computer evidence or not in its original form. Data messages made in the **ordinary course of business** (or certified copy/printout/extract) are **admissible** in civil, criminal, administrative or disciplinary proceedings if an **affidavit** is made by the person in control of the information system and the facts in the affidavit justify findings on (a) reliability of generation, storage or communication, (b) integrity of the data message, (c) identification of the originator where relevant.

**Implementation:** Backend and Fineract must retain transaction and consent records with **origin, destination, and timestamps**. Implement audit logging and ability to generate affidavits (e.g. §11.7.5 affidavitGenerator in PRD) for evidence in legal proceedings.

---

### B.5 NAMQR Code Specifications v5.0 (implementation)

**TLV structure:**

- Each data object is **Tag – Length – Value (TLV)**.
- **Tag:** two-digit numeric "00" to "99".
- **Length:** two-digit numeric "01" to "99" (number of characters in value).
- **Value:** minimum 1 character, maximum 99 characters per object.
- **Payload Format Indicator (tag 00)** is the **first** data object; value **"01"** for this NAMQR specification.
- **Tag 63 (CRC)** is **always the last** object. CRC is Cyclic Redundancy Check (e.g. CRC16/CCITT-FALSE) over the payload up to and including the length field of Tag 63.
- Payload length should **not exceed 512 alphanumeric characters** (reduce proportionally for multi-byte Unicode).

**Point of initiation method (tag 01):**

- **"11"** – payee presented **static** NAMQR
- **"12"** – payee presented **dynamic** NAMQR
- **"13"** – payer presented **static** NAMQR
- **"14"** – payer presented **dynamic** NAMQR

**Mandatory/conditional tags (typical payee-presented flow):**

- **00** – Payload format indicator (M)
- **01** – Point of initiation method (M)
- **26 or 29** – Globally unique identifier / payee identifier (e.g. IPP full form alias, or template 26/28)
- **52** – Merchant category code
- **58** – Country code
- **59** – Payee name
- **60** – Payee city
- **65** – **Token Vault Unique Identifier** (NREF) – mandatory for Token Vault flows
- **63** – CRC (M, last)
- **66** – Signed QR (optional) – digital signature; verify using ListVAE/ListKeys when present.

**Dynamic QR additional:** 53 (transaction currency), 54 (transaction amount), 62 (reference/short description), 82 (NAMQR expiry date & time).

**Token Vault flow (for implementation):**

1. **Generate:** Payee/Payer PSP sends NAMQR parameters to Token Vault → Token Vault stores and returns **Token Vault Unique Identifier** → PSP generates NAMQR with that identifier in **tag 65** (and other tags, **63** last).
2. **Validate:** Payer/Payee app scans NAMQR → app sends validation request to PSP with scanned parameters → PSP sends validation request to **Token Vault** → Token Vault validates parameters and returns success/failure → only on success does app proceed to 2FA and transaction.

**Implementation:** Mobile: parse TLV, validate CRC (Tag 63) before any API call; reject non-NAMQR before calling Token Vault; optionally verify Signed QR (Tag 66). Backend: implement `POST /api/v1/mobile/qr/generate` (return TLV payload with NREF in 65, CRC in 63) and `POST /api/v1/mobile/qr/validate` (call Token Vault, return payee/amount etc.). Fineract does not generate or validate NAMQR.

---

### B.6 Source documents

- **PSD-1, PSD-3, PSD-12:** `buffr-payment-companion/Buffr5/BuffrWallet/PSD_1_3_12.md` (Government Gazettes 8308, 7064, 7984).
- **ETA 2019:** `buffr-payment-companion/Buffr5/BuffrWallet/ETA2019.md`.
- **NAMQR v5.0:** `buffr-payment-companion/Buffr5/BuffrWallet/namqr.md` (Bank of Namibia NAMQR Code Standards Version 5.0, April/May 2025).

---

## 7. References

- **PRD:** `buffr-g2p/mobile/docs/PRD.md` — §14 (Compliance NAMQR & Open Banking), §17 (ISO 20022 & Open Banking API, **no mocks**), §9.4 (API shapes).
- **Fineract integration:** `FINERACT_BUFFR_INTEGRATION.md`, `FINERACT_MODULES_IMPLEMENTATION_STATUS.md`.
- **Open Banking & ISO 20022 (implementation):** `OPEN_BANKING_ISO20022.md` (this repo); **ketchup-portals** `docs/OPEN_BANKING_AND_ISO20022.md`, `src/lib/open-banking-client.ts`, `src/lib/iso20022.ts`.
- **Build:** `fineract-wallets/build.gradle` — modernizer block removed (module not in `fineractJavaProjects`). Use JDK 21 for full build.
- **Gap closure:** Fineract and mobile checklist items are closed (or deferred). Open Banking, ISO 20022, NAMQR, and flow orchestration (Fineract redeem/withdraw) are implemented in ketchup-portals; 503 when Fineract/Open Banking not configured.
