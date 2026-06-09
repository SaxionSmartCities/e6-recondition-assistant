# Detailed Technical Task List

This document outlines the technical tasks required to implement the Guided Reconditioning Application, organized by development phases and linked to the [Development Plan](development-plan.md) and [User Stories](design-docs/User_Stories.md).

## Phase 1: Infrastructure and Base Environment Setup
*Focus: Establishing the foundation for database, backend, and frontend.*

- [x] **Task 1.1: Database Domain Model Implementation**
    - Generate JPA domain classes based on the `domain-model.puml`.
    - Ensure use of surrogate primary keys and appropriate sequences.
    - *Link: [DP 1.1], [US-11.1]*
- [ ] **Task 1.2: PostgreSQL Database Provisioning**
    - Set up a PostgreSQL 16+ instance.
    - Create the database schema including tables for Users, Organizations, Device Families, and the Configuration Versioning system.
    - *Link: [DP 1.1], [US-1.1], [US-11.1]*
- [ ] **Task 1.3: WildFly 40 & Jakarta EE Configuration**
    - Configure PostgreSQL DataSource in WildFly.
    - Set up CDI (beans.xml) and Jakarta REST (RestApplication.java).
    - Verify persistence context and transaction management.
    - *Link: [DP 1.2]*
- [ ] **Task 1.4: Temporal Server Integration**
    - Deploy/Connect to a Temporal development cluster.
    - Implement `TemporalConfig.java` to manage `WorkflowClient` and `WorkflowServiceStubs`.
    - Implement `TemporalWorkerManager` as a `@Singleton` `@Startup` bean for lifecycle management.
    - *Link: [DP 1.3]*
- [ ] **Task 1.5: Angular Workspace Initialization**
    - Initialize Angular 18+ project.
    - Integrate a UI framework (e.g., Tailwind CSS) optimized for mobile/tablet.
    - Set up core routing and basic layout.
    - *Link: [DP 1.4]*

## Phase 2: Configuration Service & Layered Resolution
*Focus: Implementing the "Replacing Skill with System" core logic via flexible configuration.*

- [ ] **Task 2.1: Configuration Domain Persistence Layer**
    - Implement Repositories/DAOs for `DeviceFamily`, `ConfigurationVersion`, `SafetyGateDefinition`, `InspectionPointDefinition`, and `ApprovedActionDefinition`.
    - Handle the JSONB storage for `ConfigurationPayload`.
    - *Link: [DP 2.1], [US-11.2]*
- [ ] **Task 2.2: Layered Configuration Resolver**
    - Implement logic to resolve the "Effective Configuration" by merging Global Base and Organization-level overrides.
    - Ensure immutability (referencing specific `ConfigurationVersion` IDs).
    - *Link: [DP 2.2], [US-11.3], [US-11.4]*
- [ ] **Task 2.3: Configuration REST API**
    - `GET /api/config/effective/{deviceFamilyId}`: Returns the resolved configuration for a job.
    - `POST /api/config/versions`: Create new immutable configuration versions.
    - *Link: [DP 2.3], [US-11.2]*
- [ ] **Task 2.4: Admin UI: Configuration Management**
    - Create screens for managing Organizations and Users.
    - Develop a "Rule Builder" UI to define Safety Gates and Inspection Points.
    - *Link: [DP 2.4], [US-1.2], [US-11.2]*

## Phase 3: Core Workflow Orchestration (Temporal)
*Focus: Developing the resilient business process logic.*

- [ ] **Task 3.1: ReconditionerWorkflow Implementation**
    - Define `ReconditionerWorkflow` interface with `@WorkflowMethod` and `@SignalMethod`s.
    - Implement `ReconditionerWorkflowImpl` as a state machine:
        - Intake → Eligibility → Safety → Inspection → Resolution → QA → Closure.
    - *Link: [DP 3.1], [US-2.1], [US-2.3], [US-10.1]*
- [ ] **Task 3.2: ReconditionerActivities Development**
    - `fetchEffectiveConfig`: Retrieves the resolved config for the device.
    - `recordAuditTrail`: Persists every workflow transition to the database.
    - `processMediaMetadata`: Handles uploaded photo references.
    - *Link: [DP 3.2], [US-11.1]*
- [ ] **Task 3.3: Signal & Query Integration**
    - Implement signals for `submitObservation`, `submitTestResult`, `recordAction`.
    - Implement queries for `getCurrentState`, `getMissingEvidence`.
    - *Link: [DP 3.3]*
- [ ] **Task 3.4: Worker Management & Reliability**
    - Register workflows and activities in `TemporalWorkerManager`.
    - Configure Retry Policies and Timeouts (StartToClose).
    - Verify workflow recovery after Worker restarts.
    - *Link: [DP 3.4]*

## Phase 4: Guided Operator Interface (Angular)
*Focus: Providing a "system-driven" UI for the shop floor.*

- [ ] **Task 4.1: Job Intake & Identification**
    - Scan/Enter Device ID and select Category.
    - Mandatory "As Received" photo capture using device camera.
    - *Link: [DP 4.1], [US-2.1], [US-2.2], [US-3.1]*
- [ ] **Task 4.2: Dynamic Step Renderer Component**
    - Create a component that reacts to Workflow State.
    - Render instruction text, safety warnings, and reference images.
    - *Link: [DP 4.2], [US-5.1], [US-6.1], [US-7.1]*
- [ ] **Task 4.3: Constraint-Based Input Module**
    - Implement UI for: Yes/No safety checks, Pass/Fail testing, and specific observation choices.
    - Block navigation until mandatory inputs/photos are provided.
    - *Link: [DP 4.2], [US-4.1], [US-6.2]*
- [ ] **Task 4.4: Media Evidence Capture**
    - Integrate camera API for capturing inspection evidence.
    - Link photos to specific workflow steps (e.g., US-5.2 defect evidence).
    - *Link: [DP 4.3], [US-5.2], [US-9.2]*
- [ ] **Task 4.5: Safety & Escalation Handling**
    - "Hard Stop" screen for safety failures or ineligible devices.
    - Visual indicators for "Escalated" status.
    - *Link: [DP 4.4], [US-4.2], [US-8.1]*

## Phase 5: Supervisor & Audit Functions
*Focus: Management, oversight, and compliance.*

- [ ] **Task 5.1: Escalation Management Dashboard**
    - List view of all `Escalated` or `Locked` jobs.
    - Detail view showing workflow history and captured evidence.
    - *Link: [DP 5.1], [US-8.2]*
- [ ] **Task 5.2: Supervisor Override Module**
    - Implement "Unlock/Redirect" actions with mandatory `justification_text`.
    - Send signals to waiting workflows to resume or terminate.
    - *Link: [DP 5.1], [US-8.3]*
- [ ] **Task 5.3: Immutable Audit & Compliance Viewer**
    - Searchable audit trail by Job ID, Device ID, or Operator.
    - Exportable reports for regulatory compliance.
    - *Link: [DP 5.2], [US-11.1]*
- [ ] **Task 5.4: Quality & Performance Dashboards**
    - Visualize failure rates per device category.
    - Operator throughput and common escalation point analysis.
    - *Link: [DP 5.3], [US-11.6]*

## Phase 6: Testing & QA
*Focus: Ensuring reliability, safety, and performance.*

- [ ] **Task 6.1: Temporal Workflow Integration Tests**
    - Use `TestWorkflowEnvironment` for time-skipping and determinism checks.
    - Mock activities to test all workflow branches (Success, Escalation, Safety Stop).
    - *Link: [docs/testing.md]*
- [ ] **Task 6.2: Configuration Resolution Unit Tests**
    - Test merging logic for multiple layers (Global vs. Org).
    - Verify conflict resolution and inheritance rules.
- [ ] **Task 6.3: E2E Scenario Testing**
    - Full "Cradle-to-Grave" test: Intake → Inspection → Pass → Closure.
    - Full "Failure" test: Intake → Safety Fail → Escalation → Supervisor Reject.
- [ ] **Task 6.4: Performance & Load Testing**
    - Verify JSONB resolution speed with large configuration sets.
    - Ensure UI responsiveness during high-frequency signal emissions.
