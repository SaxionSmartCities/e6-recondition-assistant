---
sessionId: session-261207-132925-os7b
---

# Requirements

### Scope
Implement Current 6.1a using the authoritative workflow model. Physical repair is outside the application.

- An authorized organization-local technician, supervisor or administrator can record a justified repair completion, cancellation or unsuccessful-repair scrap decision while `IN_REPAIR`.
- Completion enters `REPAIRED`, resets to the first executable rule, invalidates all active outcomes and scores, and retains the pinned configuration, history and evidence. An organization-local operator can resume, become assigned and restart every rule.
- Cancellation enters `ON_HOLD`, invalidates the current outcome and section score only, retains evidence and history, and leaves subsequent operator resumption subject to existing phase-dependent reset rules.
- Unsuccessful repair follows the existing scrap evidence gate. Enable justified termination from `REPAIRED` as required by the workflow model and the dependency recorded under Current 6.1b.
- Reject unauthorized, invalid-status and stale mutations; show appropriate status instructions and recovery guidance.

# Technical Design

### Existing patterns and changes
`WorkflowExecution` implements transitions; `WorkflowRehydration` validates and replays append-only events. Extend both for repair decisions and `REPAIRED`, ensuring replay distinguishes repair decisions from escalation reviews, which currently require a priority. Preserve occurrence-aware invalidation records and the existing first-executable-rule selection.

Extend `JobWorkflowApplicationService`, `JobWorkflowPersistence`, `JobWorkflowEventDao` and `JobWorkflowAnswerOrchestrator` using the existing organization-scoped lock, revision, authorization, transactional audit and evidence-gate patterns. Persist justified repair decisions with actor and invalidations atomically; preserve retry and failure semantics. Check schema constraints and update the development baseline if needed. Extend operator resume and termination eligibility for `REPAIRED`.

Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml` and `resource/v1/WorkflowJobsResource.java` for repair decisions and history; regenerate clients. Update `app-frontend/src/pages/workflow/WorkflowPage.tsx`, its workflow service and translations to expose permitted decisions, justification, evidence capture, status guidance and conflict/uncertain-submission recovery. Keep existing preview limitations explicitly tracked rather than claiming full preview completion. Update `tasks.md` with linked evidence only after verification.

### Flow
```mermaid
graph LR
 UI[Workflow page] --> API[Workflow resource]
 API --> Service[Workflow application service]
 Service --> Core[Execution and replay]
 Service --> Store[Events and job state]
 Service --> Evidence[Evidence gate]
```

### Risk
Repair events lack escalation priority: represent and validate them distinctly rather than inventing a priority. Preserve all prior evidence and history, including on resets and failed transactions.

# Testing

### Validation
- Add core and replay tests for each repair decision, empty leading sections, repeated occurrences, invalidation and restart; reject malformed histories and wrong statuses.
- Exercise permissions, justifications, pinned snapshots, retention, scrap evidence gates, reassignment, termination from `REPAIRED`, stale requests and atomic rollback in service and resource tests.
- Use disposable PostgreSQL integration tests for concurrent decisions, revision conflicts, replay and persisted history/evidence; report infrastructure blockers or skipped tests.
- Add frontend tests for role/status-specific controls, evidence, status text, conflict and uncertain-response recovery. Run relevant backend tests, OpenAPI generation/validation, WAR and frontend tests/build.

# Delivery Steps

### ✓ Step 1: Implement repair transitions and replay
The workflow core can replay justified repair decisions and restart repaired jobs.
- Extend `WorkflowExecution` for completion, cancellation, scrap, repaired resume and termination.
- Extend `WorkflowRehydration` to validate repair events and occurrence-aware invalidations without escalation priority.
- Add focused transition and replay tests, including preserved history and empty sections.

### ✓ Step 2: Persist authorized repair decisions
Repair mutations are authorized, revision-protected and recorded atomically.
- Extend workflow services, persistence and event DAO using existing locking, actor, audit and failure-handling patterns.
- Apply the existing scrap evidence gate and preserve pinned snapshots and evidence.
- Update the OpenAPI contract and resource, regenerate clients, and test authorization, rollback, concurrent writes and PostgreSQL replay.

### ✓ Step 3: Connect repair controls and verify workflow
Operators and reviewers can complete the repair lifecycle through the workflow page.
- Add role- and status-specific justified decisions, evidence handling, repaired resume and termination controls with status guidance.
- Cover UI behavior and conflict recovery; run relevant contract, backend and frontend checks.
- Update linked checklist evidence, marking Current 6.1a complete only when its scope and checks pass.