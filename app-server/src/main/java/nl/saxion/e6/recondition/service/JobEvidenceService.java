package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.NotFoundException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobEvidenceDao;

@ApplicationScoped
public class JobEvidenceService {
  public static final int MAX_BYTES = 5 * 1024 * 1024;
  @Inject JobAuthorization authorization;
  @Inject JobEvidenceDao evidenceDao;

  public record Metadata(String evidenceId, String jobId, Long organizationId,
                         String contentType, String sha256, int size) {}
  public record Evidence(Metadata metadata, byte[] bytes) {}

  @Transactional
  public Metadata upload(String jobId, String evidenceId, String contentType, byte[] bytes) {
    User user = authorization.authorizeJob(jobId, false);
    String id = canonicalId(evidenceId);
    validate(contentType, bytes);
    var job = authorization.job(jobId, true);
    authorization.authorizeEvidence(user, job);
    authorization.requireLegacyJob(job);
    long organizationId = job.getOrganizationId();
    String sha = sha256(bytes);
    evidenceDao.insertIfAbsent(id, jobId, organizationId, user.getId(), contentType, sha, bytes);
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
    var job = authorization.job(jobId, false);
    authorization.authorizeOwner(user, job);
    return job.getOrganizationId();
  }

  private Evidence load(String id) {
    var stored = evidenceDao.find(id).orElseThrow(() -> new NotFoundException("Evidence not found"));
    byte[] bytes = stored.bytes();
    return new Evidence(new Metadata(id, stored.jobId(), stored.organizationId(),
        stored.contentType(), stored.sha256(), bytes.length), bytes);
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
