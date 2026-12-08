package nl.saxion.e6.recondition.domain.projection;

public record JobStartRequestDetails(long deviceTypeId, String deviceIdentifier, long jobId) {}