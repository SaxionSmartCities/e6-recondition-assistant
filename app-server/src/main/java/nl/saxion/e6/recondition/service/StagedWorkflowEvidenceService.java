package nl.saxion.e6.recondition.service;

import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javax.imageio.ImageIO;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.FileDescriptor;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobWorkflowStateDao;
import nl.saxion.e6.recondition.repository.StagedWorkflowEvidenceDao;
import nl.saxion.e6.recondition.repository.StagedWorkflowEvidenceDao.Entry;
import org.slf4j.Logger;

@ApplicationScoped
public class StagedWorkflowEvidenceService {
  public static final int MAX_BYTES = 5 * 1024 * 1024;

  public record Result(UUID evidenceId, EvidenceContext context, String filePath, String contentType,
      String sha256, int size, Integer width, Integer height, Long revision) {}

  @Inject JobAuthorization authorization;
  @Inject JobRevisionBoundary revisions;
  @Inject JobDao jobs;
  @Inject JobWorkflowStateDao states;
  @Inject StagedWorkflowEvidenceDao evidence;
  @Inject FileManager files;
  @Inject Logger logger;
  @Resource TransactionSynchronizationRegistry transactions;

  @Transactional(rollbackOn = Exception.class)
  public Result stagePreStart(UUID evidenceId, String startToken, EvidenceContext context, String contentType, byte[] bytes) throws IOException {
    var actor = authorization.access(false);
    if (startToken == null || !startToken.matches("[A-Za-z0-9._~-]{1,128}") || context != EvidenceContext.INTAKE)
      throw new BadRequestException("Valid start token and INTAKE context required");
    validate(evidenceId, contentType, bytes);
    var entry = new Entry(evidenceId, actor.getOrganization().getId(), actor.getId(), startToken, null,
        context, contentType, sha256(bytes), null, null, null);
    return stage(entry, bytes, null);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result stageJob(UUID evidenceId, Long jobId, long expectedRevision, EvidenceContext context, String contentType, byte[] bytes) throws IOException {
    var actor = authorization.access(false);
    if (jobId == null || expectedRevision < 0 || context == null) throw new BadRequestException("Job, revision and context required");
    validate(evidenceId, contentType, bytes);
    var job = revisions.lock(jobId, actor.getOrganization().getId()).orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeEvidence(actor, job);
    if (states.findSnapshot(jobId).isEmpty()) throw new ClientErrorException("Workflow not initialized", 409);
    var entry = new Entry(evidenceId, job.getOrganizationId(), actor.getId(), null, jobId,
        context, contentType, sha256(bytes), null, expectedRevision, null);
    return stage(entry, bytes, job);
  }

  private Result stage(Entry request, byte[] bytes, nl.saxion.e6.recondition.domain.entity.Job job) throws IOException {
    if (!evidence.reserve(request)) {
      var existing = evidence.find(request.id());
      if (existing.organizationId() != request.organizationId() || existing.actorId() != request.actorId()
          || !Objects.equals(existing.startToken(), request.startToken()) || !Objects.equals(existing.jobId(), request.jobId())
          || !existing.context().equals(request.context()) || !existing.contentType().equals(request.contentType())
          || !existing.sha256().equals(request.sha256()) || !Objects.equals(existing.expectedRevision(), request.expectedRevision()))
        throw new ClientErrorException("Evidence identifier already used", 409);
      return result(existing);
    }
    if (job != null) {
      if (List.of(JobStatus.COMPLETED, JobStatus.SCRAPPED, JobStatus.TERMINATED, JobStatus.FAILED).contains(job.getStatus()))
        throw new ClientErrorException("Job is closed", 409);
      revisions.requireRevision(job, request.expectedRevision());
    }
    var descriptor = FileDescriptor.newFile(request.contentType());
    descriptor.setData(bytes);
    var path = files.getPath(descriptor);
    transactions.registerInterposedSynchronization(new Synchronization() {
      public void beforeCompletion() {}
      public void afterCompletion(int status) {
        if (status != Status.STATUS_COMMITTED) {
          try { Files.deleteIfExists(path); } catch (IOException e) { logger.error("Failed to remove rolled back evidence file", e); }
        }
      }
    });
    files.create(descriptor);
    Long revision = null;
    if (job != null) {
      job.markWorkflowWrite();
      jobs.flush();
      revision = job.getVersion();
    }
    evidence.complete(request.id(), descriptor.getId(), revision);
    return metadata(request, descriptor, revision);
  }

  private Result result(Entry entry) {
    var ref = new FileDescriptor();
    ref.setId(entry.fileId());
    var descriptor = files.load(ref).orElseThrow(() -> new IllegalStateException("Staged file missing"));
    return metadata(entry, descriptor, entry.resultRevision());
  }

  private Result metadata(Entry entry, FileDescriptor file, Long revision) {
    return new Result(entry.id(), entry.context(), file.getResource(), entry.contentType(),
        entry.sha256(), file.getFileSize(), file.getWidth(), file.getHeight(), revision);
  }

  private static void validate(UUID id, String type, byte[] bytes) {
    if (id == null || bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES)
      throw new BadRequestException("Evidence UUID and 1 byte to 5 MiB required");
    boolean jpeg = bytes.length >= 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216 && (bytes[2] & 255) == 255;
    boolean png = bytes.length >= 8 && Arrays.equals(Arrays.copyOf(bytes, 8), new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10});
    if (!("image/jpeg".equals(type) && jpeg) && !("image/png".equals(type) && png))
      throw new BadRequestException("Only JPEG and PNG evidence is accepted");
    try {
      if (ImageIO.read(new ByteArrayInputStream(bytes)) == null)
        throw new BadRequestException("Invalid image data");
    } catch (IOException e) {
      throw new BadRequestException("Invalid image data", e);
    }
  }

  private static String sha256(byte[] bytes) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
}