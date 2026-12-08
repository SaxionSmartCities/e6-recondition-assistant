---
sessionId: session-261208-192236-1u8w
---

# Requirements

### Overview & Goals
The objective is to reconcile the application code, persistence schema, API contracts, and task checklist with the updated authoritative documents, primarily:
1. `docs/design/workflow-model.md` (authoritative for job workflow behavior, transitions, and history).
2. `docs/requirements/Functional_Requirements.md` §17.4 (authoritative for layered configuration inheritance and override semantics).
3. `docs/requirements/User_Stories.md` (authoritative for MVP Must-have acceptance criteria).

### Scope
#### In Scope
- **Configuration Layering & Overrides (FR §17.4)**:
  - Enforce `MERGE` and `REPLACE` as the only supported override modes.
  - Implement complete section deletion when a type section with `REPLACE` contains no rules.
  - Allow overriding section `sortOrder` under `MERGE`.
  - Validate unique section `sortOrder` across the resolved workflow and unique rule `sortOrder` within each effective section.
- **Safety Enforcement & Immediate Stops (US-4.2, US-4.3)**:
  - Add `scrapOnFailure` flag (default `false`) and optional physical handling instructions to safety rules in DB, entity, OpenAPI spec, snapshots, and execution engine.
  - Directly transition a job to `SCRAPPED` (or `PENDING_EVIDENCE` if evidence is outstanding) when a safety gate fails with `scrapOnFailure = true`.
  - Retain and surface physical handling instructions across active failed outcomes and job states.
- **Escalation Review & Resume Reset (US-8.2)**:
  - Align `RESUME` on escalated jobs with the authoritative two-way reset: clear single rule outcome for rule/review escalations, or reset cursor to the first scored rule and clear subsequent outcomes for section-score escalations.
- **Repair Decisions & Operator Commands**:
  - Align repair decisions with `REPAIR_DONE` (reset outcomes/scores to `REPAIRED`), `HOLD`, and `SCRAP_DEVICE`.
  - Deprecate `HELP` in favor of `TECH_REVIEW`.
- **Project Documentation & Tracking Alignment**:
  - Reconcile `tasks.md` checklist and `development-plan.md` to link all modified tasks to user stories and plan items.

#### Out of Scope
- Features explicitly deferred beyond MVP: automatic eligibility trees, visual category galleries, dedicated finishing checklists, repeat-test comparison, and quality grading.
- External safety expert reviews (required before pilot/production, not during MVP development).

### User Stories
- **US-4.2 Enforce hard safety stops [M]**: Safety rule failure escalates when `scrapOnFailure` is `false`, or transitions to scrap disposition (`SCRAPPED` or `PENDING_EVIDENCE`) when `scrapOnFailure` is `true`.
- **US-4.3 Physical handling instructions [S]**: Display handling instructions immediately upon safety failure and keep them accessible during repair, review, and disposition.
- **US-8.2 Technician review [M]**: Review decisions (`RESUME`, `REPAIR`, `SCRAP_DEVICE`, `TERMINATE`) with mandatory justification; `RESUME` resets cursor to first scored rule for section-score escalations.
- **US-10.2 Job Closure & US-10.3 Job Reopening [M]**: Locking on completion/scrap, two-stage reopening (`UNDO` to `ON_HOLD`, then `RESUME` to `IN_PROGRESS`).
- **US-11.4 Layered Configuration Management [S] / FR §17.4**: Single family set per organization, `MERGE` and `REPLACE` override modes, section removal on empty replace, and order validation.

### Functional Requirements
- **FR-CONFIG-01**: `WorkflowSnapshotResolver` must reject override modes other than `MERGE` and `REPLACE`.
- **FR-CONFIG-02**: A type section with `REPLACE` and no rules removes the matching family section entirely from the resolved snapshot.
- **FR-CONFIG-03**: Section `sortOrder` under `MERGE` inherits from the family section unless explicitly overridden.
- **FR-CONFIG-04**: The resolver validates that all effective sections have distinct `sortOrder` values, and all rules within each section have distinct `sortOrder` values.
- **FR-SAFETY-01**: A safety rule defines `scrapOnFailure` (boolean, default false) and optional `handlingInstructions`.
- **FR-SAFETY-02**: Answering `FAIL` on a safety gate with `scrapOnFailure = true` triggers `EV_SCRAP`, moving the job to `PENDING_EVIDENCE` (if evidence is required) or `SCRAPPED`.
- **FR-LIFECYCLE-01**: A reviewer `RESUME` on a section-score escalated job resets the cursor to the first scored rule of that section and clears active outcomes for that rule and subsequent rules.
- **FR-LIFECYCLE-02**: A technician repair decision of `REPAIR_DONE` clears all active outcomes and scores, positions the cursor at the first rule, and transitions status to `REPAIRED`.
- **FR-TRACK-01**: All new and adjusted tasks in `tasks.md` link to their respective user story and development plan item.

# Technical Design

### Current Implementation
The current workflow execution and configuration components exhibit specific drift from authoritative documents:
- `WorkflowSnapshotResolver.java`: Retains logic for obsolete modes (`INHERIT`, `APPEND`, `LOCKED`). In `mergeRules()`, override `sortOrder` is ignored. `REPLACE` with empty rules retains an empty section instead of pruning it. Effective section and rule order uniqueness is not enforced.
- `Rule.java` & `V000__baseline.sql`: Missing `scrap_on_failure` and `handling_instructions`.
- `WorkflowExecution.java`:
  - `Rule` record lacks `scrapOnFailure`. Safety gate failures always transition to `Status.ESCALATED`.
  - `review()` with `Decision.RESUME` only removes the single outcome at the current cursor, failing to reset to the first scored rule when escalation was caused by a section score.
  - `RepairDecision` uses `COMPLETE` and `CANCEL` instead of `REPAIR_DONE` and `HOLD`.
  - Operator `Command` still includes `HELP` alongside `TECH_REVIEW`.

### Key Decisions
1. **Prune Override Modes to FR §17.4**:
   - Limit `OverrideModeType` to `MERGE` and `REPLACE`.
   - Pruning empty `REPLACE` sections directly in `resolveVersions()` ensures no ghost sections or scoring side effects exist in resolved snapshots.
2. **First Scored Rule Cursor Reset on Section-Score Resume**:
   - Store escalation cause (`RULE_FAILURE`, `SECTION_SCORE`, or `TECH_REVIEW`) in `WorkflowExecution.State`.
   - On `RESUME`, if caused by `SECTION_SCORE`, find the lowest rule index in that section where `rule.scored()` is true, set cursor there, clear outcomes from that index onward, and discard the section score.
3. **Safety Scrap Event Triggering**:
   - In `WorkflowExecution.answer()`, check `rule.scrapOnFailure()`. If true, call `disposition(state, outcomes, scores, Status.SCRAPPED, outstandingDispositionEvidence)`.
4. **Command and Decision Normalization**:
   - Normalize `RepairDecision` enum to `{REPAIR_DONE, HOLD, SCRAP_DEVICE}`.
   - Deprecate `HELP` in favor of `TECH_REVIEW` (which creates a review request).

### Proposed Changes
- **Backend Schema & Domain**:
  - Update `V000__baseline.sql` to add `scrap_on_failure BOOLEAN DEFAULT false NOT NULL` and `handling_instructions TEXT` to `rule`.
  - Update `Rule.java`, `RuleMapper.java`, `RuleWriteMapper.java`.
  - Update `WorkflowSnapshot.Rule` to include `scrapOnFailure` and `handlingInstructions`.
- **Workflow Engine**:
  - Update `WorkflowExecution.java` and `WorkflowRehydration.java` for `scrapOnFailure`, section-score `RESUME` resets, and `REPAIR_DONE`.
- **Resolver**:
  - Update `WorkflowSnapshotResolver.java` to prune obsolete modes, support `sortOrder` in `MERGE`, prune empty `REPLACE` sections, and validate order uniqueness.
- **API Spec & Generated Clients**:
  - Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml`.
  - Regenerate backend OpenAPI interfaces and frontend API client.
- **Frontend & Documentation**:
  - Update `WorkflowStepView.tsx` to display physical handling instructions and remove `HELP`.
  - Update `tasks.md` and `development-plan.md`.

### Architecture Diagram
```mermaid
graph TD
    A[Configuration Versions: Family & Type] -->|Resolve MERGE / REPLACE §17.4| B[WorkflowSnapshotResolver]
    B -->|Immutable Pinned Snapshot| C[WorkflowExecution State Engine]
    C -->|Rule Answer: FAIL & scrapOnFailure=true| D{Evidence Outstanding?}
    D -->|Yes| E[PENDING_EVIDENCE: SCRAPPED]
    D -->|No| F[SCRAPPED]
    C -->|Rule Answer: FAIL & scrapOnFailure=false| G[ESCALATED: Safety Review]
    C -->|Section Score Below Cutoff| H[ESCALATED: Score Review]
    H -->|Reviewer RESUME| I[Reset to 1st Scored Rule & Clear Outcomes]
    G -->|Reviewer RESUME| J[Clear Current Rule Outcome & Keep Cursor]
    C -->|Technician REPAIR_DONE| K[Reset All Outcomes & Return to Start: REPAIRED]
```

### Risks
- **Baseline Migration Changes**: Modifying `V000__baseline.sql` requires verification that all existing persistence tests and Flyway bootstraps succeed.
- **Breaking API Changes**: Renaming repair decisions and removing `HELP` requires coordinated updates across backend resource endpoints and frontend UI callers.

# Testing

### Validation Approach
Verification relies on existing automated Gradle checks and targeted integration suites:
- `:app-server:test`: runs JUnit 5 unit tests, resolver suites, and PostgreSQL integration tests for persistence and concurrency.
- `:app-frontend:npmTest`: runs Vitest test suites for workflow navigation, review interfaces, and dashboard pages.
- Quality tasks: `./gradlew spotlessCheck checkstyleMain checkstyleTest spotbugsMain`.

### Key Scenarios
1. **Configuration Resolution**:
   - Type section with `REPLACE` and empty rules removes family section completely.
   - Type section with `MERGE` overrides family section `sortOrder` when specified.
   - Type section with duplicate `sortOrder` or duplicate rule `sortOrder` throws `IllegalArgumentException`.
   - Reject configurations using `INHERIT`, `APPEND`, or `LOCKED`.
2. **Safety Enforcement**:
   - Answering `FAIL` on a safety gate with `scrapOnFailure = true` moves state to `SCRAPPED` (or `PENDING_EVIDENCE` when evidence is required).
   - Answering `FAIL` on a safety gate with `scrapOnFailure = false` moves state to `ESCALATED`.
   - Handling instructions remain present in state and workflow read response.
3. **Escalation Resolution**:
   - `RESUME` after single-rule failure clears only the current rule's outcome and preserves cursor.
   - `RESUME` after section-score failure resets cursor to the first scored rule, clears active outcomes from that rule onward, and discards section score.
4. **Repair Lifecycle**:
   - `REPAIR_DONE` resets cursor to section 0 rule 0, clears all outcomes and scores, and sets status to `REPAIRED`.
   - `HOLD` suspends repair without changing cursor or outcomes.
5. **Reopening (`UNDO`)**:
   - Authorized technician `UNDO` reopens `COMPLETED` or `SCRAPPED` job to `ON_HOLD`, clearing final disposition and current rule outcome.

### Edge Cases
- Section containing only unscored rules or empty sections.
- Safety gate failure in a section preceded by passed inspection rules.
- Review resume on section where the first scored rule is at index > 0 (following safety gates).

# Delivery Steps

### ✓ Step 1: Reconcile layered configuration resolution and API contracts with §17.4
`WorkflowSnapshotResolver` and the OpenAPI configuration contracts strictly adhere to Functional Requirements §17.4, supporting only `MERGE` and `REPLACE` with section deletion and sort order validation.

- Update `WorkflowSnapshotResolver.java` to disallow `INHERIT`, `APPEND`, and `LOCKED`, retaining only `MERGE` and `REPLACE`.
- Implement section deletion in `WorkflowSnapshotResolver` when a type section with `REPLACE` contains no rules, stripping the matching family section and its scoring settings.
- Support inheriting or overriding section `sortOrder` under `MERGE` overrides in `mergeRules()`.
- Add validation to reject duplicate effective section `sortOrder` across the resolved workflow and duplicate rule `sortOrder` within effective sections.
- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml` (`OverrideMode` enum and section schemas) to reflect supported modes, regenerate API models, and update `ConfigurationSection.java` entity and mappers.
- Add focused resolver unit tests in `WorkflowSnapshotResolverTest.java` verifying section deletion, sort overriding, and sort order uniqueness.

### ✓ Step 2: Implement safety gate scrap enforcement and handling instructions
Safety gates support configurable hard stops via `scrapOnFailure` and physical handling instructions across the database, domain entities, workflow snapshots, and execution engine.

- Add `scrap_on_failure` and `handling_instructions` columns to table `rule` in `app-server/src/main/resources/db/migration/V000__baseline.sql`.
- Update `nl.saxion.e6.recondition.domain.entity.Rule` with `scrapOnFailure` (boolean, default false) and `handlingInstructions` (string) fields and accessors.
- Update `reconditioner-api-v1.yaml` for `Rule` and rule creation/update models; update `RuleMapper.java` and `RuleWriteMapper.java`.
- Update `WorkflowSnapshot.Rule` and `WorkflowExecution.Rule` records to include `scrapOnFailure` and `handlingInstructions`.
- Update `WorkflowExecution.answer()`: when a safety gate fails with `scrapOnFailure = true`, trigger `EV_SCRAP` transition to `SCRAPPED` (or `PENDING_EVIDENCE` if evidence is outstanding) instead of `ESCALATED`.
- Update `WorkflowRehydration.java` to map `scrapOnFailure` and handling instructions into execution rules and verify with tests in `WorkflowExecutionTest.java` and `JobWorkflowApplicationServiceTest.java`.

### ✓ Step 3: Reconcile escalation resume and repair lifecycle state transitions
Escalation resume resets and repair lifecycle transitions conform to the authoritative workflow model, eliminating loop re-escalations and normalizing commands.

- Update `WorkflowExecution.State` and `WorkflowExecution.review()` to record escalation causes and implement the two-way `RESUME` reset logic:
  - For single-rule failures or operator `TECH_REVIEW`, clear the current rule's active outcome and retain the cursor.
  - For section-score escalations, reset the cursor to the first scored rule in the section, clear active outcomes from that rule onward, and discard the section score.
- Update `WorkflowExecution.RepairDecision` enum and API schemas to use `REPAIR_DONE`, `HOLD`, and `SCRAP_DEVICE` (replacing `COMPLETE` and `CANCEL`), ensuring `REPAIR_DONE` clears all active outcomes and section scores and returns the cursor to the first rule.
- Deprecate/remove `HELP` command from `WorkflowExecution.Command`, `reconditioner-api-v1.yaml`, and `WorkflowJobsResource.java`, standardizing operator assistance on `TECH_REVIEW`.
- Validate the two-stage `UNDO` and `RESUME` job reopening protocol across `WorkflowExecution` and `JobWorkflowApplicationService.java`.
- Update and extend unit and PostgreSQL integration tests in `WorkflowExecutionTest.java` and `JobWorkflowApplicationServicePostgresTest.java`.

### ✓ Step 4: Update frontend workflows, documentation, and tasks checklist
The React frontend displays handling instructions and updated review/command options, while `tasks.md` and `development-plan.md` reflect the reconciled backlog linked to user stories.

- Update frontend generated client (`app-frontend/src/api/`) from the reconciled OpenAPI specification.
- Update `WorkflowStepView.tsx` and review modals to display physical handling instructions on failed safety rules and remove the obsolete `HELP` button in favor of `TECH_REVIEW`.
- Update technician repair actions in the UI to offer `REPAIR_DONE`, `HOLD`, and `SCRAP_DEVICE`.
- Update `tasks.md` to reconcile current task descriptions, adding concrete tasks for `scrapOnFailure`, section-score resume reset, and §17.4 resolution, linking each to applicable user stories (`US-4.2`, `US-4.3`, `US-8.2`, `US-11.4`) and development plan items.
- Update `development-plan.md` to reconcile Iteration 2 and Iteration 4 descriptions with the authoritative workflow model.
- Run frontend Vitest tests and root Gradle quality verification (`:app-frontend:npmTest`, `:app-server:test`, `spotlessCheck`).