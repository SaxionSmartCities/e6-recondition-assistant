package nl.saxion.e6.recondition.service;

import io.temporal.client.WorkflowClient;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.reconditioner.workflow.JobSearchAttributes;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;

@ApplicationScoped
public class JobEvidenceService {
  public static final int MAX_BYTES = 5 * 1024 * 1024;
  @Inject JobAuthorization authorization;
  @Inject WorkflowClient workflowClient;
  @Inject EntityManager em;

  public record Metadata(String evidenceId, String jobId, Long organizationId,
                         String contentType, String sha256, int size) {}
  public record Evidence(Metadata metadata, byte[] bytes) {}

  @Transactional
  public Metadata upload(String jobId, String evidenceId, String contentType, byte[] bytes) {
    User user = authorization.authorizeJob(jobId, false);
    long organizationId = organization(jobId, user);
    String id = canonicalId(evidenceId);
    validate(contentType, bytes);
    String sha = sha256(bytes);
    em.createNativeQuery("insert into job_evidence (evidence_id, job_id, organization_id, created_by, content_type, content_sha256, content_bytes) values (:id, :job, :org, :actor, :type, :sha, :bytes) on conflict (evidence_id) do nothing")
        .setParameter("id", id).setParameter("job", jobId).setParameter("org", organizationId)
        .setParameter("actor", user.getId()).setParameter("type", contentType)
        .setParameter("sha", sha).setParameter("bytes", bytes).executeUpdate();
    Evidence existing = load(id);
    if (!existing.metadata().jobId().equals(jobId)
        || !existing.metadata().organizationId().equals(organizationId)
        || !existing.metadata().contentType().equals(contentType)
        || !existing.metadata().sha256().equals(sha)) {
      throw new ClientErrorException("Evidence identifier already used", 409);
    }
    return existing.metadata();
  }

  public Evidence get(String jobId, String evidenceId) {
    User user = authorization.authorizeJob(jobId, false);
    long organizationId = organization(jobId, user);
    Evidence evidence = load(canonicalId(evidenceId));
    if (!evidence.metadata().jobId().equals(jobId)
        || !evidence.metadata().organizationId().equals(organizationId)) {
      throw new NotFoundException("Evidence not found");
    }
    return evidence;
  }

  public void validateReferences(String jobId, List<String> references) {
    if (references == null) return;
    for (String reference : references) {
      get(jobId, reference);
    }
  }

  private long organization(String jobId, User user) {
    var description = workflowClient.newUntypedWorkflowStub(jobId).describe();
    if (description == null || !ReconditionerWorkflow.class.getSimpleName().equals(description.getWorkflowType())
        || description.getTypedSearchAttributes() == null) {
      throw new ForbiddenException("Job ownership unavailable");
    }
    Long id = description.getTypedSearchAttributes().get(JobSearchAttributes.ORGANIZATION_ID);
    boolean admin = user.getRoles().stream().anyMatch("administrator"::equalsIgnoreCase);
    if (id == null || (!admin && (user.getOrganization() == null
        || !Objects.equals(id, user.getOrganization().getId())))) {
      throw new ForbiddenException("Job access denied");
    }
    return id;
  }

  private Evidence load(String id) {
    List<?> rows = em.createNativeQuery("select job_id, organization_id, content_type, content_sha256, content_bytes from job_evidence where evidence_id = :id")
        .setParameter("id", id).getResultList();
    if (rows.isEmpty()) throw new NotFoundException("Evidence not found");
    Object[] row = (Object[]) rows.get(0);
    byte[] bytes = (byte[]) row[4];
    return new Evidence(new Metadata(id, (String) row[0], ((Number) row[1]).longValue(),
        (String) row[2], (String) row[3], bytes.length), bytes);
  }

  private static String canonicalId(String value) {
    try {
      UUID id = UUID.fromString(value);
      if (!id.toString().equals(value)) throw new IllegalArgumentException();
      return value;
    } catch (RuntimeException e) {
      throw new BadRequestException("Evidence ID must be a canonical UUID");
    }
  }

  private static void validate(String type, byte[] bytes) {
    if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) {
      throw new BadRequestException("Evidence must be between 1 byte and 5 MiB");
    }
    boolean jpeg = bytes.length >= 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216 && (bytes[2] & 255) == 255;
    boolean png = bytes.length >= 8 && java.util.Arrays.equals(java.util.Arrays.copyOf(bytes, 8),
        new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10});
    if (!("image/jpeg".equals(type) && jpeg) && !("image/png".equals(type) && png)) {
      throw new BadRequestException("Only JPEG and PNG evidence is accepted");
    }
  }

  private static String sha256(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
