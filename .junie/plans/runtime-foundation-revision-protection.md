---
sessionId: session-261204-230832-b7ty
---

# Requirements

### Scope
Strengthen and verify Current 1.3's existing runtime foundation without implementing future evidence, reset or lifecycle features. Reuse completed Current 1.3a work; preserve legacy/new-runtime isolation.

Every supported competing mutation must use a job-wide revision and commit state and history atomically. Document required integration for future mutation paths. Keep Current 1.3 and 1.3b unchecked unless their entire stated scope is implemented and verified; record precise evidence and remaining gaps in `tasks.md`, preserving links and phases.

# Technical Design

### Existing foundation
`Job` exposes JPA `record_version`; `JobWorkflowPersistence.write` locks through `JobDao`, checks the version, preserves the snapshot, appends events, answers and invalidations, and increments the version. `JobWorkflowApplicationService` implements start and answer; `JobWorkflowFailureRecorder` records failures in a separate transaction. `JobEvidenceService` is guarded against new-runtime jobs by `JobAuthorization.requireLegacyJob`.

### Changes
Add a CDI job revision boundary that uses `JobDao` for organization-scoped locking and expected-version validation, without managing transactions or replacing authorization. Integrate it into existing current-runtime mutation paths while preserving the recorder's special guarded behavior for changed or terminal jobs. Keep initialization and exact idempotent retry semantics distinct from ordinary stale mutations. Retain the existing public answer revision and conflict behavior; do not introduce future evidence or lifecycle endpoints.

Review persisted occurrence identity, snapshot pinning, append-only outcomes/invalidations and transition audit against `docs/design/workflow-model.md`; fix only foundation defects supported by that model. Identify all current job mutation paths and demonstrate that legacy-only paths cannot mutate current-runtime jobs. Define the lock, expected-revision, version-advance and atomic-history obligations for future evidence and lifecycle integrations without claiming those features exist.

### File structure
- Add `app-server/src/main/java/nl/saxion/e6/recondition/service/JobRevisionBoundary.java` and focused tests.
- Modify as needed `JobWorkflowPersistence.java`, `JobWorkflowApplicationService.java`, `JobWorkflowFailureRecorder.java`, existing runtime DAO and service tests, and `tasks.md`.
- Change schema or OpenAPI only if verification exposes a concrete foundation defect requiring it; update the specification rather than generated code.

### Architecture
```mermaid
graph LR
A[Workflow application] --> B[Job revision boundary]
F[Failure recorder] --> B
P[Workflow persistence] --> B
B --> D[Job DAO]
P --> H[State and history DAOs]
```
The caller owns the transaction and authorization; guarded failure recording must not overwrite a newer or terminal state.

# Testing

### Verification
- Extend `JobWorkflowPersistencePostgresTest` and `JobWorkflowApplicationServicePostgresTest` for snapshot immutability, occurrence-specific invalidation, append-only history, version advancement, stale requests, rollback and competing writes; use deterministic barriers and verify persisted results.
- Cover start, answer, expected rejection, conflict mapping, guarded failure recording and legacy mutation isolation at the applicable service and resource layers. Confirm same-idempotency-key retries do not create duplicate jobs.
- Run targeted backend tests and build; run PostgreSQL tests with a disposable database and report executed versus skipped tests. Do not mark checklist items complete based on skipped integration checks.

# Delivery Steps

### ✓ Step 1: Establish the shared revision boundary
Current runtime writes use a reusable, transaction-aware job revision boundary.

- Add the CDI boundary backed by `JobDao` and preserve organization scoping and authorization responsibilities.
- Integrate answer and workflow persistence paths without changing the existing answer API or start idempotency.
- Add focused unit and service tests for matching and stale revisions.

### ✓ Step 2: Verify state, history and competing mutations
Existing runtime mutations are verified for atomic history and concurrent revision protection.

- Review and correct foundation defects in snapshot, cursor, occurrence-aware history and invalidation persistence.
- Preserve guarded failure recording and the legacy-job mutation guard; test both against current runtime jobs.
- Extend PostgreSQL concurrency and rollback tests and execute targeted backend checks.

### ✓ Step 3: Record evidence and remaining runtime gaps
The checklist accurately distinguishes verified foundation work from unimplemented universal protection.

- Inventory current and future evidence and lifecycle mutation paths and document their revision obligations.
- Record executed checks, skips and remaining blockers in `tasks.md` with the existing plan and story links.
- Leave Current 1.3 and 1.3b unchecked unless all their stated criteria have actual implementation and passing evidence.