---
sessionId: session-261204-184650-1354
---

# Requirements

### Goal
Complete Current 1.1c ([DP 1.1], [US-11.1]): consolidate service database access in table-focused DAOs without changing externally observable behavior or transaction semantics.

No API, schema, workflow or authorization changes. Mark `tasks.md` complete only with implementation evidence and passing relevant checks.

# Technical Design

### Current state
Services contain no direct `EntityManager` or JPA query calls. `ConfigurationWriteService` and `RiskCharacteristicService` use table-focused DAOs; `JobWorkflowPersistence` coordinates workflow DAOs under `@Transactional`, including a job lock, revision check, append operations and flush. `JobWorkflowFailureRecorder` uses `REQUIRES_NEW`.

### Changes
Audit all service persistence access and repository table ownership, including indirect access and lock/flush placement. Retain existing DAO operations where already compliant; do not rewrite working code. In `JobWorkflowStateDao.upsert`, consolidate the direct `Job` lock through `JobDao` while preserving the method's existing locking guarantee and missing-job behavior; its production caller already holds a tenant-scoped job lock. Preserve shared persistence context, lock ordering, flush timing, exception translation and service transaction boundaries. Review other findings against the same criteria before targeted changes.

### File Structure
- Modify as needed: `app-server/src/main/java/nl/saxion/e6/recondition/repository/JobWorkflowStateDao.java` and related DAOs and services found by the audit.
- Update affected tests under `app-server/src/test/java/nl/saxion/e6/recondition/repository/` and `service/`; update `tasks.md` only after verification.

### Architecture
```mermaid
graph LR
  Service[Transactional service] --> JobDao[Job DAO]
  Service --> StateDao[Workflow state DAO]
  StateDao --> JobDao
  JobDao --> DB[Database]
  StateDao --> DB
```

# Testing

### Validation
- Verify no service directly uses persistence APIs or issues SQL/JPQL; inspect indirect DAO access and test changed repository delegation.
- Run relevant service and DAO tests, including `WorkflowRuntimeDaoTest` and configuration, identity and risk regression tests as affected.
- Run `JobWorkflowPersistencePostgresTest` on a disposable PostgreSQL database using `TEST_POSTGRES_URL`; verify commit, rollback, pessimistic locking, stale revisions and immutable snapshots. Run applicable CDI/JTA tests if transaction boundaries change.
- PostgreSQL tests are assumption-skipped without configuration: skipped tests are not passing evidence. Run backend checks and record actual results before checking the task.

# Delivery Steps

### ✓ Step 1: Audit and consolidate DAO boundaries
Service persistence access is routed through table-focused repositories without changing transaction ownership.

- Audit `service/` and repository operations for remaining direct or misplaced access.
- Move the workflow-state DAO's job lock behind `JobDao`, retaining existing locking behavior and updating affected DAO tests.
- Address other verified gaps narrowly; preserve query semantics, authorization, managed entities, flush ordering and exceptions.

### ✓ Step 2: Verify transaction behavior and complete the checklist
The consolidation is supported by passing regression and persistence evidence.

- Run affected DAO and service tests and backend quality checks.
- Exercise PostgreSQL commit, rollback, locking and stale-write scenarios with `JobWorkflowPersistencePostgresTest`; report skipped or unavailable checks accurately.
- Mark Current 1.1c in `tasks.md` complete only if the scope and relevant checks are satisfied, retaining its plan and story links.