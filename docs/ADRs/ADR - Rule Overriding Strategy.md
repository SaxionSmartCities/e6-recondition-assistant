# ADR: Rule Overriding Strategy - Version vs Section Level

> **Review status: Proposed; needs review.** See the [ADR index](index.md). Section-to-rule links exist in the code, but this does not establish approval of this proposal or all its resolution semantics. The [workflow model](../design/workflow-model.md) permits mixed rule types within a section; do not infer a single allowed type from the [section-type analysis](../analysis/sectionType_vs_ruleType_Analysis.md).

## Status
Proposed

## Context
The system uses a layered configuration model where a "Global Base Configuration" can be overridden by "Organization-specific" or "Site-specific" configurations. A key component of these configurations is the set of `Rules` (Safety Gates, Inspection Points, etc.) applied to a device family.

The earlier model linked `ConfigurationVersion` directly to `Rules` via `ConfigVersionRule`. The model also includes `ConfigurationSection`, which defines logical groupings (e.g., 'safety', 'inspection') and specifies an `override_mode` (e.g., `INHERIT`, `REPLACE`, `MERGE`).

The challenge is deciding where to anchor the relationship between rules and the configuration to best support the tiered override requirements.

## Decision Drivers
1.  **Granularity of Overrides**: Ability to override specific sections of rules without replacing the entire set.
2.  **Model Consistency**: Alignment with the `ConfigurationSection` and its `override_mode` logic.
3.  **Resolution Complexity**: The effort required to compute the "effective" ruleset at runtime.
4.  **UI/UX for Admins**: How easily a non-technical user can manage rules within logical buckets.
5.  **Deduplication**: Minimizing redundant data when only a few rules change between layers.

## Considered Options

### 1. Link Rules to ConfigurationVersion (Historical/Simplified)
Rules are associated directly with the version via a join table (`ConfigVersionRule`), and sections are treated as metadata or labels on the rules. This approach typically relies on flags like `isLocalOverride` on each link to track changes.
-   **Pros**: 
    -   Simpler database schema (fewer joins to fetch all rules).
    -   Flat list of rules is easier to order globally.
-   **Cons**:
    -   `override_mode` in `ConfigurationSection` becomes harder to apply. To override "Safety" rules, the system must filter rules by some "section" attribute and then apply logic.
    -   **Redundancy/Inconsistency**: Requires managing both section-level `override_mode` and rule-level `isLocalOverride` flags, which can lead to conflicting states.

### 2. Link Rules to ConfigurationSection
Rules are associated with a specific `ConfigurationSection`. `ConfigurationSection` objects with the same `sectionKey` across different layers (Global vs. Org) are matched to resolve overrides using the section's `override_mode`.
-   **Pros**:
    -   **Strict Logical Separation**: Rules are naturally scoped to their sections.
    -   **Direct Override Mapping**: The `override_mode` on the `ConfigurationSection` (e.g., `REPLACE` the safety section, but `MERGE` the inspection section) has a direct target.
    -   **Simplified Logic**: Eliminates the need for rule-level flags like `isLocalOverride`, as the override intent is captured at the section level.
    -   **Better Data Integrity**: Ensures a rule always belongs to a defined section.
-   **Cons**:
    -   **Increased Join Complexity**: Requires joining `ConfigurationVersion` -> `ConfigurationSection` -> `SectionRuleLink`.
    -   **Management Overhead**: Creating a new version requires cloning section records to maintain the parent-child relationship and structural metadata.

## Decision
We decided to move towards **linking Rules to ConfigurationSection** (Option 2).

## Justification
1.  **Alignment with Section Semantics**: The `ConfigurationSection` was designed to be the unit of overriding. By placing rules inside sections, we make the `override_mode` (INHERIT, REPLACE, MERGE) meaningful and actionable for rules.
2.  **Explicit Orchestration over Implicit Flags**: Shifting from individual rule-level flags (`isLocalOverride`) to section-level modes (`override_mode`) provides better visibility into the administrative intent.
3.  **Scalability of Configuration**: As the number of rules grows, managing them in a single flat list per version becomes unwieldy. Sections provide the necessary structure for both the UI and the resolution engine.
4.  **Multi-layer Support**: This approach allows an Organization to keep the Global "Safety" rules (`INHERIT`) while providing their own "Additional Inspections" (`APPEND` or `MERGE`), which is a primary requirement for the layered model.

## Consequences
-   **Schema Change**: `ConfigSectionRule` links `ConfigurationSection` and `Rule`.
-   **Resolution Engine**: The engine must now group by `sectionKey` and apply the `override_mode` logic specifically to the collection of rules within that key.
-   **UI Update**: The configuration editor must be updated to show rules nested within sections.
-   **Migration**: Any mapping of existing rule links to sections requires review against the workflow model; a rule type does not determine its section.
