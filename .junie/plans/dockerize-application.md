---
sessionId: session-261217-154042-g9yp
---

# Requirements

### Overview and Goals
The Reconditioning Assistant is currently run locally via Gradle tasks, local Node.js processes, and dedicated WildFly/PostgreSQL installations. The goal of this change is to containerize the entire application stack into portable, production-ready Docker containers orchestrated with Docker Compose. This allows developers and operators to build and run the backend (Jakarta EE / WildFly 40), database (PostgreSQL 17), frontend (React SPA / Nginx), and optional authentication provider (Keycloak) with a single command without installing JDK, Gradle, Node, or PostgreSQL on the host machine.

### Scope
- In Scope:
  - Multi-stage `Dockerfile` for `app-server` (WildFly 40, Java 21, PostgreSQL JDBC driver, JTA datasource configuration, Flyway migration execution, file storage volume).
  - Multi-stage `Dockerfile` for `app-frontend` (Node 22/24 build stage, Nginx alpine runtime stage).
  - Nginx configuration providing SPA client routing and unified reverse proxying for backend API (`/ra/api/`) and media storage (`/public/files/`).
  - Top-level `docker-compose.yml` orchestrating PostgreSQL 17, WildFly backend, and Nginx frontend on an internal network with persistent data volumes.
  - Compose service profile for an optional local Keycloak 26 container with default realm/client settings for offline development.
  - Environment variable template (`.env.example`) and `.dockerignore` files for clean, reproducible builds.
  - Comprehensive documentation (`DOCKER.md`) detailing build, run, teardown, and troubleshooting steps.
- Out of Scope:
  - Kubernetes manifests or Helm charts (MVP focuses on Docker and Docker Compose).
  - Modifying existing backend Java business logic or API contracts.
  - Modifying existing Flyway migration scripts (`V000`–`V004`).

### User Stories
- As a developer, I want to run `docker compose up --build` so that I can spin up the full application stack with database, backend, and frontend without manually provisioning WildFly or PostgreSQL.
- As a developer without access to the cloud IdP, I want to run `docker compose --profile keycloak up` so that I have a local, self-contained authentication provider for offline development.
- As an operator or tester, I want single-origin reverse proxying via Nginx so that I can access the UI and backend APIs over a single HTTP port without dealing with cross-origin resource sharing (CORS) or proxy rewrites in browser clients.
- As an administrator, I want database tables and uploaded media assets to persist across container restarts so that reconditioning job data is never lost when containers update.

### Functional Requirements
- Automated Build: The backend Dockerfile must compile `ra.war` and package the PostgreSQL JDBC driver using multi-stage builds without requiring host Gradle or Java installations.
- Datasource and Migration: Upon container start, WildFly must establish the JTA datasource `java:jboss/datasources/RA` connected to the PostgreSQL container, triggering `MigratingPersistenceProvider` and applying Flyway migrations automatically.
- Media Asset Persistence: File uploads configured via `fileStorageRoot` must be mapped to a dedicated Docker volume so that photos and evidence documents persist across container lifecycles.
- Unified Single-Origin Routing: The Nginx container must serve the React UI and proxy `/ra/api/` and `/public/files/` to WildFly on port 8080, eliminating CORS issues for web clients.
- Configurable OIDC/JWT: The backend must accept JWT verification settings (`mp.jwt.verify.issuer`, `mp.jwt.verify.publickey.location`, and audience claims) dynamically via environment variables or system properties.
- Compose Profiles: Keycloak must be included as an optional service profile (`keycloak`) that runs when requested, while allowing the stack to point to an external OIDC provider by default.

### Non-Functional Requirements
- Reproducibility: Container builds must use pinned base images (`quay.io/wildfly/wildfly:40.0.0.Final-jdk21`, `postgres:17-alpine`, `node:22-alpine`, `nginx:alpine`).
- Security: Container processes should not run as root where base images support unprivileged execution; sensitive secrets must be externalized to `.env`.
- Startup Reliability: Container dependencies must enforce readiness healthchecks (e.g. backend waits for `db` to pass `pg_isready`).
- Storage Durability: Database files (`/var/lib/postgresql/data`) and media assets (`/data/ra/files`) must reside in named Docker volumes.

# Technical Design

### Current Implementation
- Backend (`app-server`):
  - Packaged as a Jakarta EE 11 WAR (`ra.war`) deployed to WildFly 40 on Java 21 (`app-server/build.gradle`).
  - Expects JTA datasource `java:jboss/datasources/RA` (`persistence.xml`).
  - Automatically executes Flyway migrations (`V000`–`V004`) during JPA bootstrap via `nl.saxion.e6.recondition.migration.MigratingPersistenceProvider`.
  - Configures JWT validation and file paths in `microprofile-config.properties` (`nl.saxion.e6.recondition.fileStorageRoot`, `nl.saxion.e6.recondition.filesUrl`, `mp.jwt.verify.issuer`, `mp.jwt.verify.publickey.location`, `nl.saxion.e6.recondition.security.human.audience`).
  - Existing WildFly test harnesses (`app-server/src/test/wildfly/migration-test.cjs` and `preview-test.cjs`) demonstrate configuring WildFly via `jboss-cli.sh` using `quay.io/wildfly/wildfly:40.0.0.Final-jdk21` and `postgres:17`.
- Frontend (`app-frontend`):
  - React 19 SPA bundled with Vite 6 and TypeScript (`app-frontend/package.json`).
  - Vite dev server proxies `/api` and `/api-docs` to `http://localhost:8080/ra` (`vite.config.ts`).
  - Configured via environment variables: `VITE_BACKEND_API_URL`, `VITE_KEYCLOAK_URL`, `VITE_KEYCLOAK_REALM`, `VITE_KEYCLOAK_CLIENT_ID`.

### Key Decisions
1. Container Topology and Routing (Nginx Reverse Proxy):
   - Chosen approach: A lightweight Nginx container serves the built React SPA on port 80 and reverse-proxies `/ra/api/` and `/public/files/` directly to WildFly on the internal Docker bridge network.
   - Rationale: Eliminates browser CORS issues, unifies API and static assets under a single origin, matches production deployment standards, and mirrors Vite's development proxy behavior.
2. Multi-Stage Build Strategy:
   - Chosen approach: Both frontend and backend use multi-stage Dockerfiles. The backend compiles with Temurin JDK 21 / Gradle wrapper and copies artifacts to `quay.io/wildfly/wildfly:40.0.0.Final-jdk21`; the frontend compiles with Node and copies output to `nginx:alpine`.
   - Rationale: Guarantees zero host dependencies (no local Java, Gradle, or Node needed), avoids shipping compiler tools in production runtime images, and minimizes attack surface.
3. WildFly JTA Datasource Configuration:
   - Chosen approach: Use WildFly offline CLI configuration (`embed-server` during build or startup CLI script) to register the PostgreSQL JDBC driver and configure the `RA` datasource and system properties with environment variable placeholders (`${env.DB_HOST:db}`, etc.).
   - Rationale: Keeps configuration dynamic across different environments without baking database passwords or hostnames into the immutable WAR.
4. Keycloak Integration via Compose Profile:
   - Chosen approach: Provide an optional `keycloak` service profile in `docker-compose.yml`.
   - Rationale: Allows developers without cloud IdP access to run a self-contained local stack with `docker compose --profile keycloak up`, while default runs seamlessly integrate with the existing external OIDC provider (`https://idm.data-ai-lab.nl/realms/recaf`).

### Proposed Changes
- Backend Dockerfile (`app-server/Dockerfile`):
  - Build stage: builds `ra.war` and extracts the PostgreSQL JDBC driver.
  - Runtime stage: extends `quay.io/wildfly/wildfly:40.0.0.Final-jdk21`, deploys the JDBC driver, runs a CLI script to create datasource `java:jboss/datasources/RA`, configures system properties, and deploys `ra.war`.
- Frontend Dockerfile (`app-frontend/Dockerfile`):
  - Build stage: installs dependencies with `npm ci`, runs `npm run build` using build arguments for API and Keycloak endpoints.
  - Runtime stage: extends `nginx:alpine`, copies `dist/` to `/usr/share/nginx/html`, and mounts custom `nginx.conf`.
- Reverse Proxy Config (`docker/nginx/nginx.conf`):
  - Defines SPA routing with fallback to `/index.html`.
  - Defines `location /ra/` (and `/api/`) proxying to `http://backend:8080/ra/`.
  - Defines `location /public/files/` proxying to `http://backend:8080/public/files/`.
- Orchestration (`docker-compose.yml` and `.env.example`):
  - Configures services: `db` (Postgres 17), `backend` (WildFly 40), `frontend` (Nginx), and `keycloak` (Keycloak 26 under profile `keycloak`).
  - Declares named volumes `pgdata` and `ra-files`.
  - Sets service dependencies and healthchecks (`db` healthcheck using `pg_isready`).

### Architecture Diagram
```mermaid
graph LR
Client[Browser] -->|HTTP :80| Nginx[Nginx Reverse Proxy]
Nginx -->|SPA Static Assets| FrontendDist[React Static UI]
Nginx -->|/ra/api and /public/files| WildFly[WildFly 40 Backend :8080]
WildFly -->|JTA DataSource| Postgres[(PostgreSQL 17 :5432)]
WildFly -->|Photo Storage| FilesVol[(ra-files Volume)]
Postgres -->|Data Storage| DBVol[(pgdata Volume)]
Client -.->|Auth / Tokens| Keycloak[Keycloak :8180 Profile]
WildFly -.->|JWT Verify| Keycloak
```

### Data Models and Contracts

#### Docker Compose Environment Variables (`.env.example`)
```properties
POSTGRES_USER=ra
POSTGRES_PASSWORD=ra-secret-password
POSTGRES_DB=ra
POSTGRES_PORT=5432

BACKEND_PORT=8080
FRONTEND_PORT=80

RA_FILE_STORAGE_ROOT=/data/ra/files
RA_FILES_URL=/public/files/

RA_SECURITY_ADMINS=admin@example.test
RA_SECURITY_HUMAN_AUDIENCE=account
MP_JWT_VERIFY_ISSUER=https://idm.data-ai-lab.nl/realms/recaf
MP_JWT_VERIFY_PUBLICKEY_LOCATION=https://idm.data-ai-lab.nl/realms/recaf/protocol/openid-connect/certs
RA_PREVIEW_SIGNING_KEY=

KEYCLOAK_ADMIN=admin
KEYCLOAK_ADMIN_PASSWORD=admin
KEYCLOAK_PORT=8180
```

#### Nginx Upstream Routing Specification
```nginx
server {
    listen 80;
    server_name localhost;

    location / {
        root /usr/share/nginx/html;
        index index.html;
        try_files $uri $uri/ /index.html;
    }

    location /ra/ {
        proxy_pass http://backend:8080/ra/;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /public/files/ {
        proxy_pass http://backend:8080/public/files/;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    }
}
```

### File Structure
```text
ReconditioningAssistant/
├── .dockerignore
├── .env.example
├── docker-compose.yml
├── DOCKER.md
├── app-server/
│   ├── .dockerignore
│   ├── Dockerfile
│   └── docker/
│       └── wildfly-setup.cli
├── app-frontend/
│   ├── .dockerignore
│   └── Dockerfile
└── docker/
    └── nginx/
        └── nginx.conf
```

### Risks and Mitigations
- Database Startup Race Condition: WildFly starts before PostgreSQL is ready to accept connections.
  - Mitigation: Configure Docker Compose healthcheck (`pg_isready`) on `db` and set `condition: service_healthy` on the backend's `depends_on`.
- Datasource Naming Mismatch: Backend persistence unit expects exact JNDI name `java:jboss/datasources/RA`.
  - Mitigation: Hardcode JNDI name to `java:jboss/datasources/RA` in the WildFly CLI setup script matching `persistence.xml`.
- Flyway Baseline / Clean Disabled: `MigratingPersistenceProvider` has `cleanDisabled(true)` and `baselineOnMigrate(false)`.
  - Mitigation: Ensure PostgreSQL container starts with a clean database volume or properly mapped persistent volume so Flyway runs migrations `V000` through `V004` sequentially from scratch.

# Testing

### Validation Approach
Verification will be performed at each layer (backend image build, frontend image build, service orchestration, and end-to-end HTTP integration) using automated Docker build commands and health probes.

### Key Scenarios
1. Multi-Stage Backend Image Build:
   - Run `docker build -t ra-backend app-server/`.
   - Verify: Gradle successfully builds `ra.war`, the PostgreSQL JDBC driver is staged, WildFly image assembles with datasource configuration, and final image contains no build-stage tools.
2. Multi-Stage Frontend Image Build:
   - Run `docker build -t ra-frontend app-frontend/`.
   - Verify: `npm run build` generates production assets in `dist/`, Nginx image configures `/usr/share/nginx/html`, and custom `nginx.conf` validates without syntax errors (`nginx -t`).
3. Database Bootstrap and Flyway Migration:
   - Start database and backend via `docker compose up -d db backend`.
   - Check logs with `docker compose logs backend`.
   - Verify: Flyway applies migrations `V000` through `V004` successfully and WildFly reports `ra.war` status `"OK"` without JPA bootstrap errors.
4. End-to-End Reverse Proxy Verification:
   - Launch full stack: `docker compose up -d`.
   - Send `GET http://localhost/`: Verify Nginx returns `index.html` with status 200.
   - Send `GET http://localhost/ra/api/v1/device-families`: Verify Nginx forwards request to WildFly and returns the seeded device families payload.
   - Request non-root route like `http://localhost/jobs`: Verify Nginx serves `index.html` (SPA fallback) rather than a 404 error.
5. Data Persistence Across Restarts:
   - Execute `docker compose down` followed by `docker compose up -d`.
   - Verify: Flyway schema history is preserved, database is not wiped, and previously stored records persist in the `pgdata` volume.

### Edge Cases
- Missing Environment Variables: Verify that `.env.example` provides safe defaults for local testing so the stack boots without cryptic missing-property failures.
- Large File Uploads: Verify Nginx `client_max_body_size` is configured (e.g. `50M`) so device reconditioning photo uploads are not rejected by proxy size limits.
- Cold Boot Timing: Verify container healthcheck retry intervals prevent premature container restarts during WildFly's initial deployment cycle.

# Delivery Steps

### ✓ Step 1: Configure backend container and WildFly JTA datasource
The backend WildFly container image can be built in a self-contained multi-stage Docker build with the PostgreSQL JDBC driver, JTA datasource, and Flyway migration support.

- Add `.dockerignore` to the project root and `app-server/` excluding build outputs, test caches, local IDE files, and temporary artifacts.
- Create `app-server/Dockerfile` with a JDK 21 / Gradle build stage compiling `:app-server:war` and extracting the PostgreSQL JDBC driver jar.
- Configure the runtime stage based on `quay.io/wildfly/wildfly:40.0.0.Final-jdk21`.
- Implement a WildFly initialization script or CLI setup script to register the PostgreSQL driver module and configure JTA datasource `java:jboss/datasources/RA` pointing to container environment variables (`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`).
- Configure MicroProfile Config and system property overrides in WildFly for photo storage path (`nl.saxion.e6.recondition.fileStorageRoot`), photo public URL (`nl.saxion.e6.recondition.filesUrl`), and JWT authentication claims (`mp.jwt.verify.issuer`, `mp.jwt.verify.publickey.location`, `nl.saxion.e6.recondition.security.human.audience`).
- Verify the container builds cleanly and boots WildFly with JTA datasource readiness.

### ✓ Step 2: Configure frontend container and Nginx reverse proxy
The frontend React SPA container builds and serves static assets through an Nginx reverse proxy routing API and static file requests to the backend.

- Add `.dockerignore` in `app-frontend/` excluding `node_modules`, `dist`, `.vite`, and test coverage directories.
- Create `app-frontend/Dockerfile` with a Node 22/24 build stage installing dependencies (`npm ci`), running typechecks, and building production bundles (`npm run build`).
- Set up an alpine-based Nginx runtime stage copying built assets to `/usr/share/nginx/html`.
- Create `docker/nginx/nginx.conf` configuring static SPA serving with client-side route fallback (`try_files $uri $uri/ /index.html`).
- Configure reverse proxy path `/ra/api/` and `/api/` routing to `http://backend:8080/ra/api/`.
- Configure reverse proxy path `/public/files/` and `/ra/public/` routing to `http://backend:8080/public/files/`.
- Set upstream request headers (`Host`, `X-Real-IP`, `X-Forwarded-For`, `X-Forwarded-Proto`).
- Verify the frontend image builds and Nginx properly responds to health checks and mock proxy routes.

### ✓ Step 3: Create Docker Compose orchestration and Keycloak profile
The full application stack (PostgreSQL, WildFly backend, Nginx frontend, and optional Keycloak) can be started, networked, and persisted with a single Docker Compose command.

- Create `docker-compose.yml` in the project root declaring the database service using `postgres:17-alpine` with healthcheck (`pg_isready`), environment configuration, and named volume `pgdata:/var/lib/postgresql/data`.
- Declare the backend service built from `app-server/Dockerfile`, depending on database condition `service_healthy`, with volume `ra-files:/data/ra/files`.
- Declare the frontend service built from `app-frontend/Dockerfile`, exposing port 80 (mapped to configurable host port), depending on backend.
- Declare the Keycloak 26 identity service enabled under the compose profile `keycloak` for optional local self-contained identity and token issuance.
- Declare the shared internal bridge network `ra-network` and persistent volumes `pgdata` and `ra-files`.
- Create `.env.example` documenting all configurable environment variables for database credentials, ports, OIDC issuer and keys, and storage paths.

### ✓ Step 4: Add operational documentation and deployment verification
The complete Docker deployment is documented, verifiable via healthchecks and smoke tests, and ready for development and deployment usage.

- Create `DOCKER.md` (and reference from `README.md`) containing prerequisites for Docker Engine 24+ and Docker Compose v2+.
- Document step-by-step commands to build and run (`docker compose up --build`).
- Document step-by-step instructions for running with local Keycloak (`docker compose --profile keycloak up`).
- Provide database persistence, backup, and volume inspection guidelines.
- Add a troubleshooting guide covering Flyway migration logs, WildFly datasource connection errors, and CORS/proxy routing checks.
- Add container healthchecks to `backend` and `frontend`.
- Execute end-to-end smoke verification ensuring Flyway executes migrations on startup and the frontend loads properly.