package nl.saxion.e6.reconditioner.workflow;

import io.temporal.activity.ActivityInterface;

/**
 * Activity interface for reconditioning workflow I/O operations.
 *
 * <p>Handles external interactions such as loading effective configuration from the database,
 * recording audit logs to PostgreSQL, and registering media asset references.
 */
@ActivityInterface
public interface ReconditionerActivities {

  /**
   * Loads the pinned configuration snapshot.
   *
   * @param configurationPayloadId Configuration snapshot identifier
   * @return The flattened workflow configuration
   */
  WorkflowConfig loadConfigurationSnapshot(Long configurationPayloadId);

  /**
   * Persists an audit trail entry.
   *
   * @param jobId The job identifier
   * @param stepKey The step key where the action occurred
   * @param actionType The type of action (e.g. INTAKE, STEP_COMPLETED, ESCALATED, UNLOCKED)
   * @param userId The ID of the user performing the action
   * @param detailsJson JSON representation of relevant event details
   */
  void recordAuditTrail(
      String jobId,
      String stepKey,
      String actionType,
      Long userId,
      String detailsJson);

  /**
   * Registers a media asset reference (e.g. photo intake or defect photo).
   *
   * @param jobId The job identifier
   * @param stepKey The step key where the asset was captured
   * @param assetUri The URI or path to the stored media asset
   * @param mediaType The MIME type of the media (e.g. image/jpeg)
   */
  void storeMediaAssetReference(
      String jobId,
      String stepKey,
      String assetUri,
      String mediaType);
}
