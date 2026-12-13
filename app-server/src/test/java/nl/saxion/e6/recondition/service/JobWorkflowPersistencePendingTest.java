package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobWorkflowEventDao;
import org.junit.jupiter.api.Test;

class JobWorkflowPersistencePendingTest {
  private static final String SOURCE = "{\"id\":1,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":1,\"displayName\":\"Test\",\"scopeType\":\"GLOBAL\"}}";
  private static final String SNAPSHOT = "{\"formatVersion\":3,\"sourceConfigurations\":[" + SOURCE + "],\"sections\":[]}";

  @Test
  void rejectsMalformedSnapshots() {
    JobWorkflowPersistence.validateSnapshot(SNAPSHOT);
    for (String invalid : List.of("snapshot", "{}", SNAPSHOT + " {}",
        SNAPSHOT.replace("\"formatVersion\":3", "\"formatVersion\":\"3\""),
        SNAPSHOT.replace("\"formatVersion\":3", "\"formatVersion\":1"),
        SNAPSHOT.replace("[" + SOURCE + "]", "[]"),
        "{\"formatVersion\":3,\"sections\":[]}")) {
      assertThrows(IllegalArgumentException.class, () -> JobWorkflowPersistence.validateSnapshot(invalid), invalid);
    }
  }

  @Test
  void recordsPendingAnswerAndReviewAndRejectsOtherEvents() throws Exception {
    var writer = new JobWorkflowPersistence();
    var revisions = mock(JobRevisionBoundary.class);
    var jobs = mock(JobDao.class);
    var events = mock(JobWorkflowEventDao.class);
    var job = mock(Job.class);
    var payload = mock(ConfigurationPayload.class);
    when(payload.getPayload()).thenReturn(SNAPSHOT);
    when(job.getConfigurationPayload()).thenReturn(payload);
    var id = 1L;
    var cursor = new WorkflowCursor("occurrence", "rule");
    when(revisions.lock(id, 1)).thenReturn(Optional.of(job));
    inject(writer, "revisions", revisions);
    inject(writer, "jobs", jobs);
    inject(writer, "events", events);
    var empty = new WorkflowInvalidation(List.of());

    writer.write(id, 1, 0, SNAPSHOT, JobStatus.PENDING_EVIDENCE, cursor, "ANSWER", List.of(), empty);
    verify(events).appendPendingAnswer(id);
    var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.SCRAP_DEVICE,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "reason");
    writer.write(id, 1, 0, SNAPSHOT, JobStatus.PENDING_EVIDENCE, cursor, "REVIEW", List.of(), empty, review);
    verify(events).appendReview(id, "SCRAP_DEVICE", "NORMAL", "occurrence", "rule", "issuer", "subject", "reason", true);
    assertThrows(IllegalArgumentException.class, () -> writer.write(id, 1, 0, SNAPSHOT,
        JobStatus.PENDING_EVIDENCE, cursor, "HOLD", List.of(), empty));
  }

  private static void inject(Object target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}