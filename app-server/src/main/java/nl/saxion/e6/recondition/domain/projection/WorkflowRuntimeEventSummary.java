package nl.saxion.e6.recondition.domain.projection;

public record WorkflowRuntimeEventSummary(long id, String type, String decision, String priority,
    String occurrence, String rule, String issuer, String subject, String justification,
    boolean outstandingDispositionEvidence, String resolvedDisposition) {}