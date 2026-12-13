---
sessionId: session-261212-190433-k2te
---

# Requirements

### Overview & Goals
During the transition from the historical workflow model (and earlier experiments with Temporal workers) to the authoritative internal workflow engine (`JobWorkflowApplicationService`, `JobWorkflowPersistence`, `WorkflowExecution`, `WorkflowSnapshot`), several obsolete artifacts remained in the repository. These include unused database tables, legacy entities, DAOs, dead endpoints, and local runtime binaries.

The goal of this task is to systematically remove all legacy workflow and Temporal remnants from the codebase, streamline the persistence schema in `V000__baseline.sql`, remove obsolete API endpoints from OpenAPI, and keep the repository clean, maintainable, and strictly aligned with the authoritative workflow design without breaking any active functionality.

### Scope
#### In Scope
- **Root filesystem**: Removal of the local `temporal/` directory (`temporal.exe`, `temporal.db`) and adding it to `.gitignore`.
- **Database baseline migration**: Removal of obsolete tables (`job_step`, `job_attempt`, `job_escalation_history`, `job_idempotency_result`, `job_evidence`), functions (`reject_job_history_mutation()`), and triggers from `V000__baseline.sql`.
- **Database entities & domain models**: Removal of legacy JPA entities (`JobStep`, `JobAttempt`, `JobEscalationHistory`, `JobIdempotencyResult`) and obsolete domain classes (`JobExecutionState`, `JobFilter`, `StepPosition`).
- **Repositories (DAOs)**: Removal of `JobHistoryDao`, `JobEvidenceDao`, and dead methods on `JobDao`.
- **Job entity cleanup**: Removal of deprecated fields and accessors from `Job` (`actionRevision`, `currentAction`).
- **REST Resources & Services**: Removal of `JobEvidenceResource`, `JobEvidenceService`, and cleaning up disabled worker stubs in `JobAuditService`.
- **OpenAPI Specification**: Purging obsolete `JobEvidence` paths (`/jobs/{jobId}/evidence/{evidenceId}` and content download) and schemas from `reconditioner-api-v1.yaml`.
- **Tests & Documentation**: Removing obsolete tests (`JobHistoryDaoTest`, `JobEvidenceResourceTest`, `JobEvidenceDaoTest`), updating references in `JobPathIdBoundsTest`, and updating `tasks.md`.

#### Out of Scope
- Modifications to active workflow models or services (`JobWorkflowApplicationService`, `JobWorkflowPersistence`, `WorkflowExecution`, `WorkflowDashboardService`, `StagedWorkflowEvidenceService`).
- Frontend workflow components (the frontend already uses the new workflow and dashboard services and does not reference legacy APIs).
- Backward-compatibility migrations for legacy tables (per project guidelines, `V000__baseline.sql` is edited directly during development).

### User Stories
- **As a Developer**, I want obsolete entities, endpoints, and tables from the superseded workflow model removed so that the codebase reflects only the authoritative architecture and prevents confusion or accidental coupling.
- **As a Maintainer**, I want all unused dependencies and legacy schema definitions purged so that database migrations, build times, and quality verification remain fast and dependable.

### Functional Requirements
1. **Zero Legacy Persistence Footprint**: The database schema must contain only tables actively used by the current application and workflow engine.
2. **Contract Cleanliness**: The OpenAPI specification must only expose active endpoints. Obsolete endpoints for direct database byte-blob evidence (`/jobs/{jobId}/evidence/...`) must be removed.
3. **No Behavioral Regressions**: The active workflow pipeline (job creation, starting, answering rules, reviews, repairs, terminations, staging evidence, dashboard queues, and KPI stats) must continue operating without errors.
4. **Quality Compliance**: Spotless formatting, Checkstyle, SpotBugs, and JaCoCo 80% coverage requirements must pass.

# Technical Design

### Current Implementation
The application's active workflow engine is fully decoupled from Temporal and the historical step/attempt model:
- Active execution is handled by `nl.saxion.e6.recondition.domain.workflow.WorkflowExecution`, `JobWorkflowApplicationService`, and `JobWorkflowPersistence`.
- Workflow state is stored in `job_workflow_state`, `job_workflow_event`, `job_workflow_occurrence_state`, `job_workflow_occurrence_rule_state`, `job_workflow_occurrence_rule_attempt`, `job_workflow_outcome`, and `staged_workflow_evidence`.
- Evidence storage is handled by `StagedWorkflowEvidenceService`, `StagedWorkflowEvidenceDao`, and `FileManager` (filesystem-backed).
- Dashboard and landing pages read from `WorkflowDashboardService` and `JobDao.dashboardQueue(...)`.

Despite this, the following legacy components remain:
1. **Temporal directory**: Root `temporal/` containing `temporal.exe` and `temporal.db`.
2. **Old workflow tables & triggers**: `job_step`, `job_attempt`, `job_escalation_history`, `job_idempotency_result`, `job_evidence`, and the `reject_job_history_mutation()` trigger in `V000__baseline.sql`.
3. **Old entities & DAOs**: `JobStep`, `JobAttempt`, `JobEscalationHistory`, `JobIdempotencyResult`, `JobHistoryDao`, `JobEvidenceDao`.
4. **Dead Job columns/fields**: `action_revision` and `current_action` on `Job` (the active engine uses `record_version` as revision).
5. **Dead REST APIs**: `JobEvidenceResource` and its endpoints in `reconditioner-api-v1.yaml`.
6. **Dead worker methods**: `JobAuditService.append(...)` throws `"Worker audit writes are disabled"`.

### Key Decisions
1. **Direct Baseline Cleanup**: Update `V000__baseline.sql` directly to remove dead tables and triggers rather than adding an incremental drop migration. This adheres to project guidelines stating that during MVP development, database history is recreated at startup with `flyway.clean()`.
2. **Revision Alignment**: Ensure `WorkflowDashboardResource` references `job.getVersion()` (the JPA `@Version` / `record_version` column) for `WorkflowDashboardJob.revision` instead of the obsolete `job.getActionRevision()`.
3. **Retain Human Audit Trail**: Keep `job_audit` table, `JobAuditDao`, `JobAuditResource`, and `JobAuditService.appendHuman(...)` because `JobWorkflowApplicationService` actively writes human audit log entries for all workflow state transitions (`WORKFLOW_START`, `WORKFLOW_ANSWER`, `WORKFLOW_COMMAND`, etc.). Only purge the disabled worker stub `JobAuditService.append(...)`.
4. **Clean OpenAPI Spec**: Remove `JobEvidence` tag and endpoints from `reconditioner-api-v1.yaml` and regenerate the OpenAPI models and interfaces.

### Proposed Changes

#### 1. Root & Configuration
- Delete `temporal/temporal.exe` and `temporal/temporal.db`.
- Add `/temporal/` to `.gitignore` if not already present.

#### 2. Database Migration (`V000__baseline.sql`)
- Remove `CREATE TABLE public.job_step`, `CREATE TABLE public.job_attempt`, `CREATE TABLE public.job_escalation_history`, `CREATE TABLE public.job_idempotency_result`.
- Remove `CREATE TABLE public.job_evidence` and its associated indexes and constraints.
- Remove `CREATE FUNCTION public.reject_job_history_mutation()` and triggers `job_attempt_immutable`, `job_escalation_history_immutable`, `job_idempotency_result_immutable`.
- Remove `action_revision` and `current_action` columns from `CREATE TABLE public.job`.

#### 3. Backend Domain & Repositories
- Delete:
  - `app-server/src/main/java/nl/saxion/e6/recondition/domain/entity/JobStep.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/domain/entity/JobAttempt.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/domain/entity/JobEscalationHistory.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/domain/entity/JobIdempotencyResult.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/domain/JobExecutionState.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/domain/JobFilter.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/domain/StepPosition.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/repository/JobHistoryDao.java`
  - `app-server/src/main/java/nl/saxion/e6/recondition/repository/JobEvidenceDao.java`
- Modify `Job.java`:
  - Remove fields `actionRevision` and `currentAction`.
  - Remove getters/setters `getActionRevision()`, `setActionRevision()`, `getCurrentAction()`, `setCurrentAction()`.
- Modify `JobDao.java`:
  - Remove unused legacy query methods such as `findActionRevision`, `updateExecutionState`, etc.

#### 4. Application Services & REST Resources
- Delete `app-server/src/main/java/nl/saxion/e6/recondition/resource/v1/JobEvidenceResource.java`.
- Delete `app-server/src/main/java/nl/saxion/e6/recondition/service/JobEvidenceService.java`.
- In `WorkflowDashboardResource.java`:
  - Replace `.revision(job.getActionRevision())` with `.revision(job.getVersion())`.
- In `JobAuditService.java`:
  - Remove `append(String jobId, EventInput input)` and associated worker event DTOs.
  - Retain `list(String jobId)` and `appendHuman(...)`.

#### 5. OpenAPI Specification
- In `app-server/src/main/api-spec/reconditioner-api-v1.yaml`:
  - Delete endpoints: `PUT /jobs/{jobId}/evidence/{evidenceId}`, `GET /jobs/{jobId}/evidence/{evidenceId}`, `GET /jobs/{jobId}/evidence/{evidenceId}/content`.
  - Delete unused schemas under `components/schemas` related to `JobEvidenceMetadata`.

### Architecture Diagram
```mermaid
graph TD
    subgraph Active Workflow & Evidence Pipeline
        WJ[WorkflowJobsResource] --> JWAS[JobWorkflowApplicationService]
        WDR[WorkflowDashboardResource] --> WDS[WorkflowDashboardService]
        SWE[StagedWorkflowEvidenceResource] --> SWES[StagedWorkflowEvidenceService]
        
        JWAS --> JWP[JobWorkflowPersistence]
        JWAS --> JAS[JobAuditService]
        SWES --> FM[FileManager / FileStore]
        SWES --> SWED[StagedWorkflowEvidenceDao]
        
        JWP --> JWE[job_workflow_* tables]
        JAS --> JAD[JobAuditDao -> job_audit table]
        WDS --> JD[JobDao -> job table]
    end

    subgraph Legacy Components to Remove
        JER[JobEvidenceResource] -.-> JES[JobEvidenceService]
        JES -.-> JED[JobEvidenceDao -> job_evidence table]
        JHD[JobHistoryDao] -.-> JST[job_step / job_attempt / job_escalation_history]
        TR[temporal/ binary directory]
    end

    style Legacy Components to Remove fill:#ffe6e6,stroke:#ff0000,stroke-dasharray: 5 5
    style Active Workflow & Evidence Pipeline fill:#e6ffe6,stroke:#00aa00
```

### Risks & Mitigations
- **Database Baseline Inconsistency**: Modifying `V000__baseline.sql` might cause migration checksum mismatches on non-cleaned databases.
  - *Mitigation*: The project bootstrap utilizes `flyway.clean()` during development mode, ensuring the schema is cleanly recreated. Verify with disposable PostgreSQL test harness.
- **Accidental Deletion of Audit Capabilities**: `JobAuditService` and `job_audit` might appear legacy because of the disabled worker `append` method.
  - *Mitigation*: Carefully retain `appendHuman` and `listJobAuditEvents` since the current workflow engine relies on `appendHuman` for immutable transition logging.
- **OpenAPI Client Generation Breakage**: Removing endpoints from OpenAPI might break code expecting generated models.
  - *Mitigation*: Run `:app-server:openApiGenerate` and verify that both backend and frontend compile cleanly without missing imports.

# Testing

### Validation Approach
Verification will be performed through automated tests at both the database persistence level and the API/service layer:
1. Re-generate OpenAPI interfaces and compile all backend sources.
2. Verify Flyway migrations and schema validity against H2 and PostgreSQL.
3. Run the full backend test suite with JaCoCo coverage verification.
4. Execute Spotless and Checkstyle quality checks to ensure strict adherence to development guidelines.

### Key Scenarios
- **Schema & Migration Verification**: Verify Flyway runs cleanly on a freshly created database without reference to `job_step`, `job_attempt`, `job_escalation_history`, `job_idempotency_result`, or `job_evidence`.
- **Workflow Execution**: Verify a full job lifecycle (start, answer, command, repair decision, review, staged evidence resolution) completes successfully without referencing any legacy DAOs.
- **Dashboard Queue Retrieval**: Verify dashboard queues and KPI statistics populate with valid revisions (`job.getVersion()`).
- **Audit Logging**: Verify human audit events are successfully recorded in `job_audit` via `JobAuditService.appendHuman` and retrievable via `JobAuditResource`.

### Edge Cases
- Ensuring `JobPathIdBoundsTest` correctly inspects all remaining active resources after removing `JobEvidenceResource`.
- Confirming that optimistic locking and revision checks on `Job` behave identically using `job.getVersion()`.

### Test Changes
- **Delete**:
  - `JobHistoryDaoTest.java`
  - `JobEvidenceResourceTest.java`
  - `JobEvidenceDaoTest.java`
- **Update**:
  - `JobPathIdBoundsTest.java`: Remove `JobEvidenceResource` from the evaluated resources list.
  - Any backend unit test referencing deleted methods on `Job` or `JobDao`.

# Delivery Steps

### ✓ Step 1: Purge root Temporal artifacts and obsolete database schema in baseline migration
The local Temporal runtime artifacts and deprecated database schema elements are purged, leaving a clean baseline schema aligned with the current workflow model.

- Remove the root `temporal/` runtime directory (containing `temporal.exe` and `temporal.db`) and ensure it is listed in `.gitignore`.
- Update `app-server/src/main/resources/db/migration/V000__baseline.sql` to remove obsolete tables: `job_step`, `job_attempt`, `job_escalation_history`, `job_idempotency_result`, and `job_evidence`.
- Remove the `reject_job_history_mutation()` PL/pgSQL function and associated triggers (`job_attempt_immutable`, `job_escalation_history_immutable`, `job_idempotency_result_immutable`).
- Remove obsolete columns from the `job` table definition (`action_revision`, `current_action`) and drop outdated constraints or indices referencing removed tables.

### ✓ Step 2: Remove legacy backend entities, DAOs, and unused Job entity fields
Dead entities, projections, and DAOs belonging to the superseded workflow model are deleted from the backend domain and repository packages.

- Delete `JobStep.java`, `JobAttempt.java`, `JobEscalationHistory.java`, and `JobIdempotencyResult.java` from `nl.saxion.e6.recondition.domain.entity`.
- Delete obsolete domain types: `JobExecutionState.java`, `JobFilter.java`, and `StepPosition.java` from `nl.saxion.e6.recondition.domain`.
- Delete `JobHistoryDao.java` and `JobEvidenceDao.java` from `nl.saxion.e6.recondition.repository`.
- Remove obsolete fields and methods from `Job.java`: `actionRevision`, `currentAction`, `getActionRevision()`, `setActionRevision()`, `getCurrentAction()`, and `setCurrentAction()`.
- Update `WorkflowDashboardResource.java` to use `job.getVersion()` instead of `job.getActionRevision()` for dashboard job revision exposure.
- Purge dead legacy methods from `JobDao.java` (`findActionRevision`, `updateExecutionState`, `claimActionRevision`, etc.) while retaining queries supporting the new workflow model and dashboard.

### ✓ Step 3: Remove obsolete JobEvidence REST resources, service, and OpenAPI endpoints
Obsolete JobEvidence endpoints, service implementations, and OpenAPI contracts are completely retired in favor of the active staged workflow evidence pipeline.

- Delete `JobEvidenceResource.java` from `nl.saxion.e6.recondition.resource.v1`.
- Delete `JobEvidenceService.java` from `nl.saxion.e6.recondition.service`.
- In `app-server/src/main/api-spec/reconditioner-api-v1.yaml`, delete the `/jobs/{jobId}/evidence/{evidenceId}` and `/jobs/{jobId}/evidence/{evidenceId}/content` paths and their associated schema definitions under `JobEvidence`.
- In `JobAuditService.java`, remove the disabled worker stub method `append(String jobId, EventInput input)` and associated unused DTOs while preserving `list()` and `appendHuman()`.
- Regenerate backend OpenAPI interfaces and models via Gradle (`:app-server:openApiGenerate`).

### ✓ Step 4: Update test suite, quality checks, and tasks documentation
The backend test suite and documentation are updated to verify that all tests, Spotless formatting, and quality checks pass after legacy removal.

- Delete legacy test classes: `JobHistoryDaoTest.java`, `JobEvidenceResourceTest.java`, and `JobEvidenceDaoTest.java`.
- Update `JobPathIdBoundsTest.java` to remove references to `JobEvidenceResource`.
- Clean up any unused mocks or test fixtures in `JobDaoTest.java`, `WorkflowDashboardResourceTest.java`, and `WorkflowDashboardServiceTest.java`.
- Verify the build with `./gradlew spotlessApply check qualityCheck` and ensure 100% test pass rate.
- Update `tasks.md` to record the completed legacy cleanup and align with current workflow milestones.