# Technical Solution Architecture Recommendations

> **Status: Needs review.** See the [design index](index.md) before relying on this document.

This document outlines the proposed technical architecture for the **Guided Reconditioning Application**, designed to fulfill the requirements of the MVP and Functional Specifications.

## 1. Core Principles
The architecture is centered on the principle of **"Replacing skill with system"**. Application services manage job transitions and PostgreSQL stores durable job and configuration data.

---

## 2. System Component Architecture

The system has the following components:

### 2.1 Job state and transitions
*   **Job service:** Handles job creation, step submissions and escalation resolution in application transactions.
*   **State management:** Persists current action and status, attempts, escalation history, idempotency results and audit records in PostgreSQL.

### 2.2 Business logic layer
*   **Transitions:** Application logic evaluates the pinned configuration and submitted outcomes to select the next action or escalation.
*   **Services:** Jakarta EE services handle persistence, authorization and evidence validation. There is no separate job worker or workflow engine in the target deployment.

### 2.3 Configuration Service (Jakarta EE / CDI)
*   **Layered Resolver:** A specialized service that merges "Global Base" and "Organization-level" configurations at runtime.
*   **Effective Config Provider:** Resolves configuration and pins a snapshot for each job.

### 2.4 Persistence Layer (PostgreSQL)
*   **Relational Storage:** For high-integrity data: Users (identity references), Organizations, and Job audit records.
*   **Document Storage (JSONB):** For flexible data: Dynamic checklists, device-specific instructions, and rule 
    payloads. Limit its use, because content is hard to verify, schema can be difficult to maintain. The first version 
    of the application should not use JSONB.

### 2.5 Security & Authentication (OIDC/JWT)
*   **Authentication:** Delegated to an external OpenID Connect (OIDC) provider (e.g., Keycloak, Service Hub).
*   **Authorization:** REST endpoints are protected using **Jakarta Security** and **MicroProfile JWT Authentication**.
*   **Token Validation:** The backend validates incoming JWTs against the OIDC provider's public keys.
*   **Identity Propagation:** User identity and roles are extracted from JWT claims and used for RBAC.

The target role model has four roles: Operators execute the basic workflow; Technicians inherit Operator capabilities and review escalations within their own organization, resolving them using `RESUME` (to `ON_HOLD`), `SCRAP_DEVICE`, `REPAIR`, or `TERMINATE`; Supervisors inherit Technician capabilities within their own organization and manage its configuration, reference media, users and permissions; Administrators are system-wide superusers managing global and organization configuration. Review decisions require justification and an audit record, and safety restrictions still apply. Exact job ownership and approval permissions still need to be specified; configuration privileges must not be used to infer them.

This is a target, not a complete description of enforced access. The [JobService authorization analysis](JobService-authorization.md) is historical and should be checked against the current `JobAuthorization` implementation.

---

## 3. Data Strategy (PostgreSQL)

To support the **Layered Configuration Management** requirement while maintaining high performance:

*   **Configuration snapshot:** Each job references a committed configuration payload, rather than re-resolving the current configuration during each transition.
*   **Shared Rule Repository:** Definitions for Safety Gates and Inspection Points are stored in normalized tables to prevent duplication and allow cross-family reuse.
*   **JSONB Flattening:** At job initialization, the resolved configuration (Global + Overrides) is stored as a snapshot payload.
*   **Audit logging:** Job start, step submission and escalation resolution append audit entries with the authenticated actor.

---

## 4. Job Integration Pattern

The interaction between the UI and the backend uses REST requests and persisted state:

1.  **Job Start:** The UI requests a job and the backend pins its configuration snapshot.
2.  **Current Action:** The backend returns the persisted action to the operator.
3.  **Submission:** The UI submits the outcome and evidence references with an idempotency key.
4.  **Decisioning:** The service validates the input and persists the next action (Proceed, Retest, or Escalate).
5.  **Escalation Review:** A Technician reviews escalated jobs within their own organization; a Supervisor also has Technician capabilities within that organization. An authorized decision (`RESUME` to `ON_HOLD`, `SCRAP_DEVICE`, `REPAIR`, or `TERMINATE`) requires a justification stored in the audit log. Exact job ownership and approval permissions remain to be decided.

---

## 5. Summary of Benefits

*   **Guided progression:** Application transitions enforce supported safety and quality rules.
*   **Device Agnostic:** Support for new devices is achieved via configuration (Postgres rows) rather than code changes.
*   **Operations:** PostgreSQL availability, backup and recovery are essential for durable job state.
*   **Traceability:** Job history and audit records support review; compliance must be verified separately.
