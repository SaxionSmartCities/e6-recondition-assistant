---
sessionId: session-261205-142140-f84x
---

# Requirements

### Scope
Implement Current 4.2b for new-model jobs: display status instructions on transition and reopen, and show organization technicians only for urgent escalations. Keep review decisions and later lifecycle and configuration-editor features outside this slice.

Configured instructions apply to `ON_HOLD`, `ESCALATED`, `IN_REPAIR`, `COMPLETED`, and `SCRAPPED`; organization values override global values per status. Otherwise show standard messages, including standard `FAILED` and `TERMINATED` messages and the exact `REPAIRED` message specified in `docs/design/workflow-model.md`. No acknowledgment is required or recorded. Display no technician list for `NORMAL` priority; contact occurs outside the application.

# Technical Design

### Approach
`ConfigurationVersion` already stores JSON metadata; define and validate a typed `statusInstructions` metadata entry for the five configurable statuses, preserving unrelated metadata and published-version immutability. Extend `WorkflowSnapshotResolver` and `WorkflowSnapshot` to merge and pin instructions at job start; absent or blank values fall back to standard messages. Expose the applicable pinned instruction through the existing authorized workflow-state response, without changing execution or scoring. Record the chosen per-status layering rule in the workflow model.

Add a separate job-scoped read endpoint in `reconditioner-api-v1.yaml` for the urgent technician list. Its resource delegates through the existing authorization/service/repository layers: verify job read access and urgent active escalation, then query active technicians in the job's creation-time organization, respecting inherited roles and existing identity records. Never accept an organization identifier from the caller. Return only the minimum display information, and do not reveal a list for normal or non-escalated jobs. Regenerate API clients rather than editing generated sources.

`WorkflowPage.tsx` and `workflow.service.ts` render instructions for the current authorized state, fetch the list only for urgent escalation, and show honest loading, empty and error states. Preserve existing controls and cross-organization administrator read-only behavior. Update `tasks.md` with evidence only after checks pass; keep the parent task open unless its broader scope is verified.

### Files
- `app-server/src/main/java/nl/saxion/e6/recondition/domain/workflow/WorkflowSnapshot.java` and `service/WorkflowSnapshotResolver.java`: pinned content and layer resolution.
- `service/ConfigurationWriteService.java`, configuration mapping and OpenAPI specification: validate and expose instruction configuration without adding an editor.
- Workflow resource/service, `JobAuthorization`, and user repository: authorized job state and job-scoped technician lookup.
- `app-frontend/src/pages/workflow/WorkflowPage.tsx`, `src/services/workflow.service.ts`, and translations: display and lookup.
- `docs/design/workflow-model.md` and `tasks.md`: record the decision and completion evidence.

### Architecture
```mermaid
graph LR
Config --> Resolver --> Snapshot --> JobState --> Screen
Screen --> TechnicianEndpoint --> Authorization --> UserRepository
```

### Risks
Existing snapshots may omit instructions; treat them as absent and use defaults. Technician role membership must follow verified persisted identity information without assuming unavailable live identity-provider data.

# Testing

### Validation
- Test metadata validation, global/organization precedence, missing values, immutable snapshot pinning and older snapshots.
- Test job-scoped technician lookup for urgent versus normal or non-escalated states, role inheritance, organization isolation, unauthorized callers and administrator read-only access.
- Test each status, exact repaired message, reopen and transition rendering, urgent-only lookup, empty/error states and no acknowledgment requirement in Vitest.
- Run focused backend and frontend tests, OpenAPI generation/validation, server WAR and frontend build; report any infrastructure limitations.

# Delivery Steps

### ✓ Step 1: Pin status instruction configuration
Jobs retain the applicable configured status instructions in their immutable snapshots.

- Define and validate the metadata contract and merge instructions per status in `WorkflowSnapshotResolver`.
- Extend `WorkflowSnapshot` and authorized job-state mapping with backward-compatible absent-value handling.
- Record the precedence decision in the workflow model and test configuration, pinning and fallback behavior.

### ✓ Step 2: Expose urgent technician lookup
Authorized clients can retrieve the job organization's technicians for an urgent escalation.

- Define the job-scoped OpenAPI operation and regenerate clients.
- Implement authorization, urgent-state verification and organization-scoped repository lookup.
- Test role inheritance, isolation, normal-priority exclusion and denied access.

### ✓ Step 3: Implement review status presentation
The workflow screen displays status guidance and urgent technician information without adding acknowledgment requirements.

- Connect `WorkflowPage.tsx` and `workflow.service.ts` to pinned instructions and the separate lookup.
- Add localized defaults and handle loading, empty and failure states.
- Run focused UI and backend checks and builds; update `tasks.md` with verified evidence.