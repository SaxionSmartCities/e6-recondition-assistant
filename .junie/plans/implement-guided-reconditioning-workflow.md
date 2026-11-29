---
sessionId: session-261106-162929-1942
---

# Requirements

### Overview & Goals
The objective is to implement the end-to-end **Guided Reconditioning Workflow** that replaces operator technical reasoning with system-controlled guidance ("replacing skill with system"). The process is driven dynamically by the **effective configuration** of each device type (combining global base rules and organization-level overrides).

The frontend interacts with the system purely via REST APIs:
1. **Start Job**: The frontend initiates a job for a specific device, and the backend initializes a Temporal workflow and returns the first action to perform.
2. **Execute & Advance (Steering)**: For every step (intake photo, identification, safety gates, visual inspection, functional tests, corrective actions, final classification), the operator submits observations/data via REST. The backend evaluates the rules in real time, updates the job state, and responds synchronously with the **next action** to take.
3. **Escalation & Oversight**: If safety violations or defects are detected, the workflow enters a locked/escalated state requiring supervisor resolution before continuing.

---

### Scope
- **In Scope**:
  - Definition of REST API contracts for job lifecycle management and step progression.
  - Immutable Java records for workflow inputs, outputs, step actions, and rule evaluation results in the `common` module.
  - Temporal Activity implementations for effective configuration loading, asset metadata recording, and PostgreSQL audit logging.
  - Deterministic `ReconditionerWorkflowImpl` orchestrating the sequence of configured sections, evaluating rules, and supporting synchronous updates (`@UpdateMethod`), queries (`@QueryMethod`), and supervisor unlock signals (`@SignalMethod`).
  - Jakarta REST resource (`JobsResource`) in `app-server` bridging HTTP requests to Temporal workflow stubs.
  - Integration testing with `TestWorkflowEnvironment` (unit & integration tests with >=80% coverage).
- **Out of Scope**:
  - Full Angular UI implementation (the frontend communicates via the REST endpoints designed here).
  - Physical hardware/IoT tool integrations.
  - S3 cloud storage for media (local asset storage used for initial iterations).

---

### User Stories
- **US-1.1 / US-2.1 (Operator Intake)**: As an Operator, I want to scan a device ID and submit the initial "as received" photo, so that a traceable reconditioning job is started with clear first instructions.
- **US-4.1 / US-4.2 (Safety Gate & Hard Stop)**: As an Operator, I want the system to present mandatory safety questions before any functional testing, so that hazards immediately lock the process and prevent unsafe handling.
- **US-5.1 / US-6.1 (Guided Inspection & Functional Testing)**: As an Operator, I want step-by-step checklists and test prompts where I only select predefined observations, so that the backend decides whether to proceed, retest, or escalate.
- **US-7.1 / US-8.1 (Corrective Action & Escalation)**: As an Operator, I want the system to guide me through approved fixes or route me to supervisor escalation when a step fails.
- **US-8.2 / US-8.3 (Supervisor Intervention)**: As a Supervisor, I want to review locked or escalated jobs and submit an unlock or redirection decision with mandatory justification.
- **US-11.1 (Audit & Compliance)**: As a Quality Manager, I want every state transition, answer, and supervisor action to be immutably recorded with timestamps and operator identity.

---

### Functional Requirements
- **FR-1: Job Initialization**: `POST /api/v1/jobs` starts a `ReconditionerWorkflow` instance with a unique `jobId`, binds the effective configuration version for the device type, records the intake audit event, and returns the first `StepAction`.
- **FR-2: Dynamic Process Steering**: `POST /api/v1/jobs/{jobId}/actions` accepts step completion data, evaluates section rules deterministically within the workflow (or via rule activities), persists the step audit trail, and returns the next `StepAction` (with section key, rules, input choices, photo requirements, and status).
- **FR-3: Reconnection & Status Query**: `GET /api/v1/jobs/{jobId}/status` queries the current active step and job status without mutating state.
- **FR-4: Rule Evaluation & Branching**:
  - If safety answers violate safety rules -> transition to `LOCKED_SAFETY_FAIL` / `ESCALATED`.
  - If inspection or functional tests detect fixable defects -> route to `CORRECTIVE_ACTIONS` and subsequent `RETEST`.
  - If retest fails or non-fixable defect is found -> route to `ESCALATED`.
  - If all checks pass -> route to `FINAL_QUALITY_GATE` and `COMPLETED` with final grade classification.
- **FR-5: Supervisor Escalation Handling**: `POST /api/v1/jobs/{jobId}/escalation/resolve` allows supervisors to provide an override decision (`UNLOCK`, `RETRY_STEP`, `SCRAP`) with mandatory justification text.

---

### Non-Functional Requirements
- **Determinism**: All workflow orchestration logic in `ReconditionerWorkflowImpl` must strictly use `Workflow.*` APIs (no direct database calls, no `System.currentTimeMillis()`, no thread sleeping).
- **Resilience & Durability**: State is preserved across server restarts via Temporal event history; operators can resume exactly where they left off.
- **Performance**: Synchronous step transitions via Temporal Update must respond in < 500ms.
- **Code Quality**: All code must conform to Google Java Format (`./gradlew spotlessCheck`), Checkstyle, SpotBugs, and achieve >= 80% JaCoCo test coverage.

# Technical Design

### Current Implementation
- `app-server`: Jakarta EE 11 / WildFly 40 application server. Contains `ConfigurationService` which merges base and organization configurations and caches them as `ConfigurationPayload` (`JSONB`). `DeviceTypesResource` provides `GET /devices/{deviceTypeId}/effective-configuration`. `TemporalConfig` produces `WorkflowClient` and `WorkflowServiceStubs`.
- `common`: Contains workflow and activity interfaces for sample workflows (HTTP, Crawler) and initial reconditioner skeleton (`ReconditionerWorkflow`, `ReconditionerActivities`).
- `workers/worker-reconditioner`: Contains skeleton `ReconditionerWorkflowImpl` with placeholder step methods and `ReconditionerActivitiesImpl`.
- Domain Model: PostgreSQL tables exist for `configuration_version`, `configuration_section`, `config_section_definition`, `rule`, `config_section_rule`, and `device_type`.

---

### Key Decisions

#### Decision 1: Temporal Workflow Updates (`@UpdateMethod`) for Synchronous REST Steering
- **Context**: The REST frontend needs to submit operator answers and receive the calculated **next action** immediately in the HTTP response.
- **Chosen Approach**: Use Temporal Workflow Update (`@UpdateMethod` `submitStepAction(...)`) with `@UpdateValidatorMethod`.
- **Rationale**: Unlike traditional Signal + asynchronous polling or Signal followed by Query (which requires two network hops and race-condition handling), Temporal Workflow Update executes mutation, state transition, and returns the computed next `StepAction` in a single atomic synchronous round-trip.

#### Decision 2: Configuration-Driven Dynamic State Machine
- **Context**: Different device types have different sequences of sections and rules defined in their `ConfigurationPayload`.
- **Chosen Approach**: At workflow initialization, the workflow loads the flattened `ConfigurationPayload` (containing ordered `ConfigurationSection`s and their `Rule`s). The workflow maintains a pointer to `currentSectionIndex` and iterates dynamically over the sections, evaluating criteria before advancing.
- **Rationale**: Avoids hardcoding device-specific steps in Java code, allowing new device families or safety steps to be configured entirely via database records.

#### Decision 3: Clean Separation of Orchestration and I/O
- **Context**: Reconditioning requires database audit persistence, asset uploads, and configuration retrieval.
- **Chosen Approach**: The `ReconditionerWorkflowImpl` remains strictly deterministic and orchestrates the state machine. All external I/O (persisting audit records to PostgreSQL, writing photo metadata, loading config) is delegated to `ReconditionerActivities`.

---

### Architecture Diagram

```mermaid
graph TD
    UI[Frontend Client / Angular] -->|1. POST /jobs| REST[app-server: JobsResource]
    UI -->|3. POST /jobs/{id}/actions| REST
    UI -->|GET /jobs/{id}/status| REST

    REST -->|Start Workflow Stub| TemporalEngine[Temporal Cluster]
    REST -->|Execute Update: submitStepAction| TemporalEngine
    REST -->|Execute Query: getCurrentAction| TemporalEngine

    TemporalEngine -->|Orchestrates| Workflow[ReconditionerWorkflowImpl]

    Workflow -->|Activity: loadConfig| ActConfig[ReconditionerActivitiesImpl]
    Workflow -->|Activity: recordAudit| ActAudit[ReconditionerActivitiesImpl]
    Workflow -->|Activity: storeAsset| ActAsset[ReconditionerActivitiesImpl]

    ActConfig -->|Query Effective Config| ConfigSvc[ConfigurationService / Postgres]
    ActAudit -->|Insert Audit Events| DB[(PostgreSQL Database)]
    ActAsset -->|Register Media Metadata| DB
```

---

### Data Models & Contracts

#### Workflow & REST Contracts (`common` module)

```java
// Workflow input when starting a reconditioning job
public record ReconditionerWorkflowInput(
    String jobId,
    Long deviceTypeId,
    String deviceIdentifier, // Serial number or asset tag
    Long operatorId,
    Long organizationId
) {}

// Representation of the current action returned to steer the frontend
public record StepAction(
    String jobId,
    String stepKey,                // e.g. "initial-evidence", "safety-gate", "visual-inspection"
    String displayName,
    String instructionText,
    String stepType,               // PHOTO, CHECKLIST, QUESTION_YES_NO, MULTI_CHOICE, ACTION_CONFIRM
    boolean required,
    boolean photoRequired,
    List<StepRulePrompt> rules,    // Configured rules/questions to display
    JobStatus status,              // IN_PROGRESS, AWAITING_SUPERVISOR, COMPLETED, FAILED
    String completionMessage
) {}

public record StepRulePrompt(
    String ruleKey,
    String ruleType,
    String promptText,
    String description,
    Map<String, Object> metadata
) {}

// Submission payload from operator completing a step
public record StepSubmission(
    String stepKey,
    Long operatorId,
    Map<String, Object> answers,    // Keyed by ruleKey: boolean, string, or choice
    List<String> assetReferences,   // Photo IDs / URLs
    String operatorNotes
) {}

// Supervisor intervention payload
public record EscalationResolution(
    Long supervisorId,
    String decision,                // UNLOCK_AND_PROCEED, RETRY_STEP, SCRAP_DEVICE
    String justificationText
) {}

// Overall workflow output
public record ReconditionerWorkflowOutput(
    String jobId,
    String finalStatus,             // COMPLETED, SCRAPPED, REJECTED
    String finalGrade,              // A, B, C or RECONDITIONED_PASS
    long startTimeMillis,
    long endTimeMillis,
    int totalStepsCompleted
) {}
```

#### Workflow Interface (`ReconditionerWorkflow.java`)

```java
@WorkflowInterface
public interface ReconditionerWorkflow {

  @WorkflowMethod
  ReconditionerWorkflowOutput run(ReconditionerWorkflowInput input);

  @UpdateMethod
  StepAction submitStepAction(StepSubmission submission);

  @UpdateValidatorMethod(methodName = "submitStepAction")
  void validateStepAction(StepSubmission submission);

  @SignalMethod
  void resolveEscalation(EscalationResolution resolution);

  @QueryMethod
  StepAction getCurrentAction();

  @QueryMethod
  JobStatus getJobStatus();
}
```

#### Activity Interface (`ReconditionerActivities.java`)

```java
@ActivityInterface
public interface ReconditionerActivities {

  ConfigurationPayload loadEffectiveConfiguration(Long deviceTypeId, Long organizationId);

  void recordAuditTrail(
      String jobId,
      String stepKey,
      String actionType,
      Long userId,
      String detailsJson
  );

  void storeMediaAssetReference(
      String jobId,
      String stepKey,
      String assetUri,
      String mediaType
  );
}
```

---

### REST API Endpoints (`JobsResource`)

| Method | Path | Description | Temporal Operation |
|---|---|---|---|
| `POST` | `/api/v1/jobs` | Start a new reconditioning job for a device | `WorkflowClient.newWorkflowStub(...).run(...)` (async start) |
| `POST` | `/api/v1/jobs/{jobId}/actions` | Submit answers/photo for current step and get next step | `workflowStub.submitStepAction(submission)` (Update) |
| `GET` | `/api/v1/jobs/{jobId}/current-action` | Retrieve the current step action (reconnection/refresh) | `workflowStub.getCurrentAction()` (Query) |
| `GET` | `/api/v1/jobs/{jobId}/status` | Retrieve overall job status & history | `workflowStub.getJobStatus()` (Query) |
| `POST` | `/api/v1/jobs/{jobId}/escalation/resolve` | Supervisor unlocks/resolves escalated job | `workflowStub.resolveEscalation(resolution)` (Signal) |

---

### Risks & Mitigations
1. **Temporal Replay Determinism**: Any modification to workflow state logic must avoid non-deterministic Java constructs (`System.currentTimeMillis()`, random numbers, unbuffered iterators). Mitigate by using `Workflow.currentTimeMillis()`, `Workflow.getLogger()`, and comprehensive unit tests with `TestWorkflowEnvironment`.
2. **Shop-Floor Network Interruption**: If the frontend disconnects after submitting an action, it can call `GET /api/v1/jobs/{jobId}/current-action` upon reconnecting to resume seamlessly without losing progress.
3. **Escalation Deadlocks**: If an operator fails a safety gate, the job locks and waits for supervisor resolution via `Workflow.await(() -> isEscalationResolved)`. A configurable timeout / notification activity can alert supervisors if a job remains stalled for too long.

# Testing

### Validation Approach
Verification follows a multi-tier testing strategy combining fast unit tests, deterministic Temporal workflow integration tests, and REST resource integration tests.

---

### Unit Testing (Activities)
- **Class**: `nl.saxion.e6.reconditioner.workflow.ReconditionerActivitiesTest`
- **Framework**: JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`)
- **Scenarios to Test**:
  - `loadEffectiveConfiguration`: Successfully fetches and deserializes the configuration payload from `ConfigurationService`.
  - `recordAuditTrail`: Verifies audit records are properly persisted in the database.
  - `storeMediaAssetReference`: Validates that asset links and metadata are stored correctly.
  - Activity error handling and retry policy compliance.

---

### Workflow Integration Testing
- **Class**: `nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflowTest`
- **Framework**: Temporal `TestWorkflowEnvironment` (supports virtual time-skipping)
- **Scenarios to Test**:
  - **Happy Path Flow**: Operator sequentially completes all sections (`initial-evidence` -> `identification` -> `risk-profiling` -> `safety-gate` -> `visual-inspection` -> `functional-test` -> `performance-validation` -> `final-quality-gate`) without failures. Verifies correct sequence of `StepAction` responses and successful `ReconditionerWorkflowOutput`.
  - **Safety Gate Failure & Hard Stop**: Operator submits unsafe answer during `safety-gate`. Verifies workflow transitions to `AWAITING_SUPERVISOR`, locks progression, and halts subsequent testing steps.
  - **Supervisor Override & Recovery**: When in escalated state, supervisor submits `resolveEscalation` with valid justification. Verifies workflow unlocks and advances to the specified recovery step.
  - **Corrective Action Loop**: Functional test fails with fixable defect -> workflow routes to `corrective-actions` -> operator confirms fix -> routes to `retest` -> retest passes -> proceeds to `final-quality-gate`.
  - **Query & Update State Consistency**: Verifies that calling `getCurrentAction()` matches the last computed step from `submitStepAction()`.

---

### REST API Testing
- **Class**: `nl.saxion.e6.recondition.resource.v1.JobsResourceTest`
- **Scenarios to Test**:
  - `POST /api/v1/jobs`: Starts workflow, returns 201 Created with initial `StepAction`.
  - `POST /api/v1/jobs/{jobId}/actions`: Forwards submission to Temporal Update, returns 200 OK with next `StepAction`.
  - `GET /api/v1/jobs/{jobId}/current-action`: Queries workflow stub and returns current state.
  - Validation: Returns 400 Bad Request on invalid payloads or missing required fields.
  - Security: Ensures role-based authorization (Operator for standard actions, Supervisor for escalation resolution).

---

### Code Quality & Coverage Gates
- Execute `./gradlew spotlessCheck` and `./gradlew checkstyleMain checkstyleTest`.
- Run SpotBugs analysis: `./gradlew spotbugsMain`.
- Verify code coverage: `./gradlew test jacocoTestReport` ensuring >= 80% coverage across new packages.

# Task Checklist Instructions

### Guidelines for Working with `tasks.md`

When executing tasks or maintaining the technical task list in `tasks.md`, strictly adhere to the following rules:

1. **Marking Task Completion**:
   - Change `- [ ]` to `- [x]` immediately upon completing a task, passing all automated unit and integration tests, and ensuring all code quality checks pass (`./gradlew spotlessCheck checkstyleMain checkstyleTest spotbugsMain test`).

2. **Phase & Iteration Structure**:
   - Keep existing Agile iterations and phase numbers intact (e.g. Iteration 1: Walking Skeleton, Iteration 2: Core Persistence, Iteration 3: Core Safety & Static Inspection, Iteration 4: Functional Testing & Issue Resolution).
   - If subtasks or new technical steps emerge, add them under the appropriate iteration and section with sub-numbering (e.g., `Task 1.2.1b: Temporal Update Method Migration`).

3. **Traceability Links**:
   - Every newly created or modified task must explicitly include traceability links to relevant Development Plan items and User Stories:
     - `*Link: [DP <Iteration.Step>], [US-<Section.Number>]*`
     - Example: `*Link: [DP 1.3], [US-2.1], [US-4.1]*`

4. **Consistent Formatting & Style**:
   - Maintain the standard Markdown format:
     ```markdown
     - [ ] **Task X.Y.Z: Task Title**
         - Bullet point describing concrete technical deliverables.
         - Bullet point detailing affected modules/files.
         - *Link: [DP X.Y], [US-A.B]*
     ```

# Delivery Steps

### ✓ Step 1: Define Data Models, Workflow Contracts, and REST API Specification
Define all immutable Java records and interfaces required for the reconditioning workflow in the `common` module, and update the OpenAPI specification in `app-server`.

- Add REST contract schemas to `app-server/src/main/api-spec/reconditioner-api-v1.yaml` for job initiation (`POST /jobs`), step progression (`POST /jobs/{jobId}/actions`), status querying (`GET /jobs/{jobId}/status`), and supervisor intervention (`POST /jobs/{jobId}/escalation/resolve`).
- Define workflow and activity contract records in `../../app-server/src/main/java/nl/saxion/e6/recondition/domain/workflow`: `ReconditionerWorkflowInput`, `ReconditionerWorkflowOutput`, `StepAction`, `StepSubmission`, `StepActionResult`, `JobStatusInfo`, and `EscalationResolution`.
- Update `ReconditionerWorkflow` interface with `@WorkflowMethod`, `@UpdateMethod`, and `@QueryMethod` annotations.
- Define `ReconditionerActivities` interface with methods for loading effective configuration, persisting audit entries, and saving media asset metadata.

### ✓ Step 2: Implement Temporal Activities for Configuration Loading, Assets, and Auditing
Implement all activity methods handling I/O operations and database persistence in the worker and app-server modules.

- Implement `loadEffectiveConfiguration` in `ReconditionerActivitiesImpl` to invoke `ConfigurationService` or REST client to retrieve the flattened `ConfigurationPayload`.
- Implement `recordAuditTrail` to persist state transitions, step timestamps, operator decisions, and rule evaluations into the PostgreSQL audit log.
- Implement `storeMediaAssetReference` to register uploaded device photos (such as initial intake evidence and defect photos) with their corresponding metadata.
- Create unit tests (`ReconditionerActivitiesTest`) using Mockito to verify activity execution, exception handling, and retry policy compatibility.

### ✓ Step 3: Implement Configuration-Driven ReconditionerWorkflow State Engine
Implement the deterministic workflow state engine in `ReconditionerWorkflowImpl` driven by the device's effective configuration.

- Refactor `ReconditionerWorkflowImpl` to iterate over configured sections (`initial-evidence`, `identification`, `risk-profiling`, `safety-gate`, `visual-inspection`, `functional-test`, `performance-validation`, `corrective-actions`, `reassembly`, `final-quality-gate`).
- Implement the `@UpdateMethod` `submitStepAction` with an `@UpdateValidatorMethod` to validate incoming operator answers against expected step schema and advance workflow state.
- Implement rule evaluation logic within the workflow to detect safety triggers, failures, and determine branching (proceed, corrective action loop, or hard-stop escalation).
- Implement escalation handling with `@SignalMethod` or `@UpdateMethod` for supervisor unlock/redirect with mandatory justification string.
- Implement `@QueryMethod` `getCurrentAction` and `getJobStatus` to support UI reconnections and state synchronization.
- Implement workflow integration tests (`ReconditionerWorkflowTest`) using `TestWorkflowEnvironment` covering standard execution, safety gate failure, corrective action loop, and supervisor escalation.

### ✓ Step 4: Implement REST API Endpoints for Workflow Orchestration
Implement the Jakarta REST endpoints in `app-server` that allow the frontend to start jobs and steer the workflow.

- Create `JobsResource` in `app-server/src/main/java/nl/saxion/e6/recondition/resource/v1/` implementing the generated OpenAPI `JobsApi` interface.
- Implement `startJob`: resolve active device type, initiate `ReconditionerWorkflow` via `WorkflowClient.newWorkflowStub`, and return the initial `StepAction` to the frontend.
- Implement `submitAction`: send synchronous workflow update (`submitStepAction`) to the running workflow stub and return the computed next `StepAction` or final status.
- Implement `getJobStatus`: query current workflow state and step information via `workflowStub.getCurrentAction()`.
- Implement `resolveEscalation`: send supervisor decision signal/update to unblock stalled or escalated jobs.
- Add REST integration tests (`JobsResourceTest`) validating request parsing, security identity propagation, and error mappings.

### ✓ Step 5: End-to-End Verification and Task Checklist Management
Perform end-to-end verification of the reconditioning process and update the task checklist documentation.

- Verify end-to-end job flow using local Temporal server (`start-temporal.bat` / CLI) and REST client calls across happy path, safety failure, and supervisor unlock scenarios.
- Run code quality verification (`./gradlew spotlessCheck`, `./gradlew checkstyleMain checkstyleTest`, `./gradlew spotbugsMain`, `./gradlew test jacocoTestReport`).
- Update `tasks.md` to mark completed tasks under Iteration 1.2, Iteration 3.1, and Iteration 4.1, keeping traceability links to user stories and development plan items.