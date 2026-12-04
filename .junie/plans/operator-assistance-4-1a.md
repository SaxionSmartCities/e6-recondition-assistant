---
sessionId: session-261204-232332-3qz2
---

# Requirements

### Scope
Implement Current 4.1a as a backend/API slice: the assigned operator can request `HELP` (urgent) or `TECH_REVIEW` (normal) while a job is `IN_PROGRESS`, in any phase. Both block the job in `ESCALATED` without answering or advancing the current rule. Preserve the command, actor and priority in history and expose the current escalation priority on reload.

Reject unauthorized, stale and invalid-status requests without changing the job. Review decisions, operator controls and the urgent technician list remain separate tasks (4.1b, 3.4b and 4.2b); consequently these escalations cannot yet be resolved through the new workflow.

# Technical Design

### Existing path
`WorkflowJobsResource` delegates answers through `JobWorkflowAnswerOrchestrator` to `JobWorkflowApplicationService`; `JobRevisionBoundary`, `JobAuthorization` and `JobWorkflowPersistence` enforce scoped locking, assignment and atomic event/state writes. `WorkflowExecution` handles answer-triggered escalations; `WorkflowRehydration` currently replays answers only. `result()` exposes only safety escalation priority.

### Changes
Extend the existing path rather than the legacy job actions. Add deterministic command transitions and replay ordered command/answer events, retaining cursor, outcomes and scores; validate event shapes and lifecycle consistency. Record an attributed audit transition and command-specific event, with priority recoverable from replay. Apply the existing guarded failure-recording pattern to unexpected command failures; expected rejections must not mark jobs failed. Return current priority for all escalation sources, while retaining the existing safety-specific field's meaning.

### Contract
Add `POST /workflow-jobs/{jobId}/commands` with `{revision, cursor, command}` where `command` is `HELP` or `TECH_REVIEW`; return `WorkflowJobState`. Require a matching revision and current cursor; malformed requests return 400, unauthorized requests 403 and stale or invalid-state commands 409. Add nullable `escalationPriority` (`NORMAL` or `URGENT`) to the state. An uncertain submission is reconciled by reloading; retrying the old revision cannot create another event.

### File structure
- Modify `domain/workflow/WorkflowExecution.java` and `WorkflowRehydration.java` and their tests.
- Modify `service/JobWorkflowApplicationService.java`, its orchestration and persistence integration, and corresponding unit/PostgreSQL tests.
- Modify `resource/v1/WorkflowJobsResource.java`, `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and resource tests; regenerate API clients.
- Update `tasks.md` only after relevant checks pass; retain its existing links and other unchecked tasks.

### Flow
```mermaid
graph LR
  Client --> Resource --> Orchestrator --> Service
  Service --> Authorization
  Service --> Runtime
  Runtime --> History
  Service --> Audit
```

# Testing

### Validation
- Test both commands at different rule types and phases, unchanged cursor/outcomes, ordered replay and reload of priority; retain safety and scoring escalation regressions.
- Test unauthorized users, cross-organization administrators, stale revision/cursor, repeated submissions and non-progress states; verify no extra events or answers.
- Use PostgreSQL integration tests for competing answer/command writes, atomic rollback of state/history/audit and guarded unexpected failures. Run focused backend tests, API generation and builds; record actual results in `tasks.md`.

# Delivery Steps

### ✓ Step 1: Implement replayable assistance transitions
The workflow model can replay both assistance commands without advancing the current rule.

- Extend `WorkflowExecution` and `WorkflowRehydration` to apply and validate ordered answer and command events.
- Preserve cursor and previous outcomes; derive the appropriate priority for both commands.
- Add domain tests for command behavior, replay and existing escalations.

### ✓ Step 2: Persist authorized assistance requests
An authorized request commits escalation, revision, command history and actor audit atomically.

- Extend `JobWorkflowApplicationService` and its orchestration using the existing organization lock, assignment and revision checks.
- Apply guarded failure recording and retain expected-rejection behavior.
- Add service and PostgreSQL tests for authorization, competing writes, rollback and reload.

### ✓ Step 3: Expose assistance through the workflow API
Clients can submit assistance commands and read the current escalation priority.

- Update the OpenAPI specification and `WorkflowJobsResource`; regenerate clients and validate error responses.
- Add resource and contract tests, run relevant builds and update Current 4.1a in `tasks.md` only with passing evidence.