# Technical Solution Architecture Recommendations

This document outlines the proposed technical architecture for the **Guided Reconditioning Application**, designed to fulfill the requirements of the MVP and Functional Specifications.

## 1. Core Principles
The architecture is centered on the principle of **"Replacing skill with system"**. It leverages **Temporal** for robust workflow orchestration and **PostgreSQL** for a hybrid relational/document data model.

---

## 2. System Component Architecture

The system is divided into four primary layers:

### 2.1 Orchestration Layer (Temporal)
*   **Workflow Engine:** Manages long-running, stateful reconditioning jobs. Enforces linear progression, mandatory steps, and system-controlled routing.
*   **State Management:** Automatically persists the state of each job (e.g., current step, answers provided, evidence captured), ensuring resilience against system failures.

### 2.2 Business Logic Layer (Activities)
*   **Activity Workers:** Stateless components executing non-deterministic operations (I/O). This includes database interactions, image metadata processing, and external notifications.
*   **Rule Engine Activity:** Evaluates safety and quality rules (e.g., triggering a job lock if a safety question is answered negatively).

### 2.3 Configuration Service (Jakarta EE / CDI)
*   **Layered Resolver:** A specialized service that merges "Global Base" and "Organization-level" configurations at runtime.
*   **Effective Config Provider:** Delivers a resolved, "flattened" configuration to the Temporal Workflows at the start of each job.

### 2.4 Persistence Layer (PostgreSQL)
*   **Relational Storage:** For high-integrity data: Users (identity references), Organizations, and Job audit records.
*   **Document Storage (JSONB):** For flexible data: Dynamic checklists, device-specific instructions, and rule payloads.

### 2.5 Security & Authentication (OIDC/JWT)
*   **Authentication:** Delegated to an external OpenID Connect (OIDC) provider (e.g., Keycloak, Service Hub).
*   **Authorization:** REST endpoints are protected using **Jakarta Security** and **MicroProfile JWT Authentication**.
*   **Token Validation:** The backend validates incoming JWTs against the OIDC provider's public keys.
*   **Identity Propagation:** User identity and roles are extracted from JWT claims and used for RBAC.

---

## 3. Data Strategy (PostgreSQL)

To support the **Layered Configuration Management** requirement while maintaining high performance:

*   **Immutable Versioning:** Each configuration change results in a new `configuration_version`. Workflows reference a specific version ID to ensure consistency throughout the job lifecycle.
*   **Shared Rule Repository:** Definitions for Safety Gates and Inspection Points are stored in normalized tables to prevent duplication and allow cross-family reuse.
*   **JSONB Flattening:** At job initialization, the resolved configuration (Global + Overrides) is flattened into a single JSONB payload. This avoids complex recursive joins during workflow execution.
*   **Audit Logging:** Every state transition and operator action is recorded in a dedicated audit table, linked to the `operator_id`, `device_id`, and the specific `workflow_version_id` used.

---

## 4. Workflow Integration Pattern

The interaction between the UI and the backend follows a **Signal-Driven** pattern:

1.  **Job Start:** UI triggers the creation of a `ReconditionerWorkflow` via a REST endpoint.
2.  **Waiting State:** The workflow presents a step to the operator and enters a `Workflow.await` state.
3.  **Operator Signal:** When the operator completes a task (e.g., "Visual Inspection"), the UI sends a **Signal** containing the data/evidence.
4.  **Automatic Decisioning:** The workflow resumes, validates the input via an activity, and determines the next step (Proceed, Retest, or Escalate).
5.  **Supervisor Intervention:** For escalated jobs, a Supervisor sends an "Unlock" or "Redirect" signal, accompanied by a mandatory justification string stored in the audit log.

---

## 5. Summary of Benefits

*   **Deterministic Workflows:** Temporal ensures operators cannot bypass safety or quality gates.
*   **Device Agnostic:** Support for new devices is achieved via configuration (Postgres rows) rather than code changes.
*   **Scalability:** Independent scaling of Workers and the Jakarta EE application server.
*   **Compliance:** Full traceability of every action, meeting regulatory and quality assurance requirements.
