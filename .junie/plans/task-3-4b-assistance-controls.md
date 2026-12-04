---
sessionId: session-261204-234634-5c2k
---

# Requirements

### Scope
Add separate operator controls for urgent assistance (`HELP`) and normal-priority review (`TECH_REVIEW`) on an in-progress workflow. These are commands, not answers, and must not require an answer selection.

Show the returned escalated state and priority, with guidance to seek a technician urgently for `HELP` and wait for review for `TECH_REVIEW`. Do not imply an in-app notification was sent. Review decisions and the organization-scoped urgent technician list remain task 4.2b/4.1b work; the missing list is a known limitation against the full workflow model.

# Technical Design

### Existing integration
`WorkflowPage.tsx` already renders server state and guards answer submissions with a revision, cursor, shared in-flight flag and reload-based uncertain-result recovery. `WorkflowJobsResource` and `reconditioner-api-v1.yaml` already provide `commandWorkflowJob`; no API or database change is needed.

### Changes
- Add a typed command method to `app-frontend/src/services/workflow.service.ts` using the generated client and `WorkflowCommandRequest` (`revision`, `cursor`, `command`).
- Add clearly labeled controls in `WorkflowPage.tsx` for a valid in-progress cursor, including when a rule is not answerable by the current UI. Use the same single-flight and blocked-state guards as answers; never send an answer as part of a command.
- Apply returned state directly; render the server's `escalationPriority` for all escalations, preserving existing safety-priority display without inventing a priority. Use English and Dutch translations for new text.
- On 409 or other rejection, block further mutation until reload. For network/5xx uncertainty, retain the submitted revision in session storage and keep both answer and command controls blocked until a reload observes a newer revision; do not automatically retry.
- Update `tasks.md` for 3.4b only after the scoped behavior and checks pass, retaining links and recording the separate urgent-list limitation.

### Flow
```mermaid
graph LR
  Page[Workflow page] --> Service[Workflow service]
  Service --> API[Existing command endpoint]
  API --> Page
```

# Testing

### Validation
Extend `workflow.service.test.ts` and `WorkflowPage.test.tsx`: verify both payloads and priorities, no answer required, disabled controls outside eligible state, duplicate/in-flight protection, stale rejection, uncertain network/5xx recovery across reloads, missing priority, and English/Dutch text. Confirm existing safety and answer tests still pass. Run frontend Vitest and build.

# Delivery Steps

### ✓ Step 1: Connect assistance commands to the existing API
The workflow service submits typed assistance commands through the existing generated client.

- Add the command facade in `app-frontend/src/services/workflow.service.ts`.
- Verify exact job ID, revision, cursor and command forwarding in service tests.

### ! Step 2: Add operator controls and safe recovery
Operators can request assistance or review without submitting an answer, and uncertain mutations remain blocked.

- Update `WorkflowPage.tsx` with separate HELP and TECH_REVIEW controls, shared in-flight protection and revision-aware reload recovery.
- Present returned escalation priority and appropriate handoff guidance using English and Dutch translations.
- Extend page tests for commands, eligibility, failures, recovery, priority and existing answer behavior.
- Run frontend tests and build; record completion and the separate urgent-list limitation in `tasks.md` when checks pass.