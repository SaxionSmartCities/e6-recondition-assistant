---
sessionId: session-261129-092153-1ds1
---

# Requirements

### Outcome
Replace Temporal and all workers with synchronous, database-backed job management in `app-server`. No migration of existing Temporal executions or data is required; no timers, external retries, background processing, or orchestration are added.

### Behavior
- Preserve configuration-driven guided steps, safety locks, corrective actions, retesting, escalations, technician routing, supervisor decisions, completion and scrap behavior. Preserve evidence, progress and historical attempts.
- Persist each job’s organization, device registration, pinned configuration, current action and revision. Jobs and handovers survive application restarts.
- Preserve role and organization authorization, required evidence validation, action revision conflicts and idempotent submission retries.
- Replace Temporal `executionStatus` with business `status`; retain an open/closed/all queue filter defined by domain status. Update the API and clients; this is a breaking change for consumers of the removed filter.
- Remove Temporal dependencies, worker examples and runtime assets across the repository. Preserve unrelated application features.

# Technical Design

### Current implementation
`JobService` delegates jobs to `ReconditionerWorkflowImpl`; `JobAuthorization`, `JobAuditService` and `JobEvidenceService` derive ownership from Temporal. `JobConfigurationSnapshotService` pins a persisted effective configuration in a separate transaction. `JobsResource` maps OpenAPI-generated models and Temporal-derived filters; `JobAuditDao` already persists append-only events using PostgreSQL.

### Design
`JobService` executes actions synchronously under Jakarta transactions; a pure Java transition helper computes validation, rule outcomes and next state without persistence or I/O. Port the existing workflow's configuration parsing, answer validation, progress counters, safety, corrective and resolution logic, retaining actual behavior rather than assuming every enum is implemented. Resolve organization from the stored job and keep current role checks, including elevated access for escalation decisions. Attribute audit events to authenticated human actors rather than a worker.

Create JPA entities and DAOs following `domain` and `repository` conventions, with a Flyway schema change. Persist `Device` (organization, identifier, type), `Job` (UUID, owner, assigned operator, pinned payload, status, cursor, revision, current action and escalation context), `JobStep` and immutable attempts (answers, notes, evidence references, outcome, actor, time). Preserve complete escalation/decision history as durable records or events. Permit multiple jobs per device; use organization-scoped device identity, rejecting conflicting device-type reuse.

For submission and resolution, lock the job row in a single transaction, authorize the stored owner, check current action revision and state, validate evidence, apply the transition and append audit records. Persist a unique `(jobId, idempotencyKey)` with canonical request fingerprint and original response; identical retries return that response even after later transitions, while different payloads conflict. Serialize escalation resolution with submissions and reject stale/closed resolutions. Snapshot creation may commit before transactional job initialization; unused snapshots after failure or interruption are acceptable and need no cleanup. Initialization and later transitions must use the exact pinned snapshot. No outbox is needed for the specified all-database operation.

Queue queries use database filtering, deterministic ordering, count and offset pagination; non-administrators are scoped to their organization. Define open as nonterminal business states, closed as `COMPLETED`, `SCRAPPED` or `FAILED`, and `ALL` as both; combine the open/closed filter with explicit statuses by intersection. The escalation queue defaults to open and uses persisted escalation details; closed escalation history remains queryable. Retain the current authorization policy for supervisor/technician/admin resolution unless existing implementation is stricter.

### Files and interfaces
- Add job/device/step/attempt persistence and transition helper under `app-server/src/main/java/nl/saxion/e6/recondition/{domain,repository,service}` and a new SQL migration under `app-server/src/main/resources/db/migration`.
- Modify `JobService`, `JobAuthorization`, `JobAuditService`, `JobEvidenceService`, `JobConfigurationSnapshotService`, `JobsResource`, `JobFilter` and relevant mappers. Reuse non-Temporal configuration and action models from `common`, relocating or removing Temporal-bound interfaces as needed.
- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml`: remove engine-specific execution-status parameter/schema, describe domain open/closed filtering and synchronous startup errors, remove worker-only endpoints if no remaining consumers, and retain supported job, audit-read and evidence contracts. Regenerate API models and update affected `app-frontend` clients.
- Remove Temporal client/configuration, dependencies, workers including excluded examples, unused Temporal-only scripts/configuration, test fixtures and references; update `settings.gradle`, build files, deployment documentation and the applicable workflow ADR. Preserve unrelated shared code and security identities still in use.
- Update root `tasks.md`, retaining phases and linking changed tasks to existing user stories and plan items.

### Flow
```mermaid
graph LR
Client --> JobsResource
JobsResource --> JobService
JobService --> TransitionRules
JobService --> Database
JobService --> EvidenceService
EvidenceService --> Database
```

# Testing

### Validation
- Port worker tests into pure transition tests for ordered rule prompts, required answers/photos, safety locks, fixable defects, corrective action, retest, repeated failures, all supported escalation decisions, completion and scrap.
- Add database-backed service tests for restart recovery, pinned snapshot stability, rollback of job state and audit on failure, concurrent submissions/resolution, stale revisions and duplicate or conflicting idempotency keys. Verify a committed snapshot may remain unused after failed initialization and that the job uses the exact pinned snapshot.
- Verify organization isolation, authorized actors, evidence access, audit immutability and attribution; verify open/closed and escalation filtering, count and pagination.
- Validate OpenAPI generation, update resource and frontend tests for changed filters, and run relevant Gradle tests and quality checks. Verify application starts and jobs operate without Temporal or workers.

# Delivery Steps

### ✓ Step 1: Persist job and device state
Jobs, devices, configuration snapshots and history have a durable database representation.
- Add JPA entities, repositories and Flyway schema for jobs, devices, attempts, escalation context and idempotency results.
- Provide persistence for pinned configuration and job ownership without changing Temporal startup.
- Test device identity, organization scoping and snapshot persistence.

### * Step 2: Implement transactional workflow transitions
JobService advances and resolves jobs without Temporal.
- Port worker decisions into a pure transition helper and invoke it from transactional `JobService` operations.
- Replace Temporal startup with transactional database initialization using the pinned snapshot; snapshot creation may commit separately beforehand. Test initialization rollback and acceptance of an unused snapshot.
- Persist attempts, next actions, revisions, escalation decisions and human-attributed audit events atomically; serialize conflicting writes and preserve idempotent responses.
- Replace Temporal ownership checks in audit and evidence services and test safety, retries, escalation, concurrency, rollback and restart recovery.

###   Step 3: Replace queue filters and update clients
Job and escalation APIs query database state using domain-based filters.
- Implement authorized database queries, stable pagination, escalation details and open/closed filtering.
- Update OpenAPI, generated interfaces, resource mappings and frontend consumers; remove obsolete worker-only contracts where unused.
- Test API responses, filtering, permissions, pagination and evidence flows.

###   Step 4: Remove Temporal infrastructure
The application builds and operates without Temporal or worker modules.
- Remove worker implementations and examples, Temporal configuration, dependencies, scripts and obsolete tests while retaining required shared models.
- Update deployment documentation, workflow ADR and `tasks.md` links while preserving checklist phases.
- Run relevant tests, OpenAPI validation and quality checks; verify startup and job operation without Temporal.