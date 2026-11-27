package nl.saxion.e6.reconditioner.workflow;

/**
 * Input data for starting the Reconditioner workflow.
 *
 * @param jobId Unique identifier of the reconditioning job
 * @param deviceTypeId Unique identifier of the device type
 * @param deviceIdentifier Device serial number or barcode identifier
 * @param operatorId ID of the initiating operator
 * @param organizationId ID of the organization or null for default/global
 * @param configurationPayloadId ID of the pinned configuration snapshot
 */
public record ReconditionerWorkflowInput(
    String jobId,
    Long deviceTypeId,
    String deviceIdentifier,
    Long operatorId,
    Long organizationId,
    Long configurationPayloadId) {}
