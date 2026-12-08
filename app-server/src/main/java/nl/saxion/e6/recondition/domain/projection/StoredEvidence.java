package nl.saxion.e6.recondition.domain.projection;

public record StoredEvidence(long jobId, long organizationId, String contentType,
                             String sha256, byte[] bytes) {}