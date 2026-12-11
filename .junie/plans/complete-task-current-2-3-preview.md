---
sessionId: session-261210-215256-x4jv
---

# Requirements

### Overview & Goals
Task **Current 2.3** ("Configuration UI boundary") and its subtask **Current 2.3a** ("Isolated draft preview") in `tasks.md` correspond to **[DP 2.5]** in `development-plan.md` and support **[US-11.4]** and **[US-5.1]**. The goal is to provide a labeled, authorized full-workflow preview in the React frontend that allows supervisors and administrators to preview draft and published workflow configurations end-to-end without creating operational jobs, devices, history, escalations, evidence records, or statistics.

### Current Status
Task Current 2.3 and 2.3a are currently marked **unchecked `[ ]`** in `tasks.md`.
While a substantial foundation was implemented during Iteration 2 (including `POST /device-types/{deviceTypeId}/workflow-previews`, `POST /workflow-previews/replay`, HMAC preview tokens via `PreviewTokenCodec`, and `WorkflowPreviewPage.tsx`), it was left incomplete because the core workflow engine at that time did not yet support the full repair lifecycle or evidence gating.

As documented in `tasks.md` under Current 2.3a and Current 6.3f:
- *Existing Evidence:* 606 backend tests and 234 frontend tests passed; WildFly 40 HTTP preview creation, replay, and pinned-snapshot checks passed against PostgreSQL; operational isolation readback verified 4 tables.
- *Recorded Blocker in `tasks.md`:* "full-workflow preview cannot support required or unknown evidence, evidence completion, repair completion or other unsupported lifecycle transitions in the current workflow core. Deployed isolation checks do not compare all operational table contents; the publication race uses a simulated publisher and resource-local transactions."

Now that Iterations 4, 5, and 6 have fully implemented repair lifecycles (`Current 4.1d`, `Current 6.1a`), evidence resolution and gating (`Current 5.2a`, `Current 5.2b`), and new-model configuration attributes (`Current 5.3b`), the workflow core can support these transitions. However, the preview replay engine and UI still contain hard-coded restrictions blocking them.

### Gap Analysis: What Remains to Be Done
1. **OpenAPI Contract Gaps (`reconditioner-api-v1.yaml`):**
   - `WorkflowPreviewEvent.decision` only allows `[RESUME, SCRAP_DEVICE, TERMINATE]`. `REPAIR` is missing.
   - `WorkflowPreviewEvent` lacks event types or fields for repair decisions (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`).
   - `WorkflowPreviewEvent` lacks simulated evidence events for resolving `PENDING_EVIDENCE` states.
   - `WorkflowPreviewState.status` and `intendedDisposition` lack `REPAIRED`.
2. **Backend Engine Gaps (`WorkflowPreviewReplay.java`, `WorkflowPreviewService.java`):**
   - `WorkflowPreviewReplay.replay()` explicitly rejects `history.evidenceEligibility() != FREE` and throws `IllegalArgumentException("Required or unknown evidence is unsupported")`.
   - `WorkflowPreviewReplay` explicitly throws `IllegalArgumentException("Repair lifecycle is unsupported")` when `review.decision() == Decision.REPAIR`.
   - `WorkflowPreviewReplay` lacks support for `WorkflowExecution.repairDecision(...)` and resuming from `Status.REPAIRED`.
   - `WorkflowPreviewState` does not surface active `handlingInstructions` or `scrapOnFailure`.
3. **Frontend UI Gaps (`WorkflowPreviewPage.tsx`):**
   - Renders a warning alert: *"Evidence and repair are not supported in this preview. Configurations requiring evidence cannot be simulated."*
   - Displays *"Repair decisions are not supported."* and omits the `REPAIR` review button.
   - Has no controls for repair decisions when `state.status === 'IN_REPAIR'`.
   - Has no `RESUME` action when `state.status === 'REPAIRED'`.
   - Has no simulation controls for attaching or waiving evidence when `state.status === 'PENDING_EVIDENCE'`.
   - Does not render `handlingInstructions` for safety gates.
4. **Verification & Operational Isolation Gaps:**
   - Operational isolation tests must verify that no records are created or modified across *all* operational tables (`workflow_job`, `job_event`, `evidence_item`, `evidence_history`, `evidence_correction`, `repair_action`, `escalation_event`).
   - Reconcile `tasks.md` to mark `Current 2.3` and `Current 2.3a` as completed `[x]`, update `Current 6.3f`, and log verification evidence.

### Scope
- **In Scope:**
  - OpenAPI specification updates for full-workflow preview simulation (repair, evidence resolution, and repaired status).
  - Backend `WorkflowPreviewReplay` and `WorkflowPreviewService` enhancements to support the full domain lifecycle without persistence side effects.
  - React `WorkflowPreviewPage.tsx` enhancements for repair review, repair decisions, simulated evidence completion, and handling instructions.
  - Comprehensive unit, integration, and PostgreSQL operational isolation tests.
  - English and Dutch localization updates.
  - Reconciling `tasks.md` for Current 2.3, Current 2.3a, and Current 6.3f.
- **Out of Scope:**
  - Real file uploads or persisting files in the storage root during preview (preview remains strictly in-memory/simulated).
  - Real job creation or mutations to live jobs.
  - Post-MVP deferred features (automatic eligibility checks, adaptive risk profiling, in-application approval workflows).

### User Stories
- **As a supervisor or administrator**, I want to simulate complete workflows—including technical review repair decisions, repair completion, handling instructions, and evidence gates—in the preview interface, **so that** I can thoroughly validate draft and published configurations before deploying them to operators.
- **As a supervisor**, I want the preview interface to be clearly labeled as a simulation and guarantee complete operational isolation, **so that** previewing configurations never impacts production jobs, queues, devices, audit records, or KPIs.

# Technical Design

### Current Implementation
- **REST Endpoints:**
  - `POST /device-types/{deviceTypeId}/workflow-previews`: Resolves the effective snapshot (using draft if available, else published) for the caller's organization via `WorkflowSnapshotResolver.previewAndPersist()` and returns a stateless signed token (`PreviewTokenCodec`), the snapshot, and the initial state.
  - `POST /workflow-previews/replay`: Replays an event array against the pinned snapshot using `WorkflowPreviewReplay.replay()`.
- **Replay Core (`WorkflowPreviewReplay.java`):**
  - Adapts `WorkflowSnapshot` to `WorkflowRehydration` and runs `WorkflowExecution.answer()`, `command()`, and `review()`.
  - Currently throws `IllegalArgumentException` on `review.decision() == Decision.REPAIR` and `history.evidenceEligibility() != FREE`.
- **UI (`WorkflowPreviewPage.tsx`):**
  - Provides a single-page simulation where events are tracked in React state and replayed on each interaction.
  - Disables repair and evidence simulation with static alerts.

### Key Decisions
1. **Stateless In-Memory Simulation for Advanced Lifecycles:**
   - *Chosen Approach:* Extend `WorkflowPreviewReplay` to simulate repair and evidence resolution entirely in-memory using existing pure domain methods in `WorkflowExecution` (`WorkflowExecution.review`, `repairDecision`, `command`, and disposition resolution).
   - *Rationale:* Preserves total operational isolation (zero writes to operational tables) while giving supervisors 100% fidelity with real workflow execution behavior.
2. **Simulated Evidence Resolution Events:**
   - *Chosen Approach:* Introduce a simulated `RESOLVE_EVIDENCE` preview event in `WorkflowPreviewEvent` (with simulated action: `ATTACH` or `WAIVE`). When state reaches `PENDING_EVIDENCE`, replaying this event transitions the preview state to its intended disposition (`COMPLETED` or `SCRAPPED`).
   - *Rationale:* Real photo uploads require S3/filesystem storage and database descriptors. In a preview, supervisors only need to verify that evidence gates trigger and can be cleared to reach completion or scrap.
3. **Direct Integration with Modern Domain Execution Attributes:**
   - *Chosen Approach:* Propagate `handlingInstructions`, `scrapOnFailure`, and `Status.REPAIRED` directly into `WorkflowPreviewState`.
   - *Rationale:* Ensures configuration authors see the exact safety guidance and scrap behavior authored in Current 5.3.

### Proposed Changes

#### 1. Backend REST & OpenAPI Contract (`app-server`)
- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml`:
  - `WorkflowPreviewEvent`:
    - Add `REPAIR` to `decision` enum.
    - Add `type: [ANSWER, COMMAND, REVIEW, REPAIR_DECISION, RESOLVE_EVIDENCE]`.
    - Add optional `repairDecision: [REPAIR_DONE, HOLD, SCRAP_DEVICE]`.
    - Add optional `evidenceAction: [ATTACH, WAIVE]`.
  - `WorkflowPreviewState`:
    - Add `REPAIRED` to `status` and `intendedDisposition`.
    - Add optional `handlingInstructions: string`.
- Update `WorkflowPreviewReplay.java`:
  - Add `Repair(WorkflowCursor cursor, WorkflowExecution.RepairDecision decision, String justification)` and `ResolveEvidence(WorkflowCursor cursor, boolean waived)` to `WorkflowPreviewReplay.Event`.
  - Allow `review.decision() == Decision.REPAIR`, calling `WorkflowExecution.review(...)` to enter `Status.IN_REPAIR`.
  - Handle `Repair` event: call `WorkflowExecution.repairDecision(...)`.
  - Handle `ResolveEvidence` event: transition from `Status.PENDING_EVIDENCE` to `state.intendedDisposition()`.
  - Support `Command.RESUME` from `Status.REPAIRED`.
  - Allow configurations with configured evidence requirements by supporting simulation.
- Update `WorkflowPreviewService.java`:
  - Map new incoming event types to `WorkflowPreviewReplay.Event`.
  - Surface `handlingInstructions` in returned `WorkflowPreviewState`.

#### 2. Frontend React Application (`app-frontend`)
- Update `WorkflowPreviewPage.tsx`:
  - Remove unsupported alerts for evidence and repair.
  - When `state.status === 'ESCALATED'`, include `REPAIR` in the review action buttons alongside `RESUME`, `SCRAP_DEVICE`, and `TERMINATE`.
  - When `state.status === 'IN_REPAIR'`, render repair controls:
    - Textarea for repair justification.
    - Action buttons: `Complete repair` (`REPAIR_DONE`), `Put on hold` (`HOLD`), and `Scrap device` (`SCRAP_DEVICE`).
  - When `state.status === 'REPAIRED'`, render a `Resume workflow` (`RESUME`) button that restarts the workflow from rule 1.
  - When `state.status === 'PENDING_EVIDENCE'`, render simulated evidence buttons:
    - `Simulate attach photo` and `Simulate waive requirement`.
  - Render physical handling instructions (`handlingInstructions`) whenever present on the active rule or triggered safety failure.
- Update `translation.json` (English & Dutch):
  - Add labels and descriptions for repair simulation, simulated evidence attachment, and handling instructions in the preview namespace.

### Architecture Diagram
```mermaid
graph TD
    UI[WorkflowPreviewPage React] -->|1. createWorkflowPreview| API[WorkflowPreviewsResource]
    API -->|2. previewAndPersist| Resolver[WorkflowSnapshotResolver]
    Resolver -->|3. Persist Pinned Payload| DB[(ConfigurationPayload)]
    API -->|4. Issue HMAC Token| Codec[PreviewTokenCodec]
    API -->|5. Initial State| UI

    UI -->|6. replayWorkflowPreview Events| API
    API -->|7. Verify Token & Org| Codec
    API -->|8. Stateless Replay| Engine[WorkflowPreviewReplay]
    Engine -->|9. Pure Domain Transitions| Core[WorkflowExecution]
    Core -->|Answer / Command / Review / Repair / Evidence| Engine
    Engine -->|10. Replayed Result| UI
    
    subgraph Operational Isolation Boundary
        Core -.->|NO WRITES| OpDB[(workflow_job / job_event / evidence)]
    end
```

### Risks & Mitigations
- **Risk:** Complex replay histories causing performance degradation during replay.
  - *Mitigation:* `WorkflowPreviewReplay.MAX_EVENTS = 1000` and `WorkflowPreviewSizeFilter` (1 MiB limit) are already enforced.
- **Risk:** Token tampering or cross-organization preview execution.
  - *Mitigation:* `PreviewTokenCodec` uses SHA-256 HMAC and verifies caller organization matching `identity.getRealUser().getOrganization()`.
- **Risk:** Accidental database mutations during preview.
  - *Mitigation:* `WorkflowPreviewReplay` only invokes pure domain functions on `WorkflowExecution`; operational repositories (`WorkflowJobDao`, `EvidenceDao`) are never injected into preview replay. Direct DB readback tests verify 0 rows added across all operational tables.

# Testing

### Validation Approach
Verification will follow the established project standards:
1. Pure unit tests for the replay engine and pure domain transitions.
2. PostgreSQL 17 integration tests verifying preview creation, token issuance, event replay, and operational table isolation.
3. React Vitest tests verifying the interactive preview experience, repair simulation, evidence simulation, and handling instructions.
4. Automated build and quality verification (`npmTest`, `npmBuild`, `war`, `spotlessCheck`, `checkstyleMain`, `checkstyleTest`, `spotbugsMain`).

### Key Scenarios
1. **End-to-End Linear Workflow Simulation:**
   - Start preview for a device type.
   - Answer inspection points with `PASS` / `FAIL`.
   - Verify score cutoffs and advancement across sections.
   - Simulate final disposition evidence and reach `COMPLETED`.
2. **Escalation & Repair Lifecycle Simulation:**
   - Trigger safety gate failure or technical review request (`Status.ESCALATED`).
   - Supervisor submits `REPAIR` decision with mandatory justification -> `Status.IN_REPAIR`.
   - Supervisor applies `REPAIR_DONE` decision with justification -> `Status.REPAIRED`.
   - Supervisor issues `RESUME` command -> restarts at rule 1 in `Status.IN_PROGRESS` with outcomes reset.
3. **Evidence Gate Simulation:**
   - Workflow reaches final disposition requiring evidence -> `Status.PENDING_EVIDENCE`.
   - Apply simulated `ATTACH` or `WAIVE` event -> transitions to `Status.COMPLETED` or `Status.SCRAPPED`.
4. **Safety Enforcement & Handling Instructions:**
   - Safety gate with `scrapOnFailure=true` immediately transitions to `Status.SCRAPPED` (or `PENDING_EVIDENCE`).
   - Active physical handling instructions (`handlingInstructions`) are displayed on screen during failure.
5. **Operational Isolation Verification:**
   - Snapshot table counts across all operational tables (`workflow_job`, `job_event`, `evidence_item`, `evidence_history`, `evidence_correction`, `repair_action`, `escalation_event`).
   - Run complete preview simulation sessions.
   - Assert all operational table counts and contents remain 100% identical.

### Edge Cases
- Invalid or stale cursor in preview replay (rejected with 400 Bad Request).
- Replay with missing justification on `REPAIR` or `SCRAP_DEVICE` review (rejected).
- Attempting repair decision when not in `IN_REPAIR` status (rejected).
- Attempting preview for an organization with no usable configuration (rejected with 404/422).
- Attempting cross-organization preview replay with a valid token from another organization (rejected with 403 Forbidden).

### Test Changes
- **Backend:**
  - `WorkflowPreviewReplayTest.java`: Add tests for `Decision.REPAIR`, `Repair` event (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`), `ResolveEvidence` event, and `RESUME` from `REPAIRED`.
  - `WorkflowPreviewServiceTest.java`: Mock tests for new preview event mapping.
  - `WorkflowPreviewServicePostgresTest.java`: Extend isolation tests to check all operational tables before and after full preview lifecycle execution.
- **Frontend:**
  - `WorkflowPreviewPage.test.tsx`: Test full simulation loop including escalation review to repair, repair completion, simulated evidence resolution, handling instructions, and restart.

# Delivery Steps

### ✓ Step 1: Extend preview contracts and backend stateless replay engine
Full-workflow lifecycle events (repair decisions, evidence resolution simulation) and updated status enumerations are supported in the OpenAPI contract, domain replay engine, and backend service without touching operational tables.

- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml` to include `REPAIR` in `WorkflowPreviewEvent.decision`, add `REPAIR_DECISION` and `RESOLVE_EVIDENCE` event types with `repairDecision` field (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`), and add `REPAIRED` to `WorkflowPreviewState.status` and `intendedDisposition`.
- Extend `WorkflowPreviewReplay.java` to support `Decision.REPAIR` in review, implement `Repair` and `ResolveEvidence` simulated events, support `RESUME` from `Status.REPAIRED`, and remove the blanket `EvidenceEligibility.FREE` restriction to allow configurations with configured evidence requirements.
- Update `WorkflowPreviewService.java` to deserialize and route the new preview events, surface `handlingInstructions` and `scrapOnFailure` outcomes in `WorkflowPreviewState`, and maintain strict caller-organization authorization.
- Add comprehensive backend unit and PostgreSQL integration tests in `WorkflowPreviewReplayTest.java`, `WorkflowPreviewServiceTest.java`, and `WorkflowPreviewServicePostgresTest.java` verifying complete simulation paths and table isolation.

### ✓ Step 2: Implement full-workflow simulation and lifecycle controls in React preview UI
The React workflow preview interface enables supervisors to preview and simulate all workflow paths (including technical repair, reopening from repaired state, evidence requirements, handling instructions, and safety scrap gates) with clear simulation labeling.

- Update `WorkflowPreviewPage.tsx` to handle `IN_REPAIR`, `REPAIRED`, and `PENDING_EVIDENCE` states, replacing the static unsupported alert with active simulation controls.
- Add repair decision controls (`REPAIR_DONE`, `HOLD`, `SCRAP_DEVICE`) with required justification when in `IN_REPAIR`, and provide a `RESUME` button when in `REPAIRED` to restart the workflow from the beginning.
- Add simulated evidence resolution actions (`Simulate Attach Evidence`, `Simulate Waive Requirement`) when state is `PENDING_EVIDENCE` to verify disposition gates without real file uploads.
- Surface active physical handling instructions (`handlingInstructions`) and direct scrap notifications (`scrapOnFailure`) in the preview UI.
- Update i18n translation bundles in `app-frontend/public/locales/en/translation.json` and `nl/translation.json` with user-friendly preview strings.
- Add frontend unit and component tests in `WorkflowPreviewPage.test.tsx` verifying interactive repair, evidence simulation, and handling instructions rendering.

### ✓ Step 3: Operational isolation verification, regression testing, and task tracking reconciliation
All operational tables and statistics are verified to remain completely unaffected by preview runs, and tasks.md is reconciled with complete verification evidence.

- Run PostgreSQL 17 isolation tests comparing pre- and post-simulation row counts and data across all operational tables (`workflow_job`, `job_event`, `evidence_item`, `evidence_history`, `evidence_correction`, `repair_action`, `escalation_event`).
- Execute full backend test suite (`:app-server:test`), frontend test suite (`:app-frontend:npmTest`), builds (`:app-frontend:npmBuild`, `:app-server:war`), and static code analysis checks (`spotlessCheck checkstyleMain checkstyleTest spotbugsMain`).
- Update `tasks.md` to check off `Current 2.3` and `Current 2.3a`, record detailed verification evidence, and reconcile non-blocking gap tracking under `Current 6.3f`.