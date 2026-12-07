---
sessionId: session-261207-121730-t0sd
---

# Requirements

### Scope
- Implement justified termination for available non-terminal states and authorized `UNDO` for `COMPLETED` and `SCRAPPED` jobs. Termination from `REPAIRED` remains blocked by Current 6.1a; keep Current 6.1b open until verified.
- `UNDO` requires an in-organization technician or higher, preserves cursor, earlier outcomes, scores and evidence, invalidates the current outcome and section score, and moves to `ON_HOLD`. Subsequent operator resume reassigns the job and applies the existing phase-dependent reset.
- Reject stale, unauthorized and invalid-state requests without modifying the job. Preserve history atomically; a later disposition must satisfy its own final-evidence requirement.
- Do not change development database cleaning or implement the repair lifecycle.

# Technical Design

### Approach
Extend the existing resource → orchestrator → transactional service → persistence flow. `WorkflowExecution` and `WorkflowRehydration` already implement commands, ordered replay and invalidation; `JobWorkflowApplicationService` uses job locks, revisions, authorization and atomic audit writes. Reuse these patterns for termination and undo, including replay of decision, actor, justification where required, and invalidation. Close active escalations and clear pending disposition on termination without deleting evidence or history. Require a nonblank justification for all termination paths, including the existing escalation review; do not impose an unspecified justification requirement on undo.

Use a new disposition event and its own evidence requirement for any subsequent completion or scrap; previously satisfied final requirements must not satisfy the new disposition. Preserve prior evidence and allow existing authorized correction flows once reopened. Continue to treat revision conflicts and invalid actions as expected rejections.

### File Structure
- Modify `app-server/src/main/java/nl/saxion/e6/recondition/domain/workflow/WorkflowExecution.java` and `WorkflowRehydration.java` for transitions and replay.
- Modify `service/JobWorkflowApplicationService.java`, `JobWorkflowAnswerOrchestrator.java`, `JobWorkflowPersistence.java` and related authorization, event/DAO and schema files as needed for atomic history, revisions and evidence handling.
- Modify `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and `resource/v1/WorkflowJobsResource.java`; regenerate API contracts rather than editing generated sources. Extend the existing revision/cursor command contract with `TERMINATE` and `UNDO`, and a termination justification, with validation conditional on command.
- Modify `app-frontend/src/pages/workflow/WorkflowPage.tsx`, workflow service and translations for eligible actions, justification, status instructions and conflict refresh.
- Update relevant backend and frontend tests and `tasks.md`, recording the `REPAIRED` dependency and retention limitation.

### Interaction
```mermaid
graph LR
 UI[Workflow page] --> API[Workflow resource]
 API --> Service[Transactional workflow service]
 Service --> Engine[Execution and replay]
 Service --> Store[Job events and evidence]
```

# Testing

### Validation
- Unit-test both undo states, absent current outcome, score invalidation, replay, subsequent resumption and re-evaluation; verify other terminal and non-terminal states reject undo.
- Test termination of available open states, required justification, assignment/role and organization permissions, escalation closure, pending evidence retention, and terminal rejection.
- Use disposable PostgreSQL integration tests for atomic history, competing revisions, rollback, preserved evidence and fresh final evidence after undo and a new disposition; test corrections after reopening.
- Test API validation and frontend action visibility, justification, instructions and stale-state refresh. Record `REPAIRED` verification as blocked and do not claim retention across development restarts while `flyway.clean()` remains.

# Delivery Steps

### ✓ Step 1: Implement undo transition and history
Eligible closed jobs can be reopened atomically without losing their history.
- Extend `WorkflowExecution` and `WorkflowRehydration` to reopen completed or scrapped jobs and replay current-rule invalidation and score reset.
- Extend transactional service and persistence paths with organization and technician authorization, revision checks, actor records and audit transitions.
- Verify undo permissions, replay, stale requests, rollback and phase-dependent operator resume.

### ✓ Step 2: Implement justified termination
Authorized users can terminate jobs in available non-terminal states with a recorded justification.
- Extend the command flow and existing escalation review in `JobWorkflowApplicationService` while preserving role, assignment and revision checks.
- Close any active escalation, retain pending evidence and historical records, and reject terminal or invalid requests.
- Test supported states and record the missing `REPAIRED` path as dependent on Current 6.1a.

### ✓ Step 3: Expose lifecycle actions and verify evidence
The workflow screen exposes the authorized actions and reopened jobs require fresh disposition evidence.
- Update the OpenAPI contract, regenerate clients, wire `WorkflowJobsResource` and the workflow UI, including justification and conflict refresh.
- Verify reopened-job corrections and disposition-specific evidence in backend integration and frontend tests.
- Update `tasks.md` with completed work and the repair and development-restart retention blockers.