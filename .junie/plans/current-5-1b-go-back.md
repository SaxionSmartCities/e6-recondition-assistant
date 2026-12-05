---
sessionId: session-261205-164353-hc6i
---

# Requirements

### Scope
Implement Current 5.1b for assigned operators on `IN_PROGRESS` jobs. Move back exactly one executable rule, including across empty sections; reject the first executable rule and disable the UI control there.

Invalidate active outcomes from the target onward and scores from the target section onward; retain earlier outcomes and scores, immutable history and any evidence. Revisited rules must be answered again under normal scoring and safety rules. Repeated GO_BACK commands have no fixed limit.

Evidence capture and other lifecycle features remain out of scope.

# Technical Design

### Approach
Extend the existing command flow rather than introducing a new subsystem. `WorkflowExecution` computes the preceding rule and clears affected in-memory outcomes and scores. `WorkflowRehydration` validates occurrence-aware invalidation identities and replays the command deterministically; `JobWorkflowPersistence` recognizes and stores its ordered event.

`JobWorkflowApplicationService.command` uses its existing organization-scoped lock, assigned-operator authorization, revision check and transaction to append the command, exact active invalidations and human audit, then update the cursor. Treat first-rule rejection as an expected rejection, not an application failure. Preserve pinned snapshots and do not touch evidence.

Extend `reconditioner-api-v1.yaml`'s `WorkflowCommandRequest.command` enum with `GO_BACK`, regenerate clients, and use `WorkflowJobsResource`'s existing command mapping. In `WorkflowPage.tsx`, determine eligibility from the pinned snapshot's ordered occurrence/rule identities, fail closed for malformed data, and reuse the existing command and uncertain-submission recovery flow. Add English and Dutch labels.

```mermaid
graph LR
UI[Workflow page] --> API[Workflow command resource]
API --> Service[Command service]
Service --> Engine[Execution and replay]
Service --> Store[Runtime events and audit]
```

Update `tasks.md` Current 5.1b with evidence and mark complete only after relevant checks pass; retain its existing links.

# Testing

### Validation
- Extend `WorkflowExecutionTest` and `WorkflowRehydrationTest` for same-section and cross-section navigation, empty sections, repeated commands, duplicate rule IDs in distinct occurrences, first-rule rejection, exact invalidations, scores, re-answering and safety escalation.
- Extend command, resource and replay tests to cover authorization, lifecycle, stale cursor/revision, expected rejection without failure recording, and corrupt invalidation history.
- Extend `JobWorkflowApplicationServicePostgresTest` to verify atomic state/history/audit, rollback, reload/replay and competing mutations on disposable PostgreSQL; check retained evidence where supported without implementing evidence capture.
- Extend `WorkflowPage.test.tsx` and service tests for first-rule disabling, successful navigation, localization, malformed snapshot and uncertain/stale submission recovery. Run focused tests, contract generation, backend WAR and frontend build; report infrastructure blockers or skipped tests.

# Delivery Steps

### ✓ Step 1: Implement occurrence-aware backward execution
The workflow engine can move back one executable rule and replay its invalidations.
- Extend `WorkflowExecution` to navigate across empty sections and invalidate the correct outcome and score ranges.
- Extend `WorkflowRehydration` to validate and replay exact occurrence-aware invalidations.
- Add domain tests for boundaries, repetition, recalculation and safety behavior.

### ✓ Step 2: Persist and expose the command
Authorized GO_BACK requests update the job and immutable history atomically.
- Extend `JobWorkflowApplicationService` and `JobWorkflowPersistence` using existing locks, revision checks, audit and event patterns.
- Add `GO_BACK` to the OpenAPI contract and regenerate clients; preserve expected-rejection handling.
- Verify service, resource, replay and disposable PostgreSQL concurrency and rollback scenarios.

### ✓ Step 3: Connect operator control and record evidence
The workflow page offers GO_BACK only when the current state permits it.
- Add a localized button using pinned snapshot ordering and existing submission recovery in `WorkflowPage.tsx`.
- Add frontend interaction and failure tests and run relevant builds and checks.
- Record passing evidence and update Current 5.1b in `tasks.md` only when its scope is verified.