package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.repository.JobWorkflowEventDao;
import nl.saxion.e6.recondition.repository.JobWorkflowStateDao;
import org.junit.jupiter.api.Test;

class JobWorkflowPersistencePendingTest {
  private static final String SNAPSHOT = "{\"formatVersion\":1,\"global\":{\"versionId\":\"v1\",\"content\":\"{}\"},\"organization\":null,\"sections\":[]}";

  @Test
  void recordsPendingAnswerAndReviewAndRejectsOtherEvents() throws Exception {
    var writer = new JobWorkflowPersistence();
    var revisions = mock(JobRevisionBoundary.class);
    var states = mock(JobWorkflowStateDao.class);
    var events = mock(JobWorkflowEventDao.class);
    var job = mock(Job.class);
    var id = UUID.randomUUID();
    var cursor = new WorkflowCursor("occurrence", "rule");
    when(revisions.lock(id, 1)).thenReturn(Optional.of(job));
    when(states.findSnapshot(id)).thenReturn(Optional.empty());
    inject(writer, "revisions", revisions);
    inject(writer, "states", states);
    inject(writer, "events", events);
    var empty = new WorkflowInvalidation(List.of());

    writer.write(id, 1, 0, SNAPSHOT, WorkflowLifecycle.PENDING_EVIDENCE, cursor, "ANSWER", List.of(), empty);
    verify(events).appendPendingAnswer(id);
    var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.SCRAP_DEVICE,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "reason");
    writer.write(id, 1, 0, SNAPSHOT, WorkflowLifecycle.PENDING_EVIDENCE, cursor, "REVIEW", List.of(), empty, review);
    verify(events).appendReview(id, "SCRAP_DEVICE", "NORMAL", "occurrence", "rule", "issuer", "subject", "reason", true);
    assertThrows(IllegalArgumentException.class, () -> writer.write(id, 1, 0, SNAPSHOT,
        WorkflowLifecycle.PENDING_EVIDENCE, cursor, "HOLD", List.of(), empty));
  }

  private static void inject(Object target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}