package nl.saxion.e6.reconditioner.workflow;

import java.util.List;

/**
 * Flattened workflow configuration loaded for a specific device type and organization.
 *
 * @param configurationVersionId The configuration version database ID
 * @param versionNumber The version number
 * @param schemaVersion The schema version
 * @param sections Ordered list of workflow sections
 */
public record WorkflowConfig(
    Long configurationVersionId,
    int versionNumber,
    String schemaVersion,
    List<WorkflowSectionConfig> sections) {}
