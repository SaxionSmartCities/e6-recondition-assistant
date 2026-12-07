---
sessionId: session-261207-121730-t0sd
---

# Requirements

### Scope
- Finish Current 6.1b by verifying the existing termination and `UNDO` implementation, especially termination after repair completion; fix any demonstrated gaps.
- Allow justified termination of `REPAIRED` by an operator or higher in the job's organization without reassignment. Preserve history and evidence, reject stale or unauthorized mutations, and record the actor and transition atomically.
- Preserve the existing authorized `UNDO` behavior for completed and scrapped jobs, including subsequent operator reassignment and phase-dependent reset.
- Do not change development database cleaning or preview repair. Indefinite retention across development restarts remains a separate Current 5.2c blocker.

# Technical Design

### Existing implementation and approach
`WorkflowExecution.terminate` already accepts `REPAIRED`; `JobWorkflowApplicationService.terminate` permits an in-organization operator in that state, checks the revision and cursor, and writes via `JobWorkflowPersistence`. `WorkflowPage.tsx` exposes the action, but its termination test matrix omits `REPAIRED`. Keep the existing resource → orchestrator → transactional service → replay/persistence flow and make production changes only if targeted tests reveal a defect.

Extend the existing `WorkflowExecutionTest`, `WorkflowRehydrationTest`, `JobWorkflowApplicationServiceTest` and `JobWorkflowApplicationServicePostgresTest` patterns to exercise repair completion followed by termination, persisted event replay and audit. Verify permissions, empty justification, stale revision/cursor, rollback, preserved earlier evidence and no reassignment. Extend `WorkflowPage.test.tsx` for operator and technician visibility, submission and conflict recovery in `REPAIRED`. Re-run existing undo, evidence and lifecycle regression tests; preserve new-disposition evidence gating. Update `tasks.md` with actual passing evidence and mark 6.1b complete only if its checks pass; retain the distinct 5.2c restart limitation.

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
- Verify real repair completion → `REPAIRED` → termination with replay, same-organization unassigned operator and technician access, foreign-organization rejection, blank justification, stale revision and cursor, and rejection after termination.
- Use disposable PostgreSQL for event and audit attribution, atomic rollback, preserved history/evidence and unchanged assignment. Run existing undo, resume, correction and fresh final-evidence regression coverage.
- Verify the repaired-state UI action and conflict refresh, then run relevant backend and frontend tests and builds. Report any skipped tests or infrastructure blockers; do not claim restart retention.

# Delivery Steps

### ✓ Step 1: Verify termination after repair
Termination from `REPAIRED` is verified through the domain, service and durable history paths.
- Add focused repair-completion-to-termination tests using existing workflow and PostgreSQL test fixtures.
- Verify actor permissions, nonblank justification, revision and cursor conflicts, rollback, replay, evidence and unchanged assignment.
- Correct any identified defects in the existing transition or persistence flow and rerun affected tests.

### ✓ Step 2: Verify UI and close the checklist item
The repaired-state action and existing undo behavior have passing regression evidence.
- Extend `WorkflowPage.test.tsx` for repaired-state operator and technician actions, justification and conflict refresh; correct any demonstrated UI defect.
- Run relevant undo, resume, evidence, backend and frontend regression tests and builds.
- Record actual results in `tasks.md`; mark Current 6.1b complete only when supported, retaining the separate Current 5.2c restart-retention blocker.