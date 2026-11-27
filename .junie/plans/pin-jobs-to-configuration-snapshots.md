---
sessionId: session-261127-134146-qjgc
---

# Requirements

### Scope
- Recompute the merged configuration at job start, deduplicate its serialized payload by checksum, and pin the job to the immutable payload's surrogate ID.
- Workers retrieve the pinned snapshot by ID using their trusted `service-worker` identity; never fall back to the current effective configuration.
- Do not change the merge algorithm or configuration interpretation. Existing databases and workflow histories need not be migrated or supported.
- Retain snapshots; a failed workflow start may leave an unreferenced snapshot. No garbage collection is included.

# Technical Design

### Snapshot persistence
`ConfigurationPayload` currently shares its ID with `ConfigurationVersion`; replace this association with a generated surrogate ID. Update the development schema in `app-server/src/main/resources/db/migration/V000__baseline.sql` and `app-server/src/main/data/initial_schema.sql` for the new ID, a non-null unique checksum, and removal of the version foreign key. Fresh database initialization is required; no upgrade migration is planned.

In `ConfigurationService.getEffectiveConfigurationPayload`, always call the existing merge and mapper, serialize the complete JSON document, and hash its exact UTF-8 bytes with SHA-256 using the existing Base64 checksum format. `sourceConfigurations` remains part of the hashed document. Extend `ConfigurationPayloadDao` to find by checksum and perform an atomic PostgreSQL insert-on-conflict-do-nothing followed by a read, with required audit values populated. Compare both exact JSON and schema version before reuse; fail explicitly on any mismatch. Avoid mutating or deleting persisted snapshots through application APIs, and enforce immutability at the database level. Different serialization ordering can create extra snapshots; no canonicalization or merge changes are planned.

### Job and worker flow
`JobService.startJob` resolves the user's organization and obtains the snapshot in a separately committed transaction before calling `WorkflowClient.start`; an outer transaction must not delay that commit. Add `Long configurationPayloadId` to `common/.../ReconditionerWorkflowInput`. Add a worker-only `GET /configuration-payloads/{configurationPayloadId}` operation to `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and regenerate the client and interfaces. The resource calls `ConfigurationService.getConfigurationPayloadById(Long id)`, which uses `ConfigurationPayloadDao` and reports missing IDs; resources must never access DAOs directly. Return the stored JSON in the existing `ConfigurationVersion` response shape; reject non-workers and return 404 for absent IDs.

Change `ReconditionerActivities` and `ReconditionerActivitiesImpl` to fetch by payload ID through the authenticated API client and reuse `WorkflowConfigMapper`. `ReconditionerWorkflowImpl` passes the input ID to the activity; missing IDs or snapshots fail explicitly, without resolving the current configuration. Existing workflow histories and legacy input compatibility are excluded. The worker-only role is trusted across organizations; IDs are not credentials.

```mermaid
graph LR
JobService --> ConfigurationService --> PayloadDAO --> DB[(Snapshot DB)]
JobService --> Temporal --> Workflow --> Activity --> WorkerAPI --> ConfigurationService
```

### Files
- Modify `ConfigurationPayload`, `ConfigurationPayloadDao`, `ConfigurationService`, schema files and their tests in `app-server`.
- Modify `JobService`, the OpenAPI specification and add the snapshot resource and corresponding tests.
- Modify workflow input and activity interface in `common`; update worker implementation, workflow and tests in `workers/worker-reconditioner`.
- Update relevant linked entries in `tasks.md`.

# Testing

### Validation
- Test UTF-8 checksum, repeated content reuse, changed global configuration with unchanged organization version, missing configuration, schema/content mismatch and unchanged persisted snapshots.
- Use PostgreSQL integration tests for concurrent identical inserts, uniqueness, immutable rows and fresh schema initialization.
- Test service lookup by ID and resource delegation to the service, worker-only authorization, unknown IDs and exact stored response; verify snapshot commit precedes workflow start and failure prevents starting.
- Use `TestWorkflowEnvironment` and activity tests to verify ID propagation, pinned behavior after configuration changes, retry behavior and missing snapshot failure.
- Run relevant Gradle tests and quality checks, including coverage where supported.

# Delivery Steps

### ✓ Step 1: Persist immutable deduplicated snapshots
Effective configuration calls create or reuse immutable snapshots with independent IDs.
- Update the development baseline and entity to remove version ownership and generate payload IDs.
- Implement UTF-8 SHA-256 lookup and concurrency-safe insertion with content and schema validation.
- Enforce snapshot immutability and update service and PostgreSQL persistence tests.

### ✓ Step 2: Expose worker snapshot lookup
Authenticated workers can retrieve the exact stored configuration by payload ID.
- Add `ConfigurationService.getConfigurationPayloadById(Long id)` to retrieve snapshots through `ConfigurationPayloadDao` and report missing IDs.
- Extend the OpenAPI contract and implement a worker-only resource that calls the service, never a DAO, and returns stored JSON.
- Test service lookup, resource delegation, authorization, missing IDs and response fidelity; regenerate API artifacts using the existing build.

### ✓ Step 3: Pin configuration at job start
New workflows receive a committed snapshot ID and load only that snapshot.
- Update `JobService` and the shared input and activity contracts, ensuring commit precedes workflow startup.
- Update the worker activity and workflow to load by ID without fallback.
- Test job startup, retries, pinned snapshots and failure paths; update `tasks.md` and run relevant quality checks.