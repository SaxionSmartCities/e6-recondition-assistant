# ADR: Media Reference Association

> **Review status: Needs review.** See the [ADR index](index.md). The hybrid concept, entity names, relationships and runtime resolution described below require reconciliation; this record is not proof of implementation.

## Status
Accepted

## Context
The "Guided Reconditioning Application" uses media assets (photos, videos, documents) to provide instructions and reference material during the reconditioning process. 
At the time of this analysis, the `ConfigurationMediaReference` model was described as linking a `MediaAsset` to a `ConfigurationVersion` and a `section_key`. Current entity relationships differ and need review.

As the system scales to support ~40 device families, many of which share the same safety and inspection rules, we need to decide whether media should remain linked to the configuration version (context-centric) or be linked directly to the rule definition (rule-centric).

## Decision Drivers
1. **Maintenance Efficiency**: Minimize the effort required to update universal instructions (e.g., standard safety checks).
2. **Deduplication**: Avoid redundant links in the database for the same instruction used across multiple families.
3. **Contextual Relevance**: Ensure that the media shown is appropriate for the specific device being handled.
4. **Consistency**: Ensure that regulatory or safety-critical instructions are uniform across all platforms.

## Considered Options

### 1. Historical model: Media linked to ConfigurationVersion + SectionKey
Media references are defined at the version level.

- **Pros**:
    - **Contextual Flexibility**: Allows showing different photos for the same rule (e.g., "Check Cable") depending on the device family (Vacuum vs. Kettle).
    - **Granular Control**: Specific organizations can override photos in their specific versions.
- **Cons**:
    - **High Redundancy**: A universal rule used by 40 families requires 40 identical media reference records.
    - **Maintenance Burden**: Replacing a single safety video requires updates across dozens of configuration versions.

### 2. Proposed Model: Media linked to Rule
Media references are defined directly on the shared rule.

- **Pros**:
    - **Perfect Deduplication**: One media link serves all versions and families using that rule.
    - **Centralized Updates**: Updating the media on the rule propagates everywhere instantly.
    - **Consistency**: Guarantees that the same safety standard is visualized identically everywhere.
- **Cons**:
    - **Loss of Specificity**: Difficult to provide device-specific visual aids for generic rules.
    - **Coupling**: Changing a photo for one family might unintentionally affect others sharing the rule.

## Decision: Hybrid Approach (Proposed)
We propose a **Hybrid Model** that leverages the strengths of both approaches.

1. **Default Media on Rule**: Add support for default media assets directly on the `Rule`. This covers the 80% of cases where instructions are universal.
2. **Optional Overrides on ConfigurationMediaReference**: Maintain the `ConfigurationMediaReference` entity but make it optional. It will be used only when a specific `ConfigurationVersion` requires a different or additional visual aid that differs from the rule's default.

### Justification
- **Scalability**: Dramatically reduces the number of database records for standard instructions.
- **Safety**: Ensures that if a regulatory photo changes, it is updated globally by default.
- **Flexibility**: Retains the ability to show device-specific imagery where generic photos would be confusing for the operator.

## Consequences
- **Resolution Logic**: The runtime engine must be updated to first check for version-specific media and fall back to rule-default media if none is found.
- **UI Changes**: The configuration management UI must show both the "Default Rule Media" and the "Version Override Media" to administrators.
- **Data Migration**: Existing references may need to be analyzed to see if they can be moved to rule definitions to reduce clutter.
