---
sessionId: session-261205-000432-1bzl
---

# Requirements

### Scope
Implement Current 4.1b for new-model escalated jobs: same-organization technicians, supervisors and administrators can record a justified `RESUME`, `REPAIR`, `SCRAP_DEVICE` or `TERMINATE` decision. Both priorities have identical decision permissions. Close the active escalation while retaining its priority, decision, actor and justification in history.

- `RESUME` moves to `ON_HOLD`, keeps the cursor, invalidates the current active outcome if present and discards the current section score; earlier outcomes remain.
- `REPAIR` moves to `IN_REPAIR`; `SCRAP_DEVICE` to `SCRAPPED` for supported evidence-free workflows; `TERMINATE` to `TERMINATED`.
- Require a nonblank justification, correct role and organization, an active escalation and the expected job revision. Reject stale, repeated or unauthorized decisions without changing state.
- Preserve the existing rejection of evidence-requiring configurations. Operator resume and safety-section reset, repair lifecycle, evidence gates and the review UI remain separate tasks (5.1a, 6.1a, 5.2b and 4.2b).

# Technical Design

### Approach
Extend the existing event-replay architecture rather than introducing an active-outcome projection. `WorkflowExecution` and `WorkflowRehydration` must apply ordered decisions and invalidations, including decisions following safety answers and operator commands, and validate lifecycle/cursor consistency. Preserve prior outcomes and escalation context in append-only history; clear current escalation priority on exit.

`JobWorkflowApplicationService` uses `JobAuthorization.access(true)`, organization-scoped `JobRevisionBoundary` locking and the existing transactional persistence/audit pattern. Commit job state, decision event, invalidation, revision and human audit together. Extend the existing failure orchestration so expected rejections do not mark a job failed. Preserve the existing fail-closed evidence boundary.

### Contract and files
- Add a dedicated review-decision operation to `app-server/src/main/api-spec/reconditioner-api-v1.yaml`: request carries `revision`, `decision` (`RESUME`, `REPAIR`, `SCRAP_DEVICE`, `TERMINATE`) and nonblank `justification`; return `WorkflowJobState`, with validation and conflict responses consistent with existing commands. Regenerate clients, never edit generated sources.
- Extend `resource/v1/WorkflowJobsResource.java`, `service/JobWorkflowApplicationService.java`, `service/JobWorkflowAnswerOrchestrator.java`, `service/JobWorkflowPersistence.java` and `domain/workflow/WorkflowExecution.java` / `WorkflowRehydration.java`.
- Extend workflow event persistence and the baseline schema as needed to retain decision details and occurrence-specific invalidations, using table-focused DAOs. Include the decision and justification in readable history and human audit; retain actor identity and original escalation priority.
- Update `tasks.md` Current 4.1b with evidence and mark complete only after its full scope and checks pass.

### Flow
```mermaid
graph LR
Reviewer --> Resource --> Service --> Authorization
Service --> Runtime
Runtime --> Events
Events --> Replay
Service --> Audit
```

### Constraints
Replay must correctly distinguish invalidated outcomes from historical answers and must not apply future operator-resume resets early. Do not silently relax evidence restrictions or grant cross-organization administrator mutation.

# Testing

### Validation
- Extend `WorkflowExecutionTest` and `WorkflowRehydrationTest` for both priorities, all four decisions, unanswered and failed current rules, invalidation and reload consistency.
- Extend service and resource/contract tests for role inheritance, cross-organization denial, blank justification, non-escalated jobs, stale revisions and duplicate submissions.
- Extend `JobWorkflowApplicationServicePostgresTest` and persistence tests to verify atomic state/event/audit writes, rollback, competing decisions, pinned snapshots and retained history.
- Run targeted backend tests, OpenAPI generation/validation, server WAR and frontend build; record actual results in `tasks.md`.

# Delivery Steps

### ✓ Step 1: Implement review decisions in workflow replay
The workflow model can apply and reconstruct all four review decisions.
- Extend domain execution and rehydration with decision transitions and occurrence-aware invalidation.
- Preserve prior answers, priorities and current cursor while clearing active escalation state.
- Add focused domain tests for both priorities and reload behavior.

### ✓ Step 2: Persist authorized decisions atomically
An authorized reviewer can commit a justified decision with durable history and revision protection.
- Extend workflow event storage, DAO access and replay for decision details and invalidations.
- Add same-organization reviewer authorization, job locking, revision checks and atomic human audit in the existing application service.
- Extend failure handling and PostgreSQL tests for rollback, races and expected rejections.

### ✓ Step 3: Expose review decisions through the workflow API
Clients can submit review decisions and read their recorded history through the generated workflow contract.
- Update the OpenAPI specification and `WorkflowJobsResource`, then regenerate clients.
- Add resource and contract tests covering validation and conflict responses.
- Run targeted checks and update Current 4.1b in `tasks.md` with verified evidence.