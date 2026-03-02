# Apache Fineract - Buffr Integration Guide

**Location**: `fineract/`  
**Purpose**: Integration guide for Apache Fineract core banking system with Buffr G2P Voucher Platform

---

## ⚠️ Deployment status

**Fineract is not yet deployed** at dev.ketchup.cc. Buffr and buffr-g2p are configured to use Fineract at `https://dev.ketchup.cc`; until Fineract is deployed there (or you run it locally), health checks and Fineract-dependent flows will fail.

- **Local development (deployed):** Fineract can run on your machine via **Docker Compose (PostgreSQL)** — see [Docker Setup](#docker-setup). After running `docker-compose -f docker-compose-postgresql.yml up -d` in the `fineract/` directory, point Buffr at `https://localhost:8443/fineract-provider/api/v1` (see [Environment Variables](#environment-variables-buffr--fineract)).
- **Deploy to dev.ketchup.cc:** Follow [Deploying Fineract (dev.ketchup.cc)](#deploying-fineract-devketchupcc) below.

---

## 📋 Table of Contents

1. [Overview](#overview)
2. [Fineract Structure](#fineract-structure)
3. [Configuration Files](#configuration-files)
4. [Database Setup](#database-setup)
5. [Authentication & API Access](#authentication--api-access)
6. [Integration Architecture](#integration-architecture)
7. [Buffr Service Integration](#buffr-service-integration)
8. [Environment Variables](#environment-variables)
9. [Docker Setup](#docker-setup)
10. [Deploying Fineract (dev.ketchup.cc)](#deploying-fineract-devketchupcc)
11. [API Endpoints Reference](#api-endpoints-reference)

---

## Connection & Configuration (Core Banking)

This section defines how to **connect and configure** Apache Fineract as the core banking system for Buffr. It aligns with official Apache Fineract documentation and the Buffr integration service.

### Official Documentation

| Resource | URL | Use |
|----------|-----|-----|
| **Fineract docs (current)** | https://fineract.apache.org/docs/current/ | Configuration, security, deployment |
| **Legacy API reference** | https://fineract.apache.org/docs/legacy/ | REST API reference |
| **Live API (Swagger)** | https://demo.fineract.dev/fineract-provider/api-docs (or `https://localhost:8443/fineract-provider/swagger-ui/index.html` when running locally) | Interactive API testing |
| **Getting Started** | https://cwiki.apache.org/confluence/display/FINERACT/Getting+Started+Docs | First-time setup |
| **REST API + Swagger** | https://cwiki.apache.org/confluence/display/FINERACT/REST+API+Live+Documentation+Using+Swagger | Request headers, auth |

### Required Request Headers (REST API)

All Buffr → Fineract API calls must send:

| Header | Value | Purpose |
|--------|--------|---------|
| `Authorization` | `Basic <base64(username:password)>` | HTTP Basic Auth (default) or OAuth2 Bearer |
| `Fineract-Platform-TenantId` | `default` (or configured tenant) | Multi-tenant identifier |
| `Content-Type` | `application/json` | Request/response format |

### Environment Variables (Buffr ↔ Fineract)

Configure in `buffr/.env` or `buffr/.env.local`. All `FINERACT_*` variables are used by `buffr/services/fineractService.ts`.

#### Minimum (single instance)

| Variable | Required | Example | Description |
|----------|----------|---------|-------------|
| `FINERACT_API_URL` | Yes | `https://localhost:8443/fineract-provider/api/v1` | Base URL of Fineract REST API (no trailing slash) |
| `FINERACT_USERNAME` | Yes | `mifos` | API username |
| `FINERACT_PASSWORD` | Yes | `password` | API password |
| `FINERACT_TENANT_ID` | Yes | `default` | Tenant identifier |

#### Optional (multi-instance, production)

| Variable | Required | Example | Description |
|----------|----------|---------|-------------|
| `FINERACT_WRITE_URL` | No | Same as `FINERACT_API_URL` | Write instance (POST/PUT/PATCH/DELETE) |
| `FINERACT_READ_URLS` | No | `https://read1.example.com/.../api/v1,https://read2...` | Comma-separated read instances (GET); round-robin + health check |
| `FINERACT_BATCH_URL` | No | Same as write | Batch/scheduled job instance |
| `FINERACT_WRITE_USERNAME` / `FINERACT_WRITE_PASSWORD` | No | — | Override credentials for write instance |
| `FINERACT_READ_USERNAME` / `FINERACT_READ_PASSWORD` | No | — | Override credentials for read instances |
| `FINERACT_TIMEOUT` | No | `30000` | Request timeout in ms (default 30000) |

#### Validation

- **Buffr:** Run `validateFineractEnvironment()` from `buffr/utils/fineractEnvValidation.ts` at startup or via an admin script.
- **Fineract server:** Use Java 21+, MariaDB 11.5.2+ or PostgreSQL 17+; run in UTC; see `fineract/README.md` and `fineract/QUICK_START_BUFFR.md`.

### Connection Verification

1. **Health check (Fineract server)**  
   `GET {FINERACT_API_URL}/../actuator/health` (or strip `/api/v1` and append `/actuator/health`). Expect `{"status":"UP"}`.

2. **Authentication test**  
   `GET {FINERACT_API_URL}/offices` with `Authorization: Basic <base64(mifos:password)>` and `Fineract-Platform-TenantId: default`. Expect 200 and JSON array (e.g. offices).

3. **Buffr integration test**  
   Call Buffr API `POST /api/fineract/clients` (or equivalent) with a test payload; confirm 201 and client created in Fineract.

### Quick Start (Fineract server)

```bash
cd fineract
chmod +x setup-fineract-buffr.sh
./setup-fineract-buffr.sh
```

Or with Docker Compose (PostgreSQL):

```bash
cd fineract
docker-compose -f docker-compose-postgresql.yml up -d
```

Then set in Buffr:

- `FINERACT_API_URL=https://localhost:8443/fineract-provider/api/v1`
- `FINERACT_USERNAME=mifos`
- `FINERACT_PASSWORD=password`
- `FINERACT_TENANT_ID=default`

**Note:** For HTTPS with self-signed cert (e.g. localhost), the Buffr service uses `fetch`; in Node.js ensure NODE_TLS_REJECT_UNAUTHORIZED is set only for local dev if you need to accept self-signed certs.

---

## Overview

Apache Fineract is a **core banking platform** that provides:
- Client (beneficiary) management
- Account management (Savings, Current, Loan accounts)
- Transaction processing
- Trust account management
- Multi-tenant architecture

### Dual Database Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    BUFFR APPLICATION                         │
├─────────────────────────────────────────────────────────────┤
│                                                              │
│  ┌──────────────────────┐      ┌──────────────────────┐    │
│  │  Neon PostgreSQL     │      │  Fineract Database  │    │
│  │  (Application Data)  │      │  (Core Banking)      │    │
│  ├──────────────────────┤      ├──────────────────────┤    │
│  │ • users              │      │ • m_clients          │    │
│  │ • vouchers           │      │ • m_savings_account  │    │
│  │ • wallets            │      │ • m_loan             │    │
│  │ • transactions       │      │ • m_transaction      │    │
│  │ • analytics          │      │ • trust_account      │    │
│  └──────────────────────┘      └──────────────────────┘    │
│           │                              │                    │
│           └──────────┬───────────────────┘                   │
│                      │                                         │
│           ┌──────────▼──────────┐                            │
│           │  FineractService    │                            │
│           │  (Sync Layer)       │                            │
│           └─────────────────────┘                            │
└─────────────────────────────────────────────────────────────┘
```

---

## Fineract Structure

### Key Directories

```
fineract/
├── fineract-provider/          # Main API server (Spring Boot)
│   ├── src/main/resources/
│   │   └── application.properties  # Main configuration
│   └── build/libs/
│       └── fineract-provider.jar    # Executable JAR
│
├── fineract-client/             # Client management module
├── fineract-savings/            # Savings account module
├── fineract-loan/               # Loan management module
├── fineract-accounting/         # Accounting module
│
├── config/docker/               # Docker configuration
│   ├── env/
│   │   ├── fineract.env
│   │   ├── fineract-common.env
│   │   ├── fineract-postgresql.env
│   │   └── postgresql.env
│   └── compose/
│       ├── fineract.yml
│       └── postgresql.yml
│
├── docker-compose-postgresql.yml  # Docker Compose for PostgreSQL
├── docker-compose-development.yml # Development setup
│
├── fineract-db/                 # Database scripts
│   └── mifospltaform-tenants-first-time-install.sql
│
└── setup-fineract-buffr.sh      # Buffr setup script
```

### Module Breakdown

| Module | Purpose | Key Features |
|--------|---------|--------------|
| **fineract-provider** | Main API server | REST API, authentication, tenant management |
| **fineract-client** | Client management | Create/update clients, KYC data |
| **fineract-savings** | Savings accounts | Account creation, deposits, withdrawals |
| **fineract-loan** | Loan management | Loan products, disbursements, repayments |
| **fineract-accounting** | Accounting | Journal entries, GL accounts |
| **fineract-core** | Core functionality | Shared services, utilities |

---

## Configuration Files

### 1. Main Application Properties

**Location**: `fineract-provider/src/main/resources/application.properties`

**Key Settings**:
```properties
# Security
fineract.security.basicauth.enabled=true
fineract.security.oauth2.enabled=false
fineract.security.2fa.enabled=false

# Tenant Configuration
fineract.tenant.identifier=default
fineract.tenant.name=fineract_default
fineract.tenant.host=localhost
fineract.tenant.port=3306
fineract.tenant.username=root
fineract.tenant.password=mysql
fineract.tenant.master-password=fineract

# Database Connection Pool
fineract.hikari.minimum-idle=3
fineract.hikari.maximum-pool-size=10
```

### 2. Docker Environment Files

**Location**: `config/docker/env/`

#### `fineract-postgresql.env`
```bash
FINERACT_HIKARI_DRIVER_SOURCE_CLASS_NAME=org.postgresql.Driver
FINERACT_HIKARI_JDBC_URL=jdbc:postgresql://db:5432/fineract_tenants
FINERACT_HIKARI_USERNAME=postgres
FINERACT_HIKARI_PASSWORD=skdcnwauicn2ucnaecasdsajdnizucawencascdca
```

#### `fineract-common.env`
```bash
FINERACT_DEFAULT_TENANTDB_IDENTIFIER=default
FINERACT_DEFAULT_TENANTDB_NAME=fineract_default
FINERACT_DEFAULT_TENANTDB_HOSTNAME=db
FINERACT_DEFAULT_MASTER_PASSWORD=fineract
```

#### `postgresql.env`
```bash
POSTGRES_USER=root
POSTGRES_PASSWORD=skdcnwauicn2ucnaecasdsajdnizucawencascdca
FINERACT_TENANTS_DB_NAME=fineract_tenants
FINERACT_TENANT_DEFAULT_DB_NAME=fineract_default
```

---

## Database Setup

### Fineract Database Structure

Fineract uses a **multi-tenant architecture**:

1. **Tenants Database** (`fineract_tenants`):
   - Stores tenant metadata
   - Manages tenant configuration
   - One database for all tenants

2. **Tenant Databases** (`fineract_default`, etc.):
   - One database per tenant
   - Stores all client, account, transaction data
   - Isolated data per tenant

### Database Creation

```bash
# Create tenants database
./gradlew createDB -PdbName=fineract_tenants

# Create default tenant database
./gradlew createDB -PdbName=fineract_default
```

### Key Tables (in tenant database)

| Table | Purpose |
|-------|---------|
| `m_client` | Client (beneficiary) records |
| `m_savings_account` | Savings accounts |
| `m_loan` | Loan accounts |
| `m_transaction` | All transactions |
| `m_gl_account` | Chart of accounts |
| `m_office` | Organization structure |

---

## Authentication & API Access

### Default Credentials

```
Username: mifos
Password: password
Tenant: default
```

### Authentication Methods

#### 1. Basic Authentication (Default)

```http
GET /fineract-provider/api/v1/clients
Authorization: Basic bWlmb3M6cGFzc3dvcmQ=
X-Fineract-Platform-TenantId: default
```

**Note**: `bWlmb3M6cGFzc3dvcmQ=` is base64 of `mifos:password`

#### 2. OAuth2 (Optional)

Configured in `application.properties`:
```properties
fineract.security.oauth2.enabled=true
fineract.security.oauth2.client.registrations.frontend-client.client-id=frontend-client
```

### API Base URL

```
Development: https://localhost:8443/fineract-provider/api/v1
Production: https://api.fineract.yourdomain.com/fineract-provider/api/v1
```

### Required Headers

```http
Authorization: Basic <base64(username:password)>
X-Fineract-Platform-TenantId: default
Content-Type: application/json
```

---

## Integration Architecture

### Buffr ↔ Fineract Integration Flow

```
┌─────────────────────────────────────────────────────────────┐
│                    BUFFR APPLICATION                         │
│                                                              │
│  1. User creates account in Buffr                           │
│     ↓                                                        │
│  2. FineractService.createClient()                          │
│     ↓                                                        │
│  3. Client created in Fineract                              │
│     ↓                                                        │
│  4. FineractService.createAccount()                        │
│     ↓                                                        │
│  5. Savings account created in Fineract                     │
│     ↓                                                        │
│  6. Sync status logged in fineract_sync_logs                │
└─────────────────────────────────────────────────────────────┘
```

### Transaction Sync Flow

```
┌─────────────────────────────────────────────────────────────┐
│  Voucher Redemption Transaction                             │
│                                                              │
│  1. User redeems voucher                                    │
│     ↓                                                        │
│  2. Transaction created in Buffr DB                         │
│     ↓                                                        │
│  3. FineractService.syncTransaction()                      │
│     ↓                                                        │
│  4. Transaction created in Fineract                         │
│     ↓                                                        │
│  5. Balance updated in both systems                         │
│     ↓                                                        │
│  6. Reconciliation check (optional)                        │
└─────────────────────────────────────────────────────────────┘
```

---

## Buffr Service Integration

### Current Implementation

**File**: `buffr/services/fineractService.ts`

**Key Methods**:
- `createClient()` - Create beneficiary in Fineract
- `getClientByExternalId()` - Get client by Buffr user ID
- `createAccount()` - Create savings/current account
- `getAccountBalance()` - Get account balance
- `createTransaction()` - Create transaction
- `syncTransaction()` - Sync transaction with logging
- `reconcileTrustAccount()` - Reconcile trust account

### API Endpoints Created

1. **`/api/fineract/clients`** (GET, POST)
   - Get or create clients in Fineract

2. **`/api/fineract/accounts`** (GET, POST)
   - Get or create accounts in Fineract

3. **`/api/fineract/transactions`** (POST)
   - Sync transactions to Fineract

4. **`/api/fineract/reconciliation`** (POST)
   - Reconcile trust account

---

## Environment Variables

### Required for Buffr Integration

Add to `buffr/.env.local`:

```bash
# Fineract API Configuration
FINERACT_API_URL=https://localhost:8443/fineract-provider/api/v1
FINERACT_API_KEY=  # For OAuth2 (if enabled)
FINERACT_TENANT_ID=default
FINERACT_USERNAME=mifos
FINERACT_PASSWORD=password

# Fineract Database (for direct queries if needed)
FINERACT_DB_HOST=localhost
FINERACT_DB_PORT=5432
FINERACT_DB_NAME=fineract_default
FINERACT_DB_USER=postgres
FINERACT_DB_PASSWORD=skdcnwauicn2ucnaecasdsajdnizucawencascdca
```

### Docker Environment Variables

**Location**: `fineract/config/docker/env/fineract-postgresql.env`

```bash
# Update these for production
FINERACT_HIKARI_PASSWORD=<secure-password>
FINERACT_DEFAULT_TENANTDB_PWD=<secure-password>
POSTGRES_PASSWORD=<secure-password>
```

---

## Docker Setup

### Quick Start (Using Setup Script)

```bash
cd fineract
chmod +x setup-fineract-buffr.sh
./setup-fineract-buffr.sh
```

### Manual Docker Setup

#### 1. Start PostgreSQL Database

```bash
cd fineract
docker-compose -f docker-compose-postgresql.yml up -d
```

#### 2. Create Databases

```bash
./gradlew createDB -PdbName=fineract_tenants
./gradlew createDB -PdbName=fineract_default
```

#### 3. Build Fineract

```bash
./gradlew :fineract-provider:bootJar
```

#### 4. Run Fineract

```bash
java -jar fineract-provider/build/libs/fineract-provider.jar
```

### Docker Compose (Full Stack)

```bash
docker-compose -f docker-compose-postgresql.yml up -d
```

**Services**:
- PostgreSQL: `localhost:5432`
- Fineract API: `https://localhost:8443`

---

## Deploying Fineract (dev.ketchup.cc)

Use this when **Fineract is not yet deployed** and you need to run it on a server (e.g. dev.ketchup.cc) so Buffr and buffr-g2p can use `FINERACT_BASE_URL=https://dev.ketchup.cc`.

### Prerequisites

- **Server:** dev.ketchup.cc (or your host) with Docker and Docker Compose.
- **Java:** 21+ (only if building from source on the server; otherwise use Docker image).
- **Database:** PostgreSQL 17+ or MariaDB 11.5.2+ (run in UTC).
- **Reverse proxy:** Nginx, Caddy, or IIS to expose Fineract over HTTPS at e.g. `https://dev.ketchup.cc/fineract-provider`.

### Option A: Docker on the server (recommended)

**1. Database (choose one)**

**PostgreSQL:**
```bash
docker run --name fineract-postgres -d -p 5432:5432 \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=<secure-password> \
  -e POSTGRES_DB=fineract_tenants \
  postgres:17
# Create tenant DB: docker exec -it fineract-postgres psql -U postgres -c "CREATE DATABASE fineract_default;"
```

**MariaDB 11.5.2+ (per Fineract docs):**
```bash
docker run --name fineract-mariadb -d -p 3306:3306 \
  -e MARIADB_ROOT_PASSWORD=<secure-password> \
  -e MARIADB_DATABASE=fineract_tenants \
  mariadb:11.5.2
# Create fineract_default and run Fineract bootstrap/migrations as per official docs.
```

**2. Fineract container**

From the **fineract** repo on the server (or use [Apache Fineract Docker image](https://hub.docker.com/r/apache/fineract)):

```bash
# Example: PostgreSQL; adjust host (e.g. host.docker.internal or DB hostname) and password
docker run -d -p 8443:8443 \
  -e FINERACT_HIKARI_DRIVER_SOURCE_CLASS_NAME=org.postgresql.Driver \
  -e FINERACT_HIKARI_JDBC_URL=jdbc:postgresql://<DB_HOST>:5432/fineract_tenants \
  -e FINERACT_HIKARI_USERNAME=postgres \
  -e FINERACT_HIKARI_PASSWORD=<secure-password> \
  -e FINERACT_DEFAULT_TENANTDB_IDENTIFIER=default \
  -e FINERACT_DEFAULT_TENANTDB_NAME=fineract_default \
  apache/fineract:latest
```

Or use the repo’s Compose file:

```bash
cd fineract
# Edit config/docker/env/fineract-postgresql.env and postgresql.env with your DB host/password
docker-compose -f docker-compose-postgresql.yml up -d
```

**3. Reverse proxy (Nginx/Caddy) on dev.ketchup.cc**

- Host: `dev.ketchup.cc` (or subdomain e.g. `fineract.dev.ketchup.cc`).
- Proxy path: `/fineract-provider` → `http://localhost:8443/fineract-provider` (or container host/port).
- TLS: use Let’s Encrypt or your certificate so Buffr can use `https://dev.ketchup.cc` with `FINERACT_USE_HTTPS=true`.

**4. Verify**

- Health: `https://dev.ketchup.cc/fineract-provider/actuator/health` → `{"status":"UP"}`.
- API:  
  `curl -u "mifos:password" -H "Fineract-Platform-TenantId: default" "https://dev.ketchup.cc/fineract-provider/api/v1/offices"`  
  → 200 and JSON.

Then in **buffr-g2p** run: `cd backend && npm run fineract:check`.

### Option B: Docker Compose from this repo on the server

1. Clone/copy the `fineract` repo to dev.ketchup.cc.
2. Configure `config/docker/env/fineract-postgresql.env` and `postgresql.env` (or MariaDB equivalents) with production DB credentials.
3. Run: `docker-compose -f docker-compose-postgresql.yml up -d`.
4. Configure the reverse proxy so `https://dev.ketchup.cc/fineract-provider` points to the Fineract container (port 8443).
5. Verify as in Option A step 4.

### Default credentials (fresh install)

- **Tenant:** `default`
- **Username:** `mifos`
- **Password:** `password`
- **API base:** `https://dev.ketchup.cc/fineract-provider/api/v1`

Change these in production; update `FINERACT_USERNAME`, `FINERACT_PASSWORD`, and optionally `FINERACT_TENANT_ID` in Buffr/buffr-g2p `.env` after creating a dedicated API user or tenant in Fineract.

### References

- [Apache Fineract docs (current)](https://fineract.apache.org/docs/current/)
- [Fineract Academy – Docker setup](https://fineract-academy.com/how-to-setup-fineract-with-docker/)
- [Docker image](https://hub.docker.com/r/apache/fineract)
- buffr-g2p: `buffr-g2p/backend/FINERACT.md`

---

## API Endpoints Reference

### Fineract REST API

#### Base URL
```
https://localhost:8443/fineract-provider/api/v1
```

#### Authentication
```http
Authorization: Basic <base64(username:password)>
X-Fineract-Platform-TenantId: default
```

### Key Endpoints

#### 1. Clients

**Create Client**
```http
POST /clients
Content-Type: application/json

{
  "firstname": "John",
  "lastname": "Doe",
  "mobileNo": "+264811234567",
  "dateOfBirth": "1990-01-01",
  "externalId": "buffr_user_123"
}
```

**Get Client by External ID**
```http
GET /clients?externalId=buffr_user_123
```

#### 2. Savings Accounts

**Create Savings Account**
```http
POST /clients/{clientId}/savingsaccounts
Content-Type: application/json

{
  "productId": 1,
  "submittedDate": "2026-01-23"
}
```

**Get Account Balance**
```http
GET /savingsaccounts/{accountId}
```

#### 3. Transactions

**Create Deposit**
```http
POST /savingsaccounts/{accountId}/transactions
Content-Type: application/json

{
  "transactionDate": "2026-01-23",
  "transactionType": "Deposit",
  "amount": 1000.00,
  "paymentTypeId": 1,
  "note": "Voucher redemption"
}
```

**Create Withdrawal**
```http
POST /savingsaccounts/{accountId}/transactions
Content-Type: application/json

{
  "transactionDate": "2026-01-23",
  "transactionType": "Withdrawal",
  "amount": 500.00,
  "paymentTypeId": 1,
  "note": "Cash-out"
}
```

### Buffr API Endpoints

#### 1. Create Client in Fineract
```http
POST /api/fineract/clients
Authorization: Bearer <buffr-token>

{
  "firstname": "John",
  "lastname": "Doe",
  "mobileNo": "+264811234567",
  "dateOfBirth": "1990-01-01",
  "externalId": "buffr_user_123"
}
```

#### 2. Create Account
```http
POST /api/fineract/accounts
Authorization: Bearer <buffr-token>

{
  "userId": "buffr_user_123",
  "accountType": "SAVINGS"
}
```

#### 3. Sync Transaction
```http
POST /api/fineract/transactions
Authorization: Bearer <buffr-token>

{
  "transactionId": "txn_123",
  "userId": "buffr_user_123",
  "transactionType": "CREDIT",
  "amount": 1000.00,
  "currency": "NAD",
  "reference": "voucher_redemption_123",
  "description": "Voucher redemption"
}
```

#### 4. Reconcile Trust Account
```http
POST /api/fineract/reconciliation
Authorization: Bearer <buffr-admin-token>

{
  "trustAccountId": 1
}
```

---

## Trust Account Reconciliation

### Purpose

Reconcile the trust account balance between:
- **Fineract**: Core banking system (source of truth)
- **Buffr Application**: Application database

### Process

1. Get balance from Fineract
2. Get balance from Buffr application
3. Compare balances
4. Log discrepancies
5. Alert if difference > threshold

### Implementation

**File**: `buffr/app/api/fineract/reconciliation/route.ts`

**Compliance**: PSD-3 (Trust account reconciliation)

---

## Security Considerations

### 1. Authentication

- **Basic Auth**: Default (username/password)
- **OAuth2**: Optional (configure in `application.properties`)
- **2FA**: Can be enabled (`fineract.security.2fa.enabled=true`)

### 2. SSL/TLS

- Fineract runs on HTTPS by default (`https://localhost:8443`)
- Self-signed certificate in development
- Use proper SSL certificate in production

### 3. API Keys

- Store `FINERACT_API_KEY` in environment variables
- Never commit credentials to version control
- Use secure password management

### 4. Database Security

- Use strong passwords for database
- Enable SSL for database connections
- Restrict database access to application servers only

---

## Troubleshooting

### Common Issues

#### 1. Connection Refused

**Error**: `Connection refused to localhost:8443`

**Solution**:
- Check if Fineract is running: `docker ps`
- Check logs: `docker logs fineract`
- Verify port 8443 is not in use

#### 2. Authentication Failed

**Error**: `401 Unauthorized`

**Solution**:
- Verify username/password: `mifos:password`
- Check tenant ID: `default`
- Verify base64 encoding of credentials

#### 3. Database Connection Error

**Error**: `Cannot connect to database`

**Solution**:
- Check PostgreSQL is running: `docker ps`
- Verify database credentials in `config/docker/env/postgresql.env`
- Check database exists: `./gradlew createDB -PdbName=fineract_tenants`

#### 4. Tenant Not Found

**Error**: `Tenant not found`

**Solution**:
- Create default tenant database: `./gradlew createDB -PdbName=fineract_default`
- Verify tenant configuration in `fineract-common.env`

---

## Next Steps

1. **Configure Environment Variables**
   - Update `buffr/.env.local` with Fineract credentials
   - Update `fineract/config/docker/env/*.env` for production

2. **Start Fineract**
   - Run `./setup-fineract-buffr.sh` or use Docker Compose

3. **Test Integration**
   - Create a test client via `/api/fineract/clients`
   - Create a test account via `/api/fineract/accounts`
   - Sync a test transaction via `/api/fineract/transactions`

4. **Production Deployment**
   - Use proper SSL certificates
   - Configure strong passwords
   - Set up monitoring and logging
   - Configure backup strategy

---

## Additional Resources

- **Fineract Documentation**: https://fineract.apache.org/docs/current/
- **Fineract API Swagger**: `https://localhost:8443/fineract-provider/swagger-ui/index.html`
- **Fineract Community**: https://fineract.apache.org/#contribute
- **Buffr Integration Service**: `buffr/services/fineractService.ts`
- **Buffr API Endpoints**: `buffr/app/api/fineract/`

---

**Last Updated**: 2026-01-23  
**Maintained By**: Buffr Development Team
