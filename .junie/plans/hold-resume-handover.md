---
sessionId: session-261205-155757-l8lm
---

# Requirements

### Scope
Implement Current 5.1a for new-model jobs: hold, resume and manual reassignment. `GO_BACK`, repair lifecycle and evidence capture remain separate tasks.

- An assigned operator or same-organization technician may hold an `IN_PROGRESS` job; any same-organization operator may resume an `ON_HOLD` job and becomes assigned.
- When the assigned operator changes organization, retain job ownership and require manual technician hold followed by operator resume; never transfer or reassign automatically. Cross-organization administrators remain read-only.
- On resume in a `SAFETY_CHECK` section, restart the current occurrence, invalidate its and later active outcomes and scores, and retain earlier results, history and evidence. In other phases preserve cursor and outcomes, regardless of rule type.
- Preserve the existing justified escalation-review resume to `ON_HOLD`; the subsequent operator resume applies these rules. Reject invalid status, permissions, cursor and stale revision without marking the job failed.

# Technical Design

### Approach
Extend `WorkflowCommandRequest` in `app-server/src/main/api-spec/reconditioner-api-v1.yaml` with `HOLD` and `RESUME`, retaining the existing revision and cursor contract; regenerate clients. Keep escalation-review `RESUME` distinct from operator resume. Repair-related resume remains under Current 6.1a.

`WorkflowExecution` and `WorkflowRehydration` will implement phase-aware transitions using the pinned `WorkflowSnapshot` section phase and occurrence identity. Record exact invalidations, discard affected derived scores and deterministically replay commands and subsequent answers. `JobWorkflowPersistence` currently reconstructs assistance event cursors from the final cursor; persist or otherwise derive the actual event-time cursor so earlier commands replay correctly after advancement, validating history and invalidations.

`JobWorkflowApplicationService`, `JobAuthorization`, `JobWorkflowPersistence`, and the relevant repository DAOs will apply command-specific permissions under the organization-scoped revision lock. Persist assignment, status, cursor, history, invalidations and actor audit atomically; retain snapshot and evidence. Stale and uncertain retries follow the existing reload-and-reconcile command contract, without duplicate mutations. Use existing guarded failure orchestration for unexpected failures.

`WorkflowJobsResource`, `workflow.service.ts` and `WorkflowPage.tsx` will expose and use the extended contract, with localized hold/resume controls based on status and available permissions, disabled during submissions; backend authorization remains authoritative. Display existing status instructions and recover uncertain or rejected submissions by reloading.

### Architecture
```mermaid
graph LR
 UI[WorkflowPage] --> API[WorkflowJobsResource]
 API --> Service[JobWorkflowApplicationService]
 Service --> Auth[JobAuthorization]
 Service --> Runtime[WorkflowExecution and replay]
 Service --> Persistence[JobWorkflowPersistence and DAOs]
```

### Risk
Event replay must handle a command at its original cursor rather than the final cursor, including assistance and escalation review followed by resumed progress. Verify occurrence identity even when section definitions repeat.

# Testing

### Validation
- Extend `WorkflowExecutionTest` and `WorkflowRehydrationTest` for both phase behaviors, repeated occurrences, empty sections, review-to-hold and post-resume replay.
- Extend `WorkflowCommandContractTest`, service and authorization tests for role inheritance, assignment, wrong organization, invalid status and stale cursor/revision.
- Use disposable PostgreSQL in `JobWorkflowApplicationServicePostgresTest` to verify organization-change manual handover, competing hold/resume/answer requests, atomic rollback, persisted assignment, audit, invalidations and replay after reload; report infrastructure blockers or skipped tests.
- Extend `WorkflowPage.test.tsx` and `workflow.service.test.ts` for controls, translations, status instructions, failures and uncertain submissions. Run targeted backend and frontend tests, contract generation/validation and builds.

# Delivery Steps

### ✓ Step 1: Implement phase-aware hold and resume runtime
The workflow runtime can hold and resume with deterministic occurrence-aware resets.

- Extend `WorkflowExecution` and `WorkflowRehydration` using pinned section phases and exact invalidation identities.
- Correct event-time cursor handling and replay in `JobWorkflowPersistence` and its DAOs, preserving prior assistance and review histories.
- Add domain and replay tests for safety and non-safety phases, repeated occurrences and resumed progression.

### ✓ Step 2: Secure and persist handover commands
Authorized hold and resume commands atomically update job assignment and workflow history.

- Extend the OpenAPI command contract and generated clients; connect `WorkflowJobsResource` and existing command orchestration.
- Apply operation-specific checks in `JobAuthorization` and `JobWorkflowApplicationService`, locking the original organization’s job and validating revision and cursor.
- Atomically persist assignment, status, cursor, invalidations and actor audit; keep existing evidence and review behavior.
- Add contract, service and disposable PostgreSQL tests for manual organization-change handover, concurrent requests, stale rejections and rollback.

### ✓ Step 3: Expose hold and resume in workflow UI
Operators and technicians can use appropriate hold and resume controls and recover safely from failures.

- Update `WorkflowPage.tsx`, `workflow.service.ts` and translations for lifecycle-appropriate controls and guidance.
- Prevent duplicate submissions and reload state after uncertain or stale requests.
- Add focused frontend tests, run relevant backend and frontend checks and builds, and update the Current 5.1a checklist with evidence only when its scope and checks pass.