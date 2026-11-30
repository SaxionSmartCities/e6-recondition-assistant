package nl.saxion.e6.recondition.domain.workflow;

import java.util.List;

/**
 * Flattened workflow configuration loaded for a specific device type and organization.
 *
 * @param configurationVersionId The configuration version database ID
 * @param schemaVersion The schema version
 * @param sections Ordered list of workflow sections
 */
public record WorkflowConfig(
    Long configurationVersionId,
    String schemaVersion,
    List<WorkflowSectionConfig> sections) {}
