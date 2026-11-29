package nl.saxion.e6.recondition.domain.workflow;

import java.util.List;

/**
 * Flattened workflow configuration loaded for a specific device type and organization.
 *
 * @param configurationVersionId The configuration version database ID
 * @param versionNumber The version number
 * @param schemaVersion The schema version
 * @param sections Ordered list of workflow sections
 * @param sourceVersionIds Source version IDs, or null when absent from an older activity result
 */
public record WorkflowConfig(
    Long configurationVersionId,
    int versionNumber,
    String schemaVersion,
    List<WorkflowSectionConfig> sections,
    List<Long> sourceVersionIds) {
  public WorkflowConfig(
      Long configurationVersionId,
      int versionNumber,
      String schemaVersion,
      List<WorkflowSectionConfig> sections) {
    this(configurationVersionId, versionNumber, schemaVersion, sections, null);
  }
}
