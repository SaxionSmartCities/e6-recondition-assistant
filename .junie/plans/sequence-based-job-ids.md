---
sessionId: session-261208-001657-qgmk
---

# Requirements

### Scope
Replace job UUID primary keys and job references with positive sequence-generated integer IDs across persistence, API and frontend. Preserve workflow behavior, authorization, idempotent starts and concurrent retries; do not introduce an `INIT` state. Evidence identifiers and other unrelated UUIDs remain unchanged.

The API change is breaking; existing development data and UUID URLs need not be migrated or supported. Sequence gaps are expected.

# Technical Design

### Design
`JobWorkflowApplicationService.start` currently allocates a UUID before `JobStartRequestDao.insert`; the reservation references the later job using a deferred foreign key. Retain that flow: allocate a sequence value through `JobDao` before reservation, assign it explicitly to `Job`, and keep reservation and job creation in the same transaction. Do not mix explicit allocation with JPA `@GeneratedValue` for this entity. Existing sequence-backed entities such as `Organization` provide a naming and allocation-size reference.

Use PostgreSQL `bigint` and Java `long`/`Long`, with a sequence maximum of `9007199254740991` so JSON numbers remain exact in JavaScript. Define job ID fields and path parameters as OpenAPI `integer`/`int64`, positive and bounded by that maximum; validate route strings before converting them to safe integers. Preserve existing token, evidence and authorization semantics.

### File Structure
- `app-server/src/main/resources/db/migration/V000__baseline.sql`: define the job sequence and change the job primary key and all actual job-reference columns, composite constraints and indexes to matching numeric types; inspect older text-based job tables individually rather than changing unrelated IDs.
- `app-server/src/main/java/nl/saxion/e6/recondition/domain/`, `repository/`, `service/`, `resource/v1/` and `mapping/`: update job-specific entities, projections, DAO queries, service signatures, audit/evidence references and REST mappings; retain UUID types for evidence and other identifiers.
- `app-server/src/main/api-spec/reconditioner-api-v1.yaml`: update all job ID paths and response/request properties; regenerate API models and clients through the existing build, without editing generated sources.
- `app-frontend/src/services/workflow.service.ts`, `pages/workflow/`, `pages/landing/` and related models: consume numeric job IDs, convert route parameters safely, and adapt navigation and affected fixtures. Keep unrelated sample IDs distinct where needed.
- Relevant backend and frontend tests and `tasks.md`: update fixtures, assertions and linked checklist entries where applicable.

```mermaid
graph LR
 UI --> API --> Service
 Service --> Sequence
 Service --> Reservation
 Service --> Job
 Job --> Workflow
 Job --> Evidence
```

### Risks
The existing deferred FK and token uniqueness are essential to concurrent starts; failed or duplicate starts consume numbers without creating jobs. Audit payloads, native queries and tests may encode job IDs separately from the mapped entity; audit all such uses before changing their types.

# Testing

### Validation
- Test sequence allocation and persistence with an isolated PostgreSQL database, including job-reference and composite foreign keys.
- Verify identical and concurrent start retries return one job, conflicting parameters fail, and rollback leaves no partial reservation or job.
- Exercise workflow, history, evidence, list and authorization paths with numeric IDs; confirm evidence UUIDs remain valid.
- Test numeric API serialization and frontend start, navigation, reload, invalid route IDs and safe-integer boundaries. Run relevant backend and frontend tests and builds; report infrastructure blockers.

# Delivery Steps

### ✓ Step 1: Convert backend job IDs and verify persistence and API
Jobs, persisted references and workflow endpoints use sequence-generated numeric identifiers.
- Update the baseline schema, job-related entities, projections and DAOs, preserving deferred and composite foreign keys.
- Allocate IDs explicitly in `JobDao` and keep token reservation before insertion in `JobWorkflowApplicationService`.
- Adapt workflow, evidence, history and audit service paths; test persistence, retry concurrency, conflicts and rollback on isolated PostgreSQL.
- Update the OpenAPI job-specific paths and schemas and regenerate server and frontend clients.
- Adapt resources and mappings while preserving authorization and response behavior.
- Update backend API and authorization tests, including malformed IDs and evidence operations.

### x Step 2: Update numeric job API contracts
Combined with Step 1 because the backend cannot compile or run persistence tests before API conversion.

### ✓ Step 3: Connect frontend to numeric job IDs
Users can start, navigate to and operate workflows using numeric job IDs.
- Update workflow services, route parsing, landing navigation, models and relevant fixtures.
- Reject invalid or unsafe route IDs and preserve unrelated sample and evidence identifiers.
- Run frontend tests and builds, update linked `tasks.md` entries where applicable, and verify relevant integration scenarios.