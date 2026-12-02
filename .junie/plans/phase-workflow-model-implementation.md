---
sessionId: session-261130-161032-e0fm
---

# Requirements

### Goal
Implement the agreed workflow model incrementally, keeping jobs safe while unresolved policies are decided. Section names are the primary progress labels; status is separate and stopped jobs retain their section.

### Agreed direction
- Use `IN_PROGRESS`, `ESCALATED`, `SAFETY_STOP`, `ON_HOLD`, `COMPLETED`, `SCRAPPED`, `REJECTED` and `FAILED`; the last four are terminal. Remove obsolete statuses and `ROUTE_TECHNICIAN`, except retain `AWAITING_SUPERVISOR` temporarily for existing locks until hazard classification and review flows are agreed.
- A safety stop requires a technician or supervisor to attend and assist; escalation requires technician or supervisor follow-up and permits the operator to start another job. Hold explicitly pauses work and permits another job.
- Add `REJECT` to safety rule defaults; retain per-rule restrictions and pinned effective responses. For a safety-rule `HOLD`, reset to the beginning of that specific section occurrence.
- Support an optional per-rule locked-outcome message and show technician names from the job’s organization; do not imply assignment or automatic notification.

### Decision gates
Before implementing each affected behavior, agree and document who selects each response, whether it constrains review decisions, how hazards are identified across sections, how holds resume, and how correction/retest, evidence, rejection and review decisions work. Agree how the operator receives instructions and how shared and rule-specific messages combine. Until then preserve fail-closed behavior; candidate responses must not become executable buttons merely because they appear in a snapshot.

# Technical Design

### Current implementation and approach
`ReconditionerTransitions` is a pure transition engine; `JobService` persists its cursor, current action, history and idempotency results transactionally. Extend that engine for agreed transitions rather than introducing a separate policy subsystem. `DomainWorkflowConfigMapper` already pins rule responses; `Rule.outcomeOptionsFor` supplies defaults. Current locking always uses `AWAITING_SUPERVISOR`, and non-locking safety failures are rejected.

### Changes
- Align domain and OpenAPI status/decision contracts, persisted state, `JobService` summary and history handling, and `JobDao` closed-job filters. Keep status updates, cursor, revision, audit and idempotency consistent. `REJECTED` must count as closed.
- Carry the current section key and display name from the pinned `WorkflowSectionConfig` into job/step responses, including stops; use the cursor's section index rather than a key lookup because sections may repeat.
- Implement the agreed response transitions only after their decision gates are resolved. Validate role, job state, pinned allowed responses and safety preconditions on the server; do not infer safety classification from section type alone. Preserve the existing correction flow until its replacement is agreed.
- Persist and expose the nullable rule message through rule authoring, copying, configuration reads, snapshot mapping and locked prompts. Use an organization-scoped, authorized technician lookup, reusing existing user/organization patterns where suitable.
- Update workflow, queue and escalation UI to use server contracts, display status and section independently, and offer only server-authorized executable actions. Retain safe fallback for missing or unimplemented actions.
- Update `docs/design/workflow-model.md` consistently to say that either a technician or supervisor attends a safety stop, and distinguish proposed from implemented behavior. Maintain linked `tasks.md` entries using existing conventions.

### File structure
- Backend: `domain/JobStatus.java`, `domain/entity/Rule.java`, `domain/workflow/`, `service/ReconditionerTransitions.java`, `service/JobService.java`, `repository/JobDao.java`, configuration services and mappers, resource/security layers, API spec and existing Flyway scripts as needed.
- Frontend: `pages/workflow/WorkflowPage.tsx`, landing queue and `EscalationQuickActionModal.tsx`, job services and translations.
- Design and tracking: `docs/design/workflow-model.md`, `tasks.md`.

### Data flow
```mermaid
graph LR
UI --> JobsResource --> JobService
JobService --> Transitions
Transitions --> PinnedConfig
JobService --> JobHistory
JobsResource --> UI
```

### Constraints
Development databases are recreated; no legacy migration is assumed. Removing old enum values still requires updating all live code, fixtures, seed data and generated contracts consistently. Avoid modifying generated sources directly.

# Testing

- Add transition matrix tests for acceptable and supported unacceptable results, status restrictions, safety stops in different sections, repeated sections, and safety-hold cursor reset.
- Test transactional history, authorization and organization isolation, closed/open filtering, stale revisions, idempotency and terminal-state enforcement.
- Verify rule defaults, overrides, nullable message persistence/copying and pinned configuration behavior.
- Test frontend status/section rendering, permitted controls, technician lookup and unsupported-action fallback; run focused backend and frontend tests and builds as each slice lands.

# Delivery Steps

### ✓ Step 1: Align lifecycle and progress contracts
The application consistently represents the agreed job statuses and section progress.
- Update status and decision schemas, domain enums, persistence handling, filters and generated API mappings; temporarily retain `AWAITING_SUPERVISOR` and its existing lock behavior.
- Expose the pinned current section independently of status, including repeated-section and stopped-job cases.
- Update status displays, remove the unsupported technician-route option, and test lifecycle and queue behavior without inventing new outcome transitions.

### ✓ Step 2: Propagate rule defaults and lock messages
Rule configuration exposes the agreed safety defaults and optional locked-outcome message.
- Add safety `REJECT` to `Rule.outcomeOptionsFor` while preserving override validation.
- Carry the nullable message through persistence, draft copying, configuration APIs, snapshots and prompts.
- Test defaults, overrides, message persistence and snapshot isolation.

### ✓ Step 3: Implement review and safety-stop handoff
Agreed review and safety-stop flows connect operators with appropriate reviewers.
- Update the design to record that a technician or supervisor must attend a safety stop; document approved hazard classification, review authorization and resolution rules before implementing them.
- Extend transitions and `JobService` for `ESCALATED` and `SAFETY_STOP`, retaining the failed rule and section and recording review history.
- Add organization-scoped technician lookup and update operator and reviewer screens according to the agreed message and handoff policy; test authorization and isolation.

### ✓ Step 4: Implement explicit hold and terminal responses
Approved hold, scrap and rejection flows update job state and support operator handoff.
- Define actor permissions, resume conditions and evidence requirements before exposing actions.
- Implement `ON_HOLD`, safety-rule section-start reset, resumption and terminal `REJECTED` or `SCRAPPED` transitions with history and closed-job filtering.
- Connect authorized frontend actions and test repeated sections, cursor revisions, idempotency and terminal restrictions.

### ✓ Step 5: Complete outcome selection and correction flows
Approved outcome choices and correction workflows are enforced consistently by server and frontend.
- Agree selection scope, review-decision mapping, retry limits and failure fallback before implementation.
- Enforce effective pinned response subsets and server-side preconditions in `ReconditionerTransitions` and `JobService`.
- Update operator controls and tests for correction, retest and unsupported choices; synchronize the design and linked task checklist with completed behavior.