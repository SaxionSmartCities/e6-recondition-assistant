package nl.saxion.e6.recondition.domain.projection;

import java.util.UUID;

public record JobStartRequestDetails(long deviceTypeId, String deviceIdentifier, UUID jobId) {}