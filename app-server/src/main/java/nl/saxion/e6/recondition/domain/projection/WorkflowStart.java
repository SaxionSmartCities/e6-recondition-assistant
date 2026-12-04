package nl.saxion.e6.recondition.domain.projection;

import java.util.UUID;

public record WorkflowStart(long deviceTypeId, String deviceIdentifier, UUID jobId) {}