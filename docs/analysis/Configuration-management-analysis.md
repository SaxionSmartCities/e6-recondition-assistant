# Analysis of Configuration Management Strategies

This document records the analysis and comparison of different strategies for managing layered device configurations within the Reconditioning Assistant project.

## 1. Current Snapshot Model Analysis

### Problem Statement
How many records need to be updated when adding a single safety gate rule to the default (global) set?

### Analysis
Based on the current domain model, the system uses an immutable snapshot approach. Adding a single rule to the default set involves:
1.  **Identifying the Configuration Set**: Locating the `configuration_set` where `organization_id` is `NULL`.
2.  **Creating a New Version**: Inserting a new record into `configuration_version` with an incremented version number.
3.  **Cloning Existing Rules**: All existing `safety_gate`, `inspection_point`, `approved_action`, and `configuration_section` records must be duplicated and linked to the new `configuration_version_id`.
4.  **Inserting the New Rule**: Inserting the specific new `safety_gate` record.
5.  **Updating the Payload**: Generating and inserting a new `configuration_payload` (JSONB) representing the full updated state.
6.  **Audit Logging**: Adding a record to `configuration_change_log`.

**Conclusion**: The current model is highly redundant as it requires full duplication of all rules for every minor change.

---

## 2. Alternative Management Strategies

To improve efficiency, several alternatives were evaluated:

### A. JSONB-Native Document Model
*   **Approach**: Store the entire configuration as a single JSONB document in the `configuration_payload` table, removing the normalized relational tables for rules.
*   **Pros**: Zero cloning of individual rows; simplified schema; faster inserts.
*   **Cons**: Harder to perform granular SQL queries on specific rules across versions.

### B. Delta (Differential) Versioning
*   **Approach**: Store only the changes (diffs) relative to the parent version.
*   **Pros**: Extremely high storage efficiency; explicit change sets.
*   **Cons**: High runtime overhead to reconstruct the effective configuration (replay history).

### C. Shared Rule Model (Normalized Versioning)
*   **Approach**: Decouple rules from specific versions. Use a join table to link `ConfigurationVersion` to `SafetyGateRule` IDs.
*   **Pros**: Perfect deduplication of rule definitions; rules can be reused across hundreds of versions without duplication.
*   **Cons**: More complex backend logic for managing shared entity lifecycles.

---

## 3. Web UI & Business Logic Complexity Comparison

When considering the requirement for a web-based management interface for layered configurations (Base + Overrides), the complexity shifts significantly between models:

| Feature | JSONB-Native Approach | Shared Rule Model |
| :--- | :--- | :--- |
| **UI Form Generation** | **High.** Requires dynamic form builders (JSON Schema). | **Low.** Maps directly to relational entities. |
| **Layer Visualization** | **Very High.** Requires real-time JSON diffing to show overrides. | **Moderate.** Explicitly shows if a rule is "Linked" vs "Local". |
| **Granular Editing** | **Moderate.** Tricky to manage rule ordering/deletion in a blob. | **Low.** Standard CRUD on specific rule resources. |
| **Audit Trail** | **Coarse.** Shows that a "JSON changed." | **Granular.** Shows exactly which Rule ID was modified. |
| **Resolution Logic** | **Moderate.** Simple `deep_merge` code. | **High.** Requires complex SQL joins/queries at runtime. |
| **API Design** | **Document-based.** Simple but can be slow for large configs. | **Resource-based.** Granular endpoints; allows partial updates. |

---

## 4. Multi-Family Reuse Analysis

### Assumption
Many device families (e.g., Vacuum Cleaners, Power Tools, Coffee Machines) will share identical safety rules (e.g., "Mains Cable Damage") and inspection points (e.g., "Housing Integrity").

### Impact on JSONB-Native Model
*   **Redundancy**: The same safety rule JSON snippet is duplicated across every `configuration_payload` of every version of every device family.
*   **Maintenance Burden**: If a regulatory safety question changes slightly, the system must perform a "search-and-replace" across hundreds of JSON blobs or wait for each family to be manually updated.

### Impact on Shared Rule Model
*   **Standard Rule Library**: Rules are stored in a central "library" (`safety_gate_definition`, `inspection_point_definition`). Device families simply link to these existing definitions.
*   **Efficiency**: One single row in the database can serve 50 different device families.
*   **Centralized Updates**: Updating a "Standard Rule" in the library automatically propagates to all families referencing that rule (depending on versioning strategy).

### Comparison Matrix: Multi-Family Scaling

| Scaling Factor | JSONB-Native | Shared Rule Model |
| :--- | :--- | :--- |
| **Storage Growth** | O(Families * Rules) | O(Unique Rules + Links) |
| **Global Change Implementation** | Hard (Batch Update Blobs) | Easy (Update Central ID) |
| **Cross-Family Reporting** | Very Hard (JSON Parsing) | Very Easy (SQL Join) |

### Refined Recommendation
Given the high likelihood of cross-family rule sharing, the **Shared Rule Model** becomes overwhelmingly superior to the JSONB-Native approach. While it requires more initial backend effort to manage Rule IDs and Join Tables, it prevents a "Data Explosion" as the number of device families grows and ensures that safety-critical standards are applied consistently across the entire product catalog.

---
*Date of Analysis: 2026-06-01*
