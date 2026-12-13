package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Optional;
import java.util.UUID;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.FileDescriptor;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.StagedWorkflowEvidenceDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StagedWorkflowEvidenceServiceTest {
  @Mock JobAuthorization authorization;
  @Mock JobRevisionBoundary revisions;
  @Mock JobDao jobs;
  @Mock StagedWorkflowEvidenceDao evidence;
  @Mock FileManager files;
  @Mock TransactionSynchronizationRegistry transactions;
  @InjectMocks StagedWorkflowEvidenceService service;
  UUID id = UUID.randomUUID();
  Long jobId = 1L;
  byte[] jpeg;
  User actor;

  @BeforeEach void setup() throws Exception {
    var output = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), "jpeg", output);
    jpeg = output.toByteArray();
    var org = new Organization(); org.setId(10L);
    actor = new User(); actor.setId(7L); actor.setOrganization(org);
    lenient().when(authorization.access(false)).thenReturn(actor);
  }

  @Test void rejectsInvalidInput() {
    assertThrows(BadRequestException.class, () -> service.stagePreStart(id, "token", EvidenceContext.FINAL, "image/jpeg", jpeg));
    assertThrows(BadRequestException.class, () -> service.stagePreStart(id, "bad token", EvidenceContext.INTAKE, "image/jpeg", jpeg));
    assertThrows(BadRequestException.class, () -> service.stagePreStart(id, "token", EvidenceContext.INTAKE, "image/png", jpeg));
    assertThrows(BadRequestException.class, () -> service.stagePreStart(id, "token", EvidenceContext.INTAKE, "image/jpeg", new byte[] {(byte) 255, (byte) 216, (byte) 255, 1}));
    assertThrows(BadRequestException.class, () -> service.stagePreStart(id, "token", EvidenceContext.INTAKE, "image/jpeg", new byte[StagedWorkflowEvidenceService.MAX_BYTES + 1]));
    verifyNoInteractions(evidence);
  }

  @Test void rejectsUnauthorizedAndMissingWorkflow() {
    when(revisions.lock(jobId, 10)).thenReturn(Optional.empty());
    assertThrows(ForbiddenException.class, () -> service.stageJob(id, jobId, 0, EvidenceContext.DEFECT, "image/jpeg", jpeg));
    verifyNoInteractions(evidence);
  }

  @Test void rejectsClosedAndStaleJobsBeforeFileCreation() {
    var job = mock(Job.class);
    var payload = mock(ConfigurationPayload.class);
    when(payload.getPayload()).thenReturn("snapshot");
    when(job.getConfigurationPayload()).thenReturn(payload);
    when(job.getOrganizationId()).thenReturn(10L);
    when(revisions.lock(jobId, 10)).thenReturn(Optional.of(job));
    when(evidence.reserve(any())).thenReturn(true);
    when(job.getStatus()).thenReturn(nl.saxion.e6.recondition.domain.JobStatus.COMPLETED, nl.saxion.e6.recondition.domain.JobStatus.IN_PROGRESS);
    assertThrows(ClientErrorException.class, () -> service.stageJob(id, jobId, 0, EvidenceContext.FINAL, "image/jpeg", jpeg));
    doThrow(new OptimisticLockException()).when(revisions).requireRevision(job, 0);
    assertThrows(OptimisticLockException.class, () -> service.stageJob(id, jobId, 0, EvidenceContext.DEFECT, "image/jpeg", jpeg));
    verifyNoInteractions(files);
  }

  @Test void conflictingReplayIsRejected() {
    when(evidence.reserve(any())).thenReturn(false);
    when(evidence.find(id)).thenReturn(new StagedWorkflowEvidenceDao.Entry(id, 10, 7, "another", null,
        EvidenceContext.INTAKE, "image/jpeg", "different", 1L, null, null));
    assertEquals(409, assertThrows(ClientErrorException.class,
        () -> service.stagePreStart(id, "token", EvidenceContext.INTAKE, "image/jpeg", jpeg)).getResponse().getStatus());
    verifyNoInteractions(files);
  }

  @Test void stagesJobAndReturnsFileMetadataAndRevision() throws Exception {
    var job = mock(Job.class);
    var payload = mock(ConfigurationPayload.class);
    when(payload.getPayload()).thenReturn("snapshot");
    when(job.getConfigurationPayload()).thenReturn(payload);
    when(job.getOrganizationId()).thenReturn(10L);
    when(job.getStatus()).thenReturn(nl.saxion.e6.recondition.domain.JobStatus.IN_PROGRESS);
    when(job.getVersion()).thenReturn(4L);
    when(revisions.lock(jobId, 10)).thenReturn(Optional.of(job));
    when(evidence.reserve(any())).thenReturn(true);
    when(files.getPath(any())).thenReturn(Path.of("test-file"));
    when(files.create(any())).thenAnswer(invocation -> {
      FileDescriptor file = invocation.getArgument(0);
      file.setId(5L); file.setFileSize(jpeg.length); file.setWidth(2); file.setHeight(3);
      return file;
    });
    var result = service.stageJob(id, jobId, 3, EvidenceContext.DEFECT, "image/jpeg", jpeg);
    assertEquals(4L, result.revision());
    assertEquals(EvidenceContext.DEFECT, result.context());
    assertEquals(jpeg.length, result.size());
    assertEquals(2, result.width());
    assertFalse(result.filePath().isBlank());
    verify(authorization).authorizeEvidence(actor, job);
    verify(revisions).requireRevision(job, 3);
    verify(job).markWorkflowWrite();
    verify(jobs).flush();
    verify(evidence).complete(id, 5L, 4L);
    var sync = ArgumentCaptor.forClass(Synchronization.class);
    verify(transactions).registerInterposedSynchronization(sync.capture());
    sync.getValue().afterCompletion(Status.STATUS_COMMITTED);
  }

  @Test void exactPreStartReplayReturnsOriginalMetadata() throws Exception {
    var file = FileDescriptor.newFile("image/jpeg");
    file.setId(5L); file.setFileSize(jpeg.length);
    String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jpeg));
    when(evidence.reserve(any())).thenReturn(false);
    when(evidence.find(id)).thenReturn(new StagedWorkflowEvidenceDao.Entry(id, 10, 7, "token", null,
        EvidenceContext.INTAKE, "image/jpeg", sha, 5L, null, null));
    when(files.load(any())).thenReturn(Optional.of(file));
    var result = service.stagePreStart(id, "token", EvidenceContext.INTAKE, "image/jpeg", jpeg);
    assertEquals(file.getResource(), result.filePath());
    assertNull(result.revision());
    verify(files, never()).create(any());
  }
}