---
sessionId: session-261122-165842-1gdd
---

# Requirements

### Goal
Address the first omission only: make each configured rule an individually submitted, immediately evaluated, recoverable action. Subsequent omissions remain separate tasks.

### Behavior
- Show rules in configured order; return the authoritative next action after each submission and recover it on refresh.
- Evaluate safety answers immediately: the example’s `LOCK_JOB` rules must stop progression on an affirmative answer.
- Preserve section-only actions such as intake photos and corrective actions; retain existing escalation and retest behavior without inventing an escalation protocol.
- Block real execution when a rule type or required risk action cannot be safely interpreted.

### Decisions to resolve before implementation
- Return a single current rule in each action.
- Block progression for affirmative safety responses with unsupported actions other than `LOCK_JOB`.
- Block completion of rules requiring evidence until durable evidence storage is available; define operator escalation separately.

# Technical Design

### Current state
`ReconditionerWorkflowImpl` advances whole sections; `StepSubmission` carries a map keyed by rule and `StepAction` exposes a list. The existing Temporal update in `ReconditionerWorkflow` is synchronous. `example-configuration.json` demonstrates multiple ordered safety, inspection, and approved-action rules. `RestApplication` already registers `JobsResource`.

### Design
Existing development jobs may be discarded or restarted; migration and backward compatibility with old API clients or workflow histories are out of scope. New executions must still replay deterministically and recover normally.

Extend the existing update/query flow with deterministic workflow-owned section and rule progress. Record accepted answers against their section, rule and attempt, evaluate each immediately, and advance only after the current rule is resolved; reconstruct the same action after replay or query. Retests and supervisor retries must explicitly reset or restore the relevant cursor without accidentally reusing an earlier answer. Preserve a distinct path for sections without rules and synthetic corrective actions.

Extend the API and common records to identify the current rule and its response; reject missing, extra, stale or mismatched rule submissions and submissions while locked. Provide idempotent retry and concurrency protection as prerequisites for safe rule progression, not as a general API hardening project. Define evidence reference handling without claiming an upload implementation. Keep workflow logic deterministic and I/O in activities; no version branch for old executions is required.

### Files
- `../../app-server/src/main/java/nl/saxion/e6/recondition/domain/workflow`: `StepAction`, `StepSubmission`, and workflow contracts.
- `workers/worker-reconditioner/src/main/java/nl/saxion/e6/reconditioner/workflow/ReconditionerWorkflowImpl.java` and its workflow tests.
- `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, `JobsResource.java`, and `JobService.java`; regenerate API clients as required.
- `app-frontend/src/services/jobs.service.ts`, `app-frontend/src/App.tsx`, and a focused workflow page/component under `app-frontend/src/pages/` for the execution flow.
- `tasks.md`: add or update linked checklist items following existing user-story and plan references.

### Flow
```mermaid
graph LR
 UI -->|rule response| API
 API -->|Temporal update| Workflow
 Workflow -->|next action or lock| API
 API --> UI
 UI -->|resume query| API
```

### Boundary
Configuration pinning, durable evidence upload, explicit operator escalation, supervisor authorization and full queue/status repair remain separate omissions. Where these are prerequisites, expose a blocked state rather than silently simulating success.

# Testing

Use `TestWorkflowEnvironment` with mocked activities and API/frontend tests. Cover ordered multi-rule sections, immediate safety lock, resume after partial progress, mismatched and duplicate requests, concurrent submissions, empty-rule actions, retest and supervisor retry. Verify replay and recovery of new per-rule workflow histories. Verify that missing evidence or unsupported rules fail visibly and that real execution never falls back to mock success.

# Delivery Steps

### ✓ Step 1: Implement authoritative per-rule workflow progression
The workflow persists and evaluates one current rule at a time.

- Extend common workflow records and `ReconditionerWorkflowImpl` with rule progress, answer validation, immediate safety evaluation, and deterministic retry and retest handling.
- Preserve section-only actions; restart or discard existing development executions instead of migrating them.
- Add in-memory Temporal workflow tests and replay coverage for new executions, progression, and safety.

### ✓ Step 2: Expose safe rule actions through the jobs API
The jobs API returns the authoritative current rule and accepts safe, retryable responses.

- Update the OpenAPI contract, generated models, `JobsResource`, and `JobService` for rule identity and update results.
- Implement idempotency and stale-submission protection required by the progression flow.
- Test API validation, concurrency, retries, and locked-state behavior.

### ✓ Step 3: Connect operator execution to rule progression
Operators can resume a job and respond to its current rule without client-side sequencing.

- Add the workflow route and focused execution UI using the real jobs service; render safety, inspection, and approved-action prompts from returned actions.
- Display loading, blocked, locked, completed, and error states; prevent duplicate submission and reload after uncertain outcomes.
- Add frontend tests for progression and failures; update linked entries in `tasks.md`.