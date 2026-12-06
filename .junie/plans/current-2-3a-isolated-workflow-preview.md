---
sessionId: session-261206-102422-18gb
---

# Requirements

### Scope
Provide supervisors and administrators acting as supervisors an explicitly labeled, interactive full-workflow simulation for their own organization, using the existing draft-per-set selection and a consistently pinned snapshot. Show simulated completion, scrap and escalation without creating operational jobs, devices, history or escalations, or affecting operational lists and statistics.

This plan proposes browser-held simulation history and server-side replay as the default; the architecture choice was not confirmed. Preview progress is session-local and can be lost when the page closes. Library copying and operational workflow features remain separate. Do not claim full-workflow completion where unsupported evidence or lifecycle behavior prevents it; record any concrete blocker in `tasks.md`.

# Technical Design

### Existing foundation
`DeviceTypesResource.createPreviewSnapshot` authorizes an organization-local preview and `WorkflowSnapshotResolver.previewAndPersist` selects and pins the validated snapshot. `WorkflowExecution` and `WorkflowRehydration` implement the existing Java workflow core; `JobWorkflowApplicationService` additionally performs operational persistence and must not be used for preview mutations. `WorkflowPage.tsx` is bound to operational job endpoints, while `EffectiveConfigurationPage.tsx` provides a configuration-oriented entry point.

### Proposed design
Use a dedicated preview API and service that replay bounded browser-held events against the pinned snapshot through the existing domain engine, never invoking operational job, audit, device or escalation write paths. Revalidate identity, role and organization on every request. Bind snapshot provenance and organization to a tamper-resistant preview token; never trust an arbitrary snapshot ID, raw snapshot or client-provided outcome state as authorization. Specify signing-key configuration and token expiry, fail closed when unavailable, and retain the pinned snapshot even when drafts or publications change. Reuse shared domain behavior rather than duplicating workflow rules; explicitly handle or surface unsupported evidence and lifecycle paths instead of pretending they succeeded. Define request limits, stale/invalid event handling and predictable errors.

Add a dedicated labeled React preview entry point and simulation screen; share presentation with `WorkflowPage.tsx` where practical without connecting preview controls to operational APIs. Show source versions, current rule, responses, simulated statuses and clear error/restart behavior. Update the OpenAPI source and generate clients rather than editing generated code.

### File structure
- `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, `resource/v1/DeviceTypesResource.java` and new preview resource/service: contract, authorization and isolated replay.
- `domain/workflow/WorkflowExecution.java`, `WorkflowRehydration.java` and `WorkflowSnapshotResolver.java`: reuse or extend shared execution and pinned selection where required; preserve operational behavior.
- `app-frontend/src/pages/configurations/`, `app-frontend/src/pages/workflow/`, frontend services, routing and locale files: entry, labeled simulation and shared presentation.
- `app-server/src/test/wildfly/` and backend/frontend tests: deployed HTTP and isolation evidence; `tasks.md`: linked results and any remaining blockers.

### Architecture
```mermaid
graph LR
 UI[Preview UI and events] --> API[Authorized preview API]
 API --> Resolver[Snapshot resolver]
 API --> Engine[Replay and workflow engine]
 Resolver --> Snapshots[Pinned snapshots]
 Engine --> UI
```

### Risk
The pure core explicitly excludes evidence in rehydration, and some lifecycle operations are still open tasks. Full parity must be verified against the authoritative workflow model; unsupported paths cannot be silently simulated as successful.

# Testing

### Validation
- Exercise authorized own-organization preview, rejected cross-organization or unauthorized access, tampered or expired tokens, malformed and oversized histories, and stale events.
- Verify draft/published selection, immutable source contents and stable replay after edits or publication, including a selection/publication race.
- Test real rule progression and simulated completion, scrap and escalation; test every supported command and explicitly expose unsupported paths.
- Compare operational job, device, history, escalation, list and statistics state before and after preview, including failures and retries. Run focused PostgreSQL tests, React tests, contract generation and builds.
- Verify a successful authorized preview through deployed WildFly HTTP with disposable PostgreSQL and signed identity, including isolation readback. Record exact results and skipped or blocked scenarios.

# Delivery Steps

### ✓ Step 1: Implement isolated preview execution
An authorized preview API replays a pinned snapshot without operational workflow writes.

- Define a typed preview contract and a tamper-resistant organization-bound snapshot token with bounded event replay.
- Reuse the selection gate and Java workflow engine in a dedicated service; validate event ordering and authorization on every request.
- Add backend unit and PostgreSQL tests for selection stability, simulation outcomes, security, failure handling and absence of operational side effects.

### ✓ Step 2: Connect labeled simulation UI
Authorized users can launch and interact with a visibly separate preview.

- Add a configuration entry point and preview screen using generated client types, with source provenance and simulated outcomes.
- Reuse existing workflow presentation where safe while keeping operational job calls separate.
- Add frontend tests for progression, errors, labeling, access and unsupported behavior.

### ✓ Step 3: Verify deployed preview isolation
A deployed HTTP scenario demonstrates successful preview and its operational isolation.

- Extend the WildFly test harness to exercise authenticated preview creation and replay against disposable PostgreSQL.
- Verify independent database readback and configuration-change snapshot stability; run relevant regressions and builds.
- Record evidence in `tasks.md`; mark Current 2.3a complete only when its full stated scope passes, otherwise document the precise remaining blocker.