package nl.saxion.e6.recondition.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;
import java.util.List;

public class PublicationConflictException extends ClientErrorException {
    public enum Code { STALE_REPORT, AMBIGUOUS_ASSIGNMENTS, GAP_CONFIRMATION_REQUIRED }

    private final Code code;
    private final List<PublicationImpactService.Conflict> conflicts;

    public PublicationConflictException(Code code, String message, List<PublicationImpactService.Conflict> conflicts) {
        super(message, Response.Status.CONFLICT);
        this.code = code;
        this.conflicts = List.copyOf(conflicts);
    }

    public Code code() { return code; }
    public List<PublicationImpactService.Conflict> conflicts() { return conflicts; }
}