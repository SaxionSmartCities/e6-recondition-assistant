# Development Plan: Guided Reconditioning Application

## Overview
The goal of this project is to develop a **Guided Reconditioning Application** using an **Agile methodology**. We focus on delivering incremental value through iterations, starting with a "Walking Skeleton" and expanding functionality in each sprint. The system uses **Temporal** for orchestration and **Jakarta EE 11** for business logic, "replacing skill with system" to enable non-technical operators to safely recondition devices.

---

## Iterations and Incremental Goals

### Iteration 1: Walking Skeleton & Foundation
*Goal: Establish infrastructure and a minimal end-to-end "Device Intake" path.*
1.  **Infrastructure Setup**: Provision PostgreSQL, WildFly 40, and Temporal development environment.
2.  **OIDC & JWT Security**: Configure external OIDC provider integration and implement JWT authentication using MicroProfile JWT.
3.  **Base Domain & Auth Mapping**: Implement Users, Organizations, and mapping of OIDC claims to application roles.
4.  **Basic Intake Workflow**: Implement a minimal Temporal workflow for Device Intake (ID scan + "as received" photo).
5.  **Initial UI**: Mobile-friendly Angular layout with OIDC login integration and a basic Job Initialization view.

### Iteration 2: Core Persistence & Basic Config
*Goal: Establish robust configuration storage and bridge to the UI.*
1.  **Persistence Layer (JPA & JSONB)**: Implement the full JPA domain for `ConfigurationVersion`, `DeviceFamily`, and the JSONB-based `ConfigurationPayload`.
2.  **Configuration Repositories**: Develop repositories for managing immutable configuration versions and their relationships.
3.  **Basic Config API**: Create REST endpoints for fetching specific configuration versions.
4.  **Config-Driven UI Bridge**: Demonstrate the "Dynamic Renderer" by loading a basic "Welcome" or "Info" step from the database configuration.
5.  **Static UI Shell**: Build the navigation and common layout for the Operator interface.

### Iteration 3: Core Safety & Static Inspection
*Goal: Implement the "Safety First" principle, eligibility, and guided observation.*
1.  **Eligibility Decision Tree**: Implement the "Hard Stop" logic to filter devices before they enter safety screening.
2.  **Workflow Versioning**: Implement Temporal's versioning patterns to allow seamless evolution of the reconditioning workflow.
3.  **Configuration Service (V1)**: Logic for identifying the current active configuration for a Device Family.
4.  **Safety Gate Module**: Implement guided safety screening and automatic "Hard Stop" locking logic.
5.  **Visual Inspection**: Develop the step-by-step guided checklist for external device condition.
6.  **Dynamic UI Rendering**: Enhance the Angular app to render all steps dynamically based on configuration.

### Iteration 4: Functional Testing & Issue Resolution
*Goal: Add interactive testing and guidance for fixing common issues.*
1.  **Functional Test Module**: Implement scripted instructions for functional testing and observable outcome recording.
2.  **Corrective Action Guidance**: Develop the logic for approved corrective actions (cleaning, reseating).
3.  **Media & Evidence**: Integrate comprehensive photo evidence capture for defects and finished states.
4.  **Quality Assurance (QA)**: Implement the mandatory finishing checklist and final classification rules.

### Iteration 5: Advanced Configuration & Supervisor Oversight
*Goal: Enable enterprise-scale management and exception handling.*
1.  **Layered Configuration Resolver**: Implement the complex logic for merging Global Base vs. Organization-level overrides.
2.  **Escalation Management**: Support Technician and Supervisor review, unlocking and redirection of escalations in their own organization, with justification and audit records for unlocks and redirects. Implement and verify organization authorization rather than assuming it is enforced.
3.  **Audit & Compliance**: Ensure immutable audit logging of all actions and versions for regulatory requirements.
4.  **Admin Tools**: Build interfaces for managing the complex configuration layers and rule sets.

### Iteration 6: Hardening & "Should Have" Features
*Goal: Address quality-of-life improvements and advanced workflow logic.*
1.  **Risk Profiling & Adaptive Workflows**: Automatically assign risk profiles to adapt safety protocols based on device metadata.
2.  **Evidence & Maintenance Tracking**: Implement replacement logging for parts/consumables and mandatory defect photos.
3.  **Enhanced Testing**: Add qualitative performance prompts (sound/heat) and post-reassembly verification tests.
4.  **Handling Guidance**: Integrate specific physical handling and storage instructions for hazardous devices.

### Iteration 7: "Could Have" Features & Final Polish
*Goal: Enhance user experience and finalize enterprise-grade features.*
1.  **Visual Assistance**: Implement the visual gallery for category selection and a reference library for side-by-side comparisons.
2.  **Governance & Localization**: Build the multi-stage configuration approval workflow and multi-language infrastructure.
3.  **Advanced Monitoring**: Develop management dashboards for performance and quality bottleneck analysis.
4.  **Hardening**: Final end-to-end performance tuning and scenario-based load testing.

---

## Dependencies, Risks, and Considerations

### Dependencies
- **Temporal Server**: The application's core logic relies entirely on the availability of the Temporal cluster.
- **Visual Content Asset Store**: A reliable storage solution (e.g., S3 or local storage) is needed. *Initial local implementation required in Iteration 1 for Intake photos.*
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
