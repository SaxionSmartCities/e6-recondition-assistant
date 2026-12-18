# Docker Deployment Guide for Reconditioning Assistant

This guide explains how to build, run, configure, and troubleshoot the Reconditioning Assistant application stack using Docker and Docker Compose.

---

## 1. Overview and Architecture

The Reconditioning Assistant container stack orchestrates all necessary components on an internal bridge network (`ra-network`):

```text
Browser Client
     │ (HTTP :80)
     ▼
┌────────────────────────────────────────────────────────┐
│                      ra-frontend                       │
│  Nginx Reverse Proxy & React SPA Static Web Server     │
│  - Routes / to React SPA (index.html fallback)         │
│  - Reverse-proxies /ra/api/ and /api/ to backend:8080  │
│  - Reverse-proxies /public/files/ to backend:8080      │
└───────────────────────┬────────────────────────────────┘
                        │ internal HTTP :8080
                        ▼
┌────────────────────────────────────────────────────────┐
│                      ra-backend                        │
│  WildFly 40 (Java 21) Jakarta EE Application Server    │
│  - JTA DataSource: java:jboss/datasources/RA           │
│  - Automatically runs Flyway migrations on startup     │
│  - Photo storage mounted to persistent volume ra-files │
└───────────────────────┬────────────────────────────────┘
                        │ JDBC :5432
                        ▼
┌────────────────────────────────────────────────────────┐
│                        ra-db                           │
│  PostgreSQL 17 Database                                │
│  - Data mounted to persistent volume pgdata            │
└────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────┐
│                 ra-keycloak (Optional)                 │
│  Keycloak 26 Local Identity Provider (:8180)           │
│  - Enabled with profile: keycloak                      │
└────────────────────────────────────────────────────────┘
```

---

## 2. Prerequisites

- **Docker Engine**: Version 24.0 or newer.
- **Docker Compose**: Version v2.20 or newer (`docker compose` CLI plugin).
- Host machine with at least 4 GB of RAM available for Docker containers.

---

## 3. Quick Start

### 3.1 Configure Environment Variables (Optional)

Copy the example environment configuration:

```bash
cp .env.example .env
```

Review `.env` to adjust ports or credentials if needed. Default values allow the stack to run immediately without editing.

### 3.2 Build and Start the Application Stack

Run the following command from the project root:

```bash
docker compose up --build -d
```

This performs multi-stage builds for both backend (`ra-backend`) and frontend (`ra-frontend`) without requiring host Java, Gradle, or Node.js installations:
1. `ra-db` starts PostgreSQL 17 and runs `pg_isready` health checks.
2. `ra-backend` waits for `ra-db` to become healthy, establishes JTA datasource `java:jboss/datasources/RA`, runs Flyway database migrations (`V000` through `V003`), and deploys `ra.war`.
3. `ra-frontend` starts Nginx, serves the bundled React SPA, and proxies API calls to WildFly.

### 3.3 Access the Application

- **Web UI**: [http://localhost/](http://localhost/)
- **REST API**: [http://localhost/ra/api/v1/device-families](http://localhost/ra/api/v1/device-families) (or [http://localhost/api/v1/device-families](http://localhost/api/v1/device-families))
- **OpenAPI Documentation**: [http://localhost/api-docs/](http://localhost/api-docs/) (or [http://localhost/ra/api-docs/](http://localhost/ra/api-docs/))
- **Direct Backend (WildFly)**: [http://localhost:8080/ra/](http://localhost:8080/ra/)
- **PostgreSQL Database**: Port `5432` (`ra` / `ra-secret-password`)

---

## 4. Running with Local Keycloak (Offline Development)

To spin up a self-contained local identity provider for offline development or testing without cloud IdP access, enable the `keycloak` profile:

```bash
docker compose --profile keycloak up --build -d
```

- **Keycloak Admin Console**: [http://localhost:8180/](http://localhost:8180/)
- **Default Credentials**: `admin` / `admin` (configurable via `KEYCLOAK_ADMIN` and `KEYCLOAK_ADMIN_PASSWORD`).

---

## 5. Configuration Reference

All settings can be placed in a `.env` file in the project root:

| Variable | Default | Description |
|---|---|---|
| `POSTGRES_USER` | `ra` | PostgreSQL database username |
| `POSTGRES_PASSWORD` | `ra-secret-password` | PostgreSQL database password |
| `POSTGRES_DB` | `ra` | Database name |
| `POSTGRES_PORT` | `5432` | Exposed PostgreSQL port on host |
| `BACKEND_PORT` | `8080` | Exposed WildFly HTTP port on host |
| `FRONTEND_PORT` | `80` | Exposed Nginx reverse proxy HTTP port on host |
| `RA_FILE_STORAGE_ROOT` | `/data/ra/files` | Container directory for media and evidence files |
| `RA_FILES_URL` | `/public/files/` | Public URL prefix for uploaded files |
| `RA_SECURITY_ADMINS` | `admin@example.test` | Comma-separated list of administrative identities |
| `RA_SECURITY_HUMAN_AUDIENCE` | `account` | Required JWT audience claim (`aud`) for human users |
| `MP_JWT_VERIFY_ISSUER` | `https://idm.data-ai-lab.nl/realms/recaf` | Expected OIDC JWT issuer |
| `MP_JWT_VERIFY_PUBLICKEY_LOCATION` | `https://idm.data-ai-lab.nl/realms/recaf/protocol/openid-connect/certs` | JWKS endpoint URL for token verification |
| `RA_PREVIEW_SIGNING_KEY` | *(empty)* | Optional Base64-encoded secret (32+ bytes) for workflow preview tokens |
| `VITE_BACKEND_API_URL` | *(empty)* | Base URL for API requests (empty uses unified relative origin) |
| `VITE_KEYCLOAK_URL` | `https://idm.data-ai-lab.nl` | Keycloak server URL used by web frontend |
| `VITE_KEYCLOAK_REALM` | `recaf` | Keycloak realm name |
| `VITE_KEYCLOAK_CLIENT_ID` | `reconditioner-app` | Keycloak client ID for frontend SPA |
| `KEYCLOAK_ADMIN` | `admin` | Admin username for local Keycloak container |
| `KEYCLOAK_ADMIN_PASSWORD` | `admin` | Admin password for local Keycloak container |
| `KEYCLOAK_PORT` | `8180` | Exposed port for local Keycloak container |

---

## 6. Data Persistence and Backup

Persistent data is stored in named Docker volumes:
- `reconditioningassistant_pgdata`: Contains PostgreSQL database tables, migrations, and user records.
- `reconditioningassistant_ra-files`: Contains uploaded reconditioning photos and evidence files.

### 6.1 Routine Restart (Data Preserved)

Stopping and starting containers preserves database state:

```bash
docker compose down
docker compose up -d
```

### 6.2 Database Backup

Create a SQL dump of the running database:

```bash
docker compose exec -T db pg_dump -U ra -d ra > backup.sql
```

Restore from a backup:

```bash
docker compose exec -T db psql -U ra -d ra < backup.sql
```

### 6.3 Complete Teardown (Reset Everything)

To completely reset the database and delete all stored media assets:

```bash
docker compose down -v
```

---

## 7. Operational Troubleshooting

### 7.1 View Container Logs

```bash
# Stream logs from all services
docker compose logs -f

# Check backend WildFly logs
docker compose logs -f backend

# Check database logs
docker compose logs -f db

# Check Nginx frontend logs
docker compose logs -f frontend
```

### 7.2 Verify Flyway Database Migrations

When `ra-backend` starts, it validates and applies migrations automatically. To inspect applied migrations directly in PostgreSQL:

```bash
docker compose exec db psql -U ra -d ra -c "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

Expected output:
```text
 installed_rank | version |             description              | success 
----------------+---------+--------------------------------------+---------
              1 | 000     | baseline                             | t
              2 | 001     | seed risk characteristics            | t
              3 | 002     | seed devices                         | t
              4 | 003     | seed family risk characteristics     | t
              5 | 004     | seed org version vacuum cleaners     | t
```

### 7.3 Inspect WildFly Datasource and Deployment Status

Execute JBoss CLI commands inside the backend container:

```bash
# Check WildFly deployment status
docker compose exec backend /opt/jboss/wildfly/bin/jboss-cli.sh --connect --command="/deployment=ra.war:read-attribute(name=status)"

# Check JTA datasource state
docker compose exec backend /opt/jboss/wildfly/bin/jboss-cli.sh --connect --command="/subsystem=datasources/data-source=RA:read-resource"
```

### 7.4 Test Reverse Proxy Endpoints

Verify that Nginx is routing requests properly:

```bash
# Verify SPA HTML serving
curl -I http://localhost/

# Verify SPA client-side route fallback
curl -I http://localhost/jobs

# Verify backend API proxying
curl -s http://localhost/api/v1/device-families | grep -q "deviceFamilyId" && echo "API Proxy OK"
```
