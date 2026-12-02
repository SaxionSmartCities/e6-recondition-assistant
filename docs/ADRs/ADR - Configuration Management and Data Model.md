# ADR: Configuration Management and Data Model

> **Review status: Needs review.** See the [ADR index](index.md). The accepted shared-rule direction is recorded below, but its version-to-rule relationship needs reconciliation with section-to-rule links. The [workflow model](../design/workflow-model.md) permits mixed rule types in a section; the restrictive [section-type analysis](../analysis/sectionType_vs_ruleType_Analysis.md) is not authoritative for workflow behavior.

## Status
Accepted

## Context
The "Guided Reconditioning Application" must support a diverse range of household electrical and electronic devices. According to the [High-level Requirements](../requirements/High_level_requirements.md) and [Functional Requirements](../requirements/Functional_Requirements.md), the configuration system must:
- Support **~40 different device families** (e.g., vacuum cleaners, kettles, power tools).
- Enable a **layered configuration model** (Global Base Configuration + Organization-specific Overrides).
- Manage **versioning and immutability** for all configurations to ensure auditability.
- Support a **multi-stage lifecycle** (Draft, Pending Approval, Approved, Published).
- Facilitate **non-technical user management** via a web interface.
- Maximize **reuse of safety and inspection rules** across different device families to ensure consistency and reduce maintenance.

The primary architectural challenge is selecting a data model that balances storage efficiency, runtime performance (effective configuration resolution), and ease of management (UI and business logic).

## Decision Drivers
1. **Deduplication & Reuse**: Ability to share identical safety rules (e.g., "Mains Cable Check") across multiple device families without data explosion.
2. **Granular Auditability**: Tracking exactly which specific rule was modified, by whom, and when.
3. **UI Complexity**: Ease of building a web-based management tool for non-technical administrators to configure layers and overrides.
4. **Maintenance Burden**: Effort required to update a universal regulatory rule across all 40+ families.
5. **Resolution Complexity**: The performance and logic required to compute the "effective" configuration for an operator at runtime.

## Considered Options

### 1. Immutable Snapshot Model (Full Relational)
Every version of a configuration contains a full copy of every rule and setting.
- **Pros**: Simple SQL queries; zero resolution logic (just fetch by version ID).
- **Cons**: Massive data redundancy; adding one rule to a base set requires cloning many rows for every family; 
  extremely hard to propagate global changes.

### 2. JSONB-Native Document Model
Store the entire configuration as a single JSONB blob per version.
- **Pros**: Flexible schema; fast inserts; simple "deep merge" logic for layering.
- **Cons**: Coarse audit trails ("the JSON changed"); complex UI development (requires dynamic form builders and visual diffing); high redundancy across families as identical JSON snippets are duplicated.

### 3. Shared Rule Model (Normalized Repository)
Rules are stored in a central repository (Definitions) and linked to Configuration Versions via Join Tables.
- **Pros**:
    - **Perfect Deduplication**: One row in the database serves 40+ families.
    - **Centralized Updates**: Updating a library rule propagates to all families referencing it.
    - **Predictable UI**: Maps directly to relational entities, making forms easier to build.
    - **Granular Audit**: Link-level change tracking.
- **Cons**:
    - **Resolution Overhead**: Requires complex SQL joins or multi-step queries at runtime to resolve the effective configuration.
    - **Lifecycle Management**: Complexity in managing shared entity states (e.g., can I edit a rule used by 10 families?).

## Decision: Shared Rule Model (Normalized Repository)
We have chosen the **Shared Rule Model** as the primary strategy for configuration management and data modeling.

### Justification
1. **Scaling across Families**: With ~40 device families likely sharing 70-80% of safety and inspection logic, the Shared Rule Model prevents a "data explosion" and ensures that safety-critical standards are applied consistently.
2. **Management Interface**: As the system is intended for non-technical administrators, the "Normalized" approach allows the UI to present rules as distinct, manageable objects rather than abstract text in a JSON blob.
3. **Audit Readiness**: The requirement for immutable records and multi-stage approvals is better served by a model where every link and definition is a distinct database resource.
4. **Consistency**: Global regulatory changes (e.g., new safety warnings) can be implemented in the central library, significantly reducing the maintenance burden compared to searching and replacing text in JSON blobs.

## Consequences
- **Effective Configuration Resolution**: We might need to implement a robust resolution engine (likely using JSONB 
  as a caching layer for the "Effective Payload") to avoid heavy SQL joins during high-frequency workflow executions.
- **Versioning Complexity**: Every change to a rule link or definition must result in a new configuration version to maintain immutability.
- **Library Governance**: We need clear ownership and impact analysis tools to ensure that editing a shared rule doesn't unintentionally break workflows for multiple organizations or families.
- **SQL Requirements**: The persistence layer (Postgres) will require careful indexing on join tables and version status fields.
