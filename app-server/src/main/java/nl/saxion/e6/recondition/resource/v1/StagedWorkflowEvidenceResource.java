package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.StagedWorkflowEvidenceApi;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.service.JobEvidenceService;
import nl.saxion.e6.recondition.service.StagedWorkflowEvidenceService;

@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class StagedWorkflowEvidenceResource implements StagedWorkflowEvidenceApi {
  @Inject StagedWorkflowEvidenceService evidence;
  @Context HttpHeaders headers;

  @Override
  public Response stagePreStartEvidence(UUID evidenceId, String startToken, String context, File body) {
    try {
      return Response.ok(evidence.stagePreStart(evidenceId, startToken, parseContext(context),
          headers.getHeaderString(HttpHeaders.CONTENT_TYPE), read(body))).build();
    } catch (IOException e) {
      throw new WebApplicationException(e);
    }
  }

  @Override
  public Response stageJobEvidence(Long jobId, UUID evidenceId, Long expectedRevision, String context,
      File body) {
    JobPathId.validate(jobId);
    if (expectedRevision == null) throw new BadRequestException("Revision required");
    try {
      return Response.ok(evidence.stageJob(evidenceId, jobId, expectedRevision, parseContext(context),
          headers.getHeaderString(HttpHeaders.CONTENT_TYPE), read(body))).build();
    } catch (IOException e) {
      throw new WebApplicationException(e);
    }
  }

  private static EvidenceContext parseContext(String context) {
    try {
      return EvidenceContext.valueOf(context);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new BadRequestException("Invalid evidence context");
    }
  }

  private static byte[] read(File body) throws IOException {
    if (body == null) throw new BadRequestException("Image body required");
    try (InputStream input = new FileInputStream(body)) {
      return input.readNBytes(JobEvidenceService.MAX_BYTES + 1);
    }
  }
}