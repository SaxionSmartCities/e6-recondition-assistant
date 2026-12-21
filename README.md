# Reconditioning Assistant

The **Guided Reconditioning Application** supports non-technical staff in repair shops and waste collection centers to safely and effectively inspect, test, and recondition second-hand electrical and electronic devices.

Built around the guiding principle of **"replacing skill with system"**, the application absorbs technical complexity so operators on the shop floor do not need diagnostic or engineering expertise. Instead, they follow clear, observation-based, step-by-step workflows with visual instructions and constrained choices (such as binary Yes/No confirmations). When unexpected conditions or safety hazards occur, built-in safety gates and quality controls automatically halt the process and escalate the job to technicians or supervisors.

Key capabilities include:
- **Guided Workflows**: Step-by-step inspection and testing paths with automated branching and mandatory quality and safety gates.
- **Cognitive & Visual Guidance**: Contextual instructions, visual references, and photo evidence capture designed for touch-first shop-floor tablets.
- **Decision Control & Error Prevention**: Constrained selections and automated validation to eliminate guesswork.
- **Safety & Escalation Handling**: Immediate locking on safety failures and structured escalation resolution workflows for technicians and supervisors.
- **Configuration & Simulation**: Desktop management tools for supervisors to author rules, manage configuration inheritance, and simulate workflows before publishing.

### Screenshots

Explore key views of the application:
- **[Landing Page](docs/images/landing-page.png)**: Device intake, active job resumption, and workflow queue monitoring.
- **[Guided Workflow](docs/images/workflow.png)**: Touch-first operator interface presenting step-by-step inspection instructions and decision gates.
- **[Workflow Simulation](docs/images/workflow-simulation.png)**: Interactive preview tool for supervisors to simulate and test reconditioning workflows.
- **[Effective Configuration](docs/images/effective-configuration.png)**: Configuration authoring interface detailing rules, sections, and configuration inheritance.

## Deployment prerequisites

The application combines a Jakarta EE backend and a React frontend. Jobs are managed by the application and persisted in PostgreSQL; starting or advancing a job invokes transactional application services.

- For containerized deployment without manual host provisioning, see [Docker deployment](#docker-deployment) and [DOCKER.md](DOCKER.md).
- Java 21 and the included Gradle wrapper; WildFly 42 for the backend.
- PostgreSQL with a WildFly JTA datasource named `java:jboss/datasources/RA`, including a PostgreSQL JDBC driver and migration privileges.
- An OIDC provider and matching WildFly/MicroProfile JWT configuration for authenticated operations. The checked-in issuer and public-key location are in `app-server/src/main/resources/META-INF/microprofile-config.properties`; configure these for your deployment.
- Node.js and npm for frontend development. The Gradle frontend build provisions Node 24.16.0 and npm 11.13.0.

## Docker deployment

The entire application stack (PostgreSQL 17 database, WildFly 42 backend with automatic Flyway migrations, and React 
SPA served via Nginx reverse proxy) can be built and run using Docker Compose without installing Java, Gradle, Node.js, or PostgreSQL on the host:

```bash
docker compose up --build -d
```

To include a local Keycloak 26 identity provider for offline development:

```bash
docker compose --profile keycloak up --build -d
```

Once running, the application and its interfaces are accessible at:
- **Web UI**: [http://localhost/](http://localhost/)
- **API Documentation (Swagger UI)**: [http://localhost/api-docs/index.html](http://localhost/api-docs/index.html) (or direct on backend at [http://localhost:8080/ra/api-docs/index.html](http://localhost:8080/ra/api-docs/index.html))
- **REST API**: [http://localhost/ra/api/v1/](http://localhost/ra/api/v1/) (or [http://localhost/api/v1/](http://localhost/api/v1/))

See [DOCKER.md](DOCKER.md) for complete architecture details, configuration parameters, volume management, and troubleshooting.

## API documentation

Interactive OpenAPI (Swagger UI) documentation is packaged directly inside the backend deployment at `api-docs/index.html`:

- **Docker deployment**: [http://localhost/api-docs/index.html](http://localhost/api-docs/index.html) (or [http://localhost:8080/ra/api-docs/index.html](http://localhost:8080/ra/api-docs/index.html))
- **Standalone WildFly deployment**: [http://localhost:8080/ra/api-docs/index.html](http://localhost:8080/ra/api-docs/index.html)

The underlying OpenAPI specification is maintained in `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and is bundled into the WAR archive as `api-docs/openapi.yaml`.

## Build and launch

1. Build the backend WAR with `./gradlew :app-server:war` (on Windows, `gradlew.bat :app-server:war`) and deploy `app-server/build/libs/ra.war` to WildFly. Configure the datasource before deployment. Flyway applies packaged migrations before the persistence unit starts; migration errors fail deployment.
2. Flyway applies packaged migrations at startup without cleaning the database; existing data is preserved across restarts. Automatic baseline is disabled, see `MigratingPersistenceProvider`.
3. Build the frontend with `./gradlew :app-frontend:npmBuild`, or generate its API client with `./gradlew :app-frontend:openApiGenerate`, install dependencies in `app-frontend` with `npm install`, and run `npm run dev` there. Vite defaults to port 3020 and proxies `/api` to `http://localhost:8080/ra`; set `BACKEND_PROXY_TARGET` to change the backend origin.
4. Configure `VITE_KEYCLOAK_URL`, `VITE_KEYCLOAK_REALM` and `VITE_KEYCLOAK_CLIENT_ID` for the identity provider. Configure its client redirects and roles, and ensure the backend issuer and signing keys match. `VITE_BACKEND_API_URL` or `VITE_API_BASE_URL` can override the frontend API location; see [frontend configuration](app-frontend/README.md).

These instructions describe the intended deployment; verify the build, datasource, identity provider, role mapping and end-to-end operation in your environment.

## Configuration options

The backend uses Eclipse MicroProfile Config for runtime configuration. Default values are centrally defined in [`app-server/src/main/resources/META-INF/microprofile-config.properties`](app-server/src/main/resources/META-INF/microprofile-config.properties). In containerized or standalone WildFly deployments, any property can be overridden using environment variables or WildFly system properties.

| Property | Default | Description |
| --- | --- | --- |
| `mp.jwt.verify.issuer` | `https://idm.data-ai-lab.nl/realms/recaf` | Expected OIDC JWT token issuer URL. |
| `mp.jwt.verify.publickey.location` | `https://idm.data-ai-lab.nl/realms/recaf/protocol/openid-connect/certs` | JWKS endpoint URL for validating token signatures. |
| `nl.saxion.e6.recondition.security.human.audience` | `account` | Required `aud` claim value in human access tokens. Reject authentication if blank or missing. |
| `nl.saxion.e6.recondition.security.worker.audience` | `""` | Required `aud` claim value for service workers; blank or missing disables worker access. |
| `nl.saxion.e6.recondition.security.admins` | *(empty)* | Optional comma-separated list of administrative user subjects or emails. |
| `nl.saxion.e6.recondition.preview.signing-key` | *(none)* | Optional Base64-encoded secret (at least 32 bytes) for signing preview tokens. |
| `nl.saxion.e6.recondition.fileStorageRoot` | `E:/Data/E6-RA/Files` | Filesystem directory for storing uploaded photos and staged evidence. |
| `nl.saxion.e6.recondition.filesUrl` | `http://localhost:8080/public/files/` | Base public URL where uploaded files are served by the application. |
| `nl.saxion.e6.recondition.demo.seed.enabled` | `true` | Controls automatic seeding of example vacuum cleaner configurations on first supervisor or administrator login. |

For frontend configuration (such as `VITE_KEYCLOAK_*` and `VITE_BACKEND_API_URL`), see [app-frontend/README.md](app-frontend/README.md).

### Security and token configuration

Set the MicroProfile Config property `nl.saxion.e6.recondition.security.human.audience` to the intended API audience and configure the identity provider to include that exact value in human access tokens' `aud` claim. There is no default: absent, blank, missing-token or mismatched audience rejects human authentication. The separate `nl.saxion.e6.recondition.security.worker.audience` applies to service workers; configure it independently. Do not set a global JWT audience restriction that prevents either intended token type from reaching its respective policy.

For preview token signing, set the optional MicroProfile Config property `nl.saxion.e6.recondition.preview.signing-key` to a Base64-encoded, cryptographically random secret of at least 32 bytes. For example, generate one with `openssl rand -base64 32` and provision it through your deployment's secret management, not source control. Use the same key on all backend instances. Missing, invalid or short keys disable token issuance and verification; the codec does not authorize snapshots. Tokens expire after one hour. Retain the key across restarts to keep unexpired tokens valid; rotating it invalidates all existing tokens immediately, so coordinate restarts across instances and request new previews after rotation.

For identity changes, configure a short access-token lifetime (for example, five minutes) and verify that the provider issues updated organization and role claims on refresh. The backend requires a valid integer `iat` for human tokens and rejects tokens older than the latest accepted token for the same issuer and subject; equal timestamps and repeated use remain valid, and requests already in progress may complete. This does not provide immediate revocation or ordering within the same second. Confirm the deployed verifier rejects expired tokens and note its allowed clock skew. The backend expects exactly one organization in the verified token and application roles in its `groups` claim. Verify audience, expiry and old/new token behavior in the deployed environment.

## Example data seeding

The application provides an automated mechanism to seed example configuration sets and reconditioning rules without coupling schema migrations to specific tenant data or identity provider instances.

- **Flyway scope**: Flyway migrations (`V000` through `V003`) manage database DDL and immutable system-wide reference catalogues (`device_family`, `device_type`, `risk_characteristic`). Tenant-specific data and sample configurations are excluded from migrations.
- **On-demand initialization**: When a user authenticates via OIDC for the first time, local identity reconciliation creates the user record and raises a CDI `UserFirstLoginEvent`.
- **Role-restricted demo seeding**: `DemoConfigurationSeedService` listens for this event after transaction success (`AFTER_SUCCESS`). It checks whether the user holds a supervisor or administrator role (`SUPERVISOR` or `ADMINISTRATOR`) and whether the user's organization already contains configuration sets. If no configurations exist and the user is an authorized supervisor/admin, it automatically provisions sample vacuum cleaner workflow configurations (including section definitions, rules, and configuration sets/versions for *Household vacuum cleaners* and *Water vacuum cleaners*).
- **Deferred seeding**: If an operator or technician logs in first, seeding is skipped. Seeding will run seamlessly when a supervisor or administrator subsequently authenticates for that organization for the first time.
- **Idempotency**: If the organization already has configurations, seeding is skipped.
- **Configuration toggle**: Set `nl.saxion.e6.recondition.demo.seed.enabled=false` to disable automatic example seeding (for example, in production environments or when starting with a clean slate for custom authoring). Defaults to `true`.

## Jobs and data

A job pins a committed configuration snapshot. The application stores its current state, step attempts, escalation history, idempotency results and audit entries in the database; it processes submissions and escalation resolutions through application services. Snapshot creation can commit before job creation, leaving an unused snapshot if job creation fails. Back up PostgreSQL and plan its capacity and recovery accordingly.

See [guided reconditioning](docs/guided-reconditioning.md) for supported operations and limitations, [technical architecture](docs/design/technical-architecture.md) for the architecture, and [development guide](DEVELOPERS.md) for testing and tooling.

## Development

```bash
./gradlew test
./gradlew :app-frontend:npmTest
./gradlew qualityCheck
```

The repository also includes Checkstyle, SpotBugs, Spotless and JaCoCo configuration. See [documentation](docs/index.md) and [LICENSE](LICENSE).
