---
sessionId: session-261205-125940-1rn7
---

# Requirements

### Outcome
Complete and verify Current 3.4b: operators can request urgent assistance (`HELP`) or normal-priority technician review (`TECH_REVIEW`) instead of guessing an answer. Both commands are separate from answers and available only for an in-progress job with a valid cursor.

Show the returned escalated status and priority, prevent competing submissions, and handle stale or uncertain results without assuming success. Review decisions and the broader review interface remain outside this task.

# Technical Design

### Existing implementation and changes
`app-frontend/src/pages/workflow/WorkflowPage.tsx` already renders both controls, sends the current revision and cursor through `workflowService.command`, and blocks conflicting or uncertain submissions. Preserve this established flow and backend authorization; refine its user-facing guidance and error wording where necessary for commands, without adding API or lifecycle behavior.

`WorkflowExecution` maps both commands to `ESCALATED`, with `URGENT` and `NORMAL` respectively. Correct `app-frontend/src/pages/workflow/WorkflowPage.test.tsx`: its existing review fixture incorrectly returns `TECH_REVIEW` as a lifecycle and uses the safety-priority field for assistance. Test the actual `escalationPriority` response and localized guidance using the existing English and Dutch translation files.

Update `tasks.md` Current 3.4b with evidence and mark it complete only when its scope and relevant checks pass; preserve its existing plan and story links.

# Testing

### Validation
Use frontend Vitest and build checks. Verify both commands send the exact revision and cursor without an answer, show the actual escalated priority and guidance, and remain unavailable during blocked, busy, invalid-cursor and non-progress states. Cover stale rejection, network/server uncertainty and reload reconciliation, including a returned escalated state; verify English and Dutch labels. Reuse existing backend command tests as appropriate and avoid claiming deployed end-to-end verification without evidence.

# Delivery Steps

### ✓ Step 1: Align assistance controls and operator feedback
Operators can request assistance or review through the existing guarded workflow controls.

- Inspect and retain the existing command flow in `WorkflowPage.tsx` and `workflow.service.ts`.
- Refine command-specific wording and localized guidance as needed without changing backend semantics.
- Verify separate controls, supported state, and submission locking with focused frontend tests.

### ✓ Step 2: Verify escalation responses and recovery
Assistance and review outcomes are verified against the actual backend contract and recorded in the checklist.

- Correct `WorkflowPage.test.tsx` fixtures to use `ESCALATED` and `escalationPriority` for both commands.
- Test priority guidance, stale and uncertain requests, reload reconciliation, and localized labels.
- Run relevant frontend tests and build, and consult existing backend command tests.
- Record passing evidence in `tasks.md` and complete Current 3.4b only if its acceptance scope is met.