# Fineract Quick Start Guide for Buffr

**Quick setup guide to get Fineract running for Buffr integration**

---

## 🚀 Quick Start (5 Minutes)

### Option 1: Using Setup Script (Recommended)

```bash
cd fineract
chmod +x setup-fineract-buffr.sh
./setup-fineract-buffr.sh
```

This script will:
1. ✅ Start MariaDB/PostgreSQL database
2. ✅ Create required databases
3. ✅ Build Fineract
4. ✅ Start Fineract with Docker Compose
5. ✅ Wait for Fineract to be ready

### Option 2: Docker Compose (PostgreSQL)

```bash
cd fineract

# Start PostgreSQL and Fineract
docker-compose -f docker-compose-postgresql.yml up -d

# Wait for services to start (30-60 seconds)
# Check logs
docker-compose -f docker-compose-postgresql.yml logs -f fineract
```

### Option 3: Development Mode (Full Stack)

```bash
cd fineract

# Start with observability (Loki, Prometheus, Grafana)
docker-compose -f docker-compose-development.yml up -d
```

---

## ✅ Verify Installation

### 1. Check Health

```bash
curl -k https://localhost:8443/fineract-provider/actuator/health
```

**Expected Response**:
```json
{
  "status": "UP"
}
```

### 2. Test API Authentication

```bash
# Create base64 auth header
AUTH=$(echo -n "mifos:password" | base64)

# Test API call
curl -k -X GET \
  https://localhost:8443/fineract-provider/api/v1/clients \
  -H "Authorization: Basic $AUTH" \
  -H "Fineract-Platform-TenantId: default"
```

**Expected Response**: `[]` (empty array if no clients exist)

### 3. Access Swagger UI

Open in browser:
```
https://localhost:8443/fineract-provider/swagger-ui/index.html
```

**Note**: Accept the self-signed SSL certificate warning

---

## 🔧 Configuration

### Environment Variables

**File**: `buffr/.env.local`

```bash
# Fineract API Configuration
FINERACT_API_URL=https://localhost:8443/fineract-provider/api/v1
FINERACT_USERNAME=mifos
FINERACT_PASSWORD=password
FINERACT_TENANT_ID=default
```

### Database Configuration

**File**: `fineract/config/docker/env/fineract-postgresql.env`

```bash
FINERACT_HIKARI_JDBC_URL=jdbc:postgresql://db:5432/fineract_tenants
FINERACT_HIKARI_USERNAME=postgres
FINERACT_HIKARI_PASSWORD=skdcnwauicn2ucnaecasdsajdnizucawencascdca
```

---

## 📋 Default Credentials

| Service | Username | Password | Notes |
|---------|----------|----------|-------|
| **Fineract API** | `mifos` | `password` | Basic Auth |
| **PostgreSQL** | `postgres` | `skdcnwauicn2ucnaecasdsajdnizucawencascdca` | Database user |
| **Tenant ID** | `default` | - | Required header |

**⚠️ IMPORTANT**: Change these passwords in production!

---

## 🔗 Integration with Buffr

### 1. Update Buffr Environment

Add to `buffr/.env.local`:

```bash
FINERACT_API_URL=https://localhost:8443/fineract-provider/api/v1
FINERACT_USERNAME=mifos
FINERACT_PASSWORD=password
FINERACT_TENANT_ID=default
```

### 2. Test Buffr Integration

```bash
# Create a test client
curl -X POST http://localhost:3000/api/fineract/clients \
  -H "Authorization: Bearer <buffr-token>" \
  -H "Content-Type: application/json" \
  -d '{
    "firstname": "Test",
    "lastname": "User",
    "mobileNo": "+264811234567",
    "externalId": "buffr-user-001"
  }'
```

### 3. Buffr Service Location

Buffr's Fineract integration service is located at:
```
buffr/services/fineractService.ts
```

This service handles all communication with Fineract API:
- Client creation and management
- Account operations
- Transaction handling
- Balance inquiries

---

## 🐳 Docker Compose Options

| File | Description | Use Case |
|------|-------------|----------|
| `docker-compose.yml` | Basic Fineract + MariaDB | Quick local dev |
| `docker-compose-postgresql.yml` | Fineract + PostgreSQL | Production-like |
| `docker-compose-development.yml` | Full stack with observability | Debugging & monitoring |

---

## 📚 Additional Resources

- **Fineract API Docs**: https://demo.fineract.dev/fineract-provider/api-docs
- **Community App**: http://localhost:9090
- **Swagger UI**: https://localhost:8443/fineract-provider/swagger-ui/

---

**Last Updated**: 2026-01-23
**Fineract Version**: 1.9.0
