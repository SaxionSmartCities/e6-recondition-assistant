# Development Plan: Guided Reconditioning Application

## Overview
The goal of this project is to develop a **Guided Reconditioning Application** that enables non-technical operators to safely and consistently recondition household electrical and electronic devices. The system follows the principle of **"Replacing skill with system"**, using **Temporal** for robust workflow orchestration and **Jakarta EE 11** on **WildFly 40** for business logic and configuration management. The application will feature an **Angular** frontend and a **PostgreSQL** database (utilizing both relational and JSONB storage) to support a highly flexible, device-agnostic configuration model.

---

## Phases and Main Steps

### Phase 1: Infrastructure and Base Environment Setup
1.  **Database Provisioning**: Set up PostgreSQL and define the initial schema for Users, Organizations, and the immutable Configuration Versioning system.
2.  **WildFly & Jakarta EE Configuration**: Configure the WildFly 40 application server, including DataSources and CDI setup.
3.  **Temporal Server Setup**: Ensure a Temporal development environment is available and integrated with the Jakarta EE application.
4.  **Angular Workspace Initialization**: Set up the frontend project with a mobile/tablet-friendly design.

### Phase 2: Configuration Service & Layered Resolution
1.  **Configuration Domain Implementation**: Develop the persistence layer for Device Families, Rules (Safety Gates, Inspection Points), and Actions.
2.  **Layered Resolver Development**: Implement the logic to merge "Global Base" and "Organization-level" configurations.
3.  **Effective Config API**: Create REST endpoints to deliver flattened, resolved JSONB configurations to the frontend and Temporal workflows.
4.  **Admin UI (Basics)**: Develop interfaces for managing device categories and their associated rules/instructions.

### Phase 3: Core Workflow Orchestration (Temporal)
1.  **Reconditioning Workflow Definition**: Implement the `ReconditionerWorkflow` logic (Linear progression, mandatory steps).
2.  **Activity Worker Implementation**: Develop stateless activities for database interactions, image metadata processing, and rule evaluation.
3.  **Signal Handling Integration**: Implement the mechanism for the UI to send data/evidence signals to the running workflow.
4.  **State Management & Recovery**: Ensure workflow state persists across system restarts and handles long-running "Waiting" states.

### Phase 4: Guided Operator Interface (Angular)
1.  **Job Initialization View**: Implement device identification and "as received" photo capture.
2.  **Dynamic Step Renderer**: Create a UI component that renders instructions, visual media, and constrained input choices based on the current workflow state.
3.  **Evidence Capture Module**: Integrate camera/upload functionality for mandatory photo evidence.
4.  **Safety & Escalation UI**: Implement immediate "Hard Stop" screens and supervisor notification triggers.

### Phase 5: Supervisor & Audit Functions
1.  **Escalation Management**: Develop a dashboard for Supervisors to review, unlock, or redirect stalled jobs with mandatory justification.
2.  **Immutable Audit Log**: Ensure all state transitions and operator actions are recorded in the PostgreSQL audit tables.
3.  **Quality Dashboards**: Implement monitoring for failure rates, common escalation points, and operator performance.

---

## Dependencies, Risks, and Considerations

### Dependencies
- **Temporal Server**: The application's core logic relies entirely on the availability of the Temporal cluster.
- **Visual Content Asset Store**: A reliable storage solution (e.g., S3 or local storage) is needed for the high volume of instruction images and evidence photos.
- **Jakarta EE / WildFly Compatibility**: Ensuring smooth integration between the Temporal Java SDK and Jakarta CDI within the WildFly environment.

### Risks
- **Workflow Determinism**: High risk of breaking Temporal's determinism rules during development, leading to replay failures.
- **Performance of JSONB Resolution**: Complex layered configurations might lead to slow resolution times if not indexed/cached properly.
- **Connectivity on Shop Floor**: The application must handle potential network interruptions gracefully, relying on Temporal's durability to resume work.
- **Non-Technical User Adoption**: The UI must be exceptionally intuitive to truly "replace skill with system" without extensive training.

### Key Considerations
- **Immutable Versioning**: Every configuration change must be versioned to prevent breaking in-flight jobs.
- **Mobile-First Design**: Operators will likely use tablets; the UI must be optimized for touch and shop-floor conditions (high contrast, large buttons).
- **Rule Engine Flexibility**: The system must support adding new device categories and safety rules via database entries without requiring redeployments.
