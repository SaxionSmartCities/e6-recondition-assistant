---
sessionId: session-261207-105408-1uuh
---

# Requirements

### Scope
Complete the remaining Current 5.2c work: traceable photo corrections, authorization and closed-job locking, stale-request protection, and retention through workflow resets. Existing escalation attachment is already implemented and should be preserved.

Corrections require a replacement photo and nonblank reason, preserve originals and history, and cannot waive evidence. Assigned operators and authorized organization members may correct in non-terminal states; administrators may mutate only their own organization's jobs. Closed jobs remain locked until an authorized UNDO reopens them. New final dispositions require their own evidence.

### Constraints
`Current 6.1b` lists UNDO as unfinished: verify reopening only if supported; otherwise record the blocker rather than implementing the entire lifecycle. Keep automatic development database cleaning until the user removes `flyway.clean()`; it destroys database history at startup, so do not claim indefinite retention across development restarts.

# Technical Design

### Approach
`JobWorkflowApplicationService.resolveEvidence` handles only outstanding requirements; `WorkflowEvidenceAssociationService` consumes staged photos once. Extend the existing resource → transactional service → table-focused DAO pattern with append-only correction records linked to the original association and prior designation. Derive the current designation without altering existing associations; preserve event, cursor and disposition context. This is the selected correction architecture.

Expose correction history and current designation, including actor and reason, through `app-server/src/main/api-spec/reconditioner-api-v1.yaml`; regenerate API interfaces and frontend models. A correction request carries the target association/current designation, replacement staged evidence ID, reason, expected job revision and idempotency token. Validate same-job/context ownership, actor, non-terminal state, revision and token under the existing organization-scoped job lock; associate the replacement and append correction, audit and revision atomically. Exact retries must not duplicate changes. Do not treat correction as a waiver or reuse old final evidence for a new disposition.

Extend `app-frontend/src/pages/workflow/EvidenceLinks.tsx` and `workflow.service.ts` to display history and submit corrections, using the staged-upload and recovery conventions in `EvidenceRequirements.tsx`; expose controls only when authorized and recover safely from stale or uncertain submissions.

### Retention
Keep `MigratingPersistenceProvider` unchanged: development startup runs `flyway.clean()`, destroying database history. Verify retention across workflow resets separately from destructive startup, inspect storage paths, and record indefinite retention across development restarts as unmet until `flyway.clean()` is removed and restart retention is verified.

### Architecture
```mermaid
graph LR
UI[Evidence UI] --> API[Workflow API]
API --> S[Transactional workflow service]
S --> A[Evidence association DAO]
S --> C[Correction history DAO]
S --> R[Job revision and audit]
```

# Testing

### Validation
- Add service, resource and PostgreSQL tests for role and organization boundaries, replacement chains, immutable originals, revision conflicts, exact retry, concurrent writes and rollback.
- Verify lifecycle reset retention for photos, waivers and history; check fresh final evidence after a new disposition and terminal rejection. Report UNDO-dependent scenarios as blocked if unavailable.
- Add frontend tests for history, authorization, reason validation, staging, conflict and uncertain retry; run focused suites, contract generation and relevant builds.
- Use only disposable isolated PostgreSQL infrastructure; record skipped checks and retention limitations in `tasks.md`.

# Delivery Steps

### ✓ Step 1: Implement correction persistence and transactional operation
Authorized corrections produce immutable, revision-protected history.
- Extend evidence persistence and table-focused DAOs with correction chain records and designation queries.
- Add transactional correction handling alongside `JobWorkflowApplicationService.resolveEvidence`, reusing staging, authorization, locking and audit patterns.
- Test permissions, chain integrity, concurrency, retries and rollback against unit and disposable PostgreSQL tests.

### ✓ Step 2: Expose correction history and workflow controls
Authorized users can inspect evidence history and submit a replacement photo with a reason.
- Update the OpenAPI contract and resource mappings; regenerate clients.
- Extend `EvidenceLinks.tsx` and `workflow.service.ts` with correction and history flows, staged upload recovery and stale-conflict handling.
- Add frontend and API tests for permitted and denied actions and recovery.

### ✓ Step 3: Verify retention and lifecycle boundaries
Reset retention and terminal locking are verified to the extent supported, with blockers recorded.
- Exercise existing resets, evidence and waiver history, closed jobs and disposition-specific final evidence in PostgreSQL tests.
- Verify post-UNDO correction only if the lifecycle operation exists; otherwise document the dependency on `Current 6.1b`.
- Preserve `MigratingPersistenceProvider` and its automatic clean; document that database history does not survive development startup and defer restart-retention verification until `flyway.clean()` is removed.
- Update `tasks.md` with actual results and leave Current 5.2c open if any required behavior remains blocked.