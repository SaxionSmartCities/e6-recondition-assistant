---
sessionId: session-261203-193031-1kvn
---

# Scope and status

### Purpose
Reconstruct the missing thin vertical-slice plan; this is not a verbatim recovery. No prompt needs to be repeated. Save the approved reconstruction as `.junie/plans/thin-workflow-slice.md` when implementation resumes, and maintain progress in `tasks.md` with existing story and plan links. This planning session does not itself write a project file.

### Agreed behavior
Use a separate new-model core and separate endpoints; do not expose incomplete functionality. Resolve and pin a published effective configuration from either or both layers, rejecting the start if neither exists, and start a job atomically. An organization section without a matching global section must use `REPLACE`. Execute ordered rules, escalate hazardous safety answers immediately, calculate section scores and finish or scrap as specified in `docs/design/workflow-model.md`. Reject configurations requiring evidence or linked instructional media at start until support exists. Organization overrides win for duplicate rule keys under `MERGE`; reject overrides ambiguous across repeated global occurrences. Check availability after device type selection and revalidate at start.

### Current progress
Configuration resolution, publishing, evidence checks, `WorkflowExecution`, and `WorkflowRuntimePersistence` are partial implementations, not an operational slice. Published-source immutability, final merged validation and publication/start races remain unverified; runtime revision protection does not cover every existing child-only write. The original detailed plan was unavailable in the retained conversation. The saved `phase-workflow-model-implementation.md` is an older plan and is not authoritative for this slice.

### Exclusions
Assistance/review, hold, reassignment, `GO_BACK`, evidence capture and advanced recovery belong to later slices. Existing API compatibility and legacy migration are not required by current development guidelines; do not infer new-model behavior from old workflows.

# Technical Design

### Approach
Reuse configuration hierarchy and occurrence-aware `WorkflowSnapshotResolver`, and enforce published-source immutability across reachable writes, consistent gated selection, final merged validation and immutable snapshot pinning. Adapt `ConfigurationWriteService` and `ConfigurationVersionDao` using `docs/design/configuration-publication-protocol.md`; verify database transaction behavior instead of assuming service checks protect shared definitions.

Connect `domain/workflow/WorkflowExecution` to snapshot identities and persisted state via an authorized application service. Map raw answers according to the pinned rule configuration; atomically record outcomes, status and cursor with `WorkflowRuntimePersistence`, and ensure all job modifications that can race with new-model commands participate in job-wide revision protection. Do not rely on its caller-authorization assumption. Verify rehydration and exact scoring against the authoritative model before exposing the engine.

Define a separate OpenAPI contract in `app-server/src/main/api-spec/reconditioner-api-v1.yaml`; generate interfaces and models, then implement resource, service and repository integration following existing `JobsResource`/`JobService` patterns. Adapt `app-frontend/src/pages/workflow/WorkflowPage.tsx` and its services for the new contract, retaining the frontend structure. Existing paths must not mutate new-model jobs without the same safeguards; remove or restrict conflicting paths where appropriate.

### Data flow
```mermaid
graph LR
 UI --> NewAPI --> AppService
 AppService --> Resolver --> Snapshot
 AppService --> Execution
 AppService --> Persistence --> DB[(PostgreSQL)]
 Snapshot --> Execution
```

### Tracking
Save the reconstruction at `.junie/plans/thin-workflow-slice.md` and record verified progress and remaining blockers there as work proceeds. Treat checklist items as complete only when their full acceptance criteria are met; resolve authoritative specification conflicts with the user rather than guessing.

# Testing

### Verification
- Test publication authorization, immutable published sources, repeated sections, merge precedence, optional global configuration, type/family selection and fail-closed evidence checks; use PostgreSQL transactions to exercise publication/selection races and snapshot persistence.
- Test ordered execution, answer mapping, scoring boundaries, safety escalation, empty sections, completion and scrap; verify rehydration from persisted state and outcomes.
- Test organization authorization, atomic start and answer writes, rollback, concurrent stale commands and competing non-cursor mutations; ensure old paths cannot bypass new-model protections.
- Exercise new API and frontend success, rejection, stale-state and error flows with backend integration and Vitest tests; run relevant builds and update tracking only for verified results.

# Delivery Steps

### ✓ Step 1: Secure configuration publication and snapshot selection
The slice can select an immutable, validated published snapshot without publication races.
- Save this reconstructed plan in `.junie/plans/thin-workflow-slice.md` and record progress in `tasks.md` using existing links.
- Complete `ConfigurationWriteService`, `ConfigurationVersionDao` and `WorkflowSnapshotResolver` safeguards, including shared-source immutability and merged-workflow validation.
- Test selection precedence, ambiguous overrides, evidence and linked-media rejection and real PostgreSQL publication/selection concurrency.

### ✓ Step 2: Connect execution to atomic job persistence
Authorized application operations can start and advance a new-model job with consistent state and history.
- Integrate `WorkflowExecution` with pinned snapshots, occurrence identities, answer mapping and rehydration.
- Extend the transactional persistence boundary and all competing job mutations to enforce revision protection and rollback.
- Test execution semantics, authorization, transaction rollback and concurrent writes against PostgreSQL.

### ✓ Step 3: Expose separate workflow endpoints
A distinct API supports starting and answering new-model jobs without exposing unsupported actions.
- Extend the OpenAPI specification and regenerate API code; implement resource and service mappings following existing conventions.
- Restrict conflicting existing paths from bypassing authorization or revision rules for new-model jobs.
- Test API validation, organization isolation, evidence rejection, stale revisions and persisted responses.

### ✓ Step 4: Connect the workflow screen and verify the slice
The existing frontend structure runs the new workflow end to end using the separate API.
- Adapt workflow services and `WorkflowPage.tsx` to start jobs, render current rules and submit answers; show escalation and terminal outcomes.
- Handle rejected configurations, stale state and server errors without offering unsupported actions.
- Run frontend tests and end-to-end integration checks; update the saved progress and linked checklist only for verified acceptance criteria.

### ✓ Step 5: Support organization-only configuration and availability feedback
Reconcile the requirements and workflow model with optional global configuration, reject missing layers and invalid override modes, and provide early availability feedback while retaining atomic start validation. Update the backend, API, frontend and tests, and track verified work in `tasks.md`.