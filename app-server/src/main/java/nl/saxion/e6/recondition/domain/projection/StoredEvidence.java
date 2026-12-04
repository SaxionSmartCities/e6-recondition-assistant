package nl.saxion.e6.recondition.domain.projection;

public record StoredEvidence(String jobId, long organizationId, String contentType,
                             String sha256, byte[] bytes) {}