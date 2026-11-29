package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.List;
import nl.saxion.e6.recondition.domain.JobExecutionStatus;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.JobEscalationHistory;
import nl.saxion.e6.recondition.domain.JobExecutionState;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.utils.Cursor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobServiceFilterTest {
  @Mock private JobDao jobs;
  @Mock private JobAuthorization authorization;
  @InjectMocks private JobService service;

  @Test
  void offsetIsAPageIndex() {
    var filter = new JobFilter();
    var cursor = new Cursor(1, 1);
    var id = UUID.randomUUID();
    var job = new Job(id, 4, 1, 3, 5, "COMPLETED", OffsetDateTime.now());
    when(jobs.countQueue(filter, false)).thenReturn(2L);
    when(jobs.queue(filter, cursor, false)).thenReturn(java.util.Collections.singletonList(new Object[] {job, new Device(4, "serial", 6)}));
    var result = service.listJobs(filter, cursor);
    assertEquals(id.toString(), result.getData().get(0).getJobId());
    assertEquals(JobExecutionStatus.COMPLETED, result.getData().get(0).getExecutionStatus());
    assertEquals(2L, result.getTotalCount());
    assertEquals(1, result.getOffset());
  }

  @Test
  void emptyEscalationsReturnAnEmptyPage() {
    var result = service.listEscalations(new JobFilter(), new Cursor(10, 0));
    assertEquals(List.of(), result.getData());
    assertEquals(0, result.getTotalCount());
  }

  @Test
  void scopesBeforeCountingAndRetrievingEscalationHistory() {
    JobFilter filter = new JobFilter();
    filter.setExecutionState(JobExecutionState.CLOSED);
    var cursor = new Cursor(10, 0);
    var time = OffsetDateTime.now();
    var job = new Job(UUID.randomUUID(), 4, 1, 3, 5, "IN_PROGRESS", time);
    var event = new JobEscalationHistory(job.getId(), "ESCALATED", "{}", 3, time);
    doAnswer(invocation -> { filter.setOrganizationId(4L); return null; }).when(authorization).scope(filter, true);
    when(jobs.countQueue(filter, true)).thenReturn(1L);
    when(jobs.queue(filter, cursor, true)).thenReturn(java.util.Collections.singletonList(new Object[] {job, new Device(4, "serial", 6), event}));
    var result = service.listEscalations(filter, cursor);
    assertEquals(4L, filter.getOrganizationId());
    assertEquals(time.toInstant(), result.getData().get(0).getEscalatedAt());
    assertEquals(1L, result.getTotalCount());
    verify(authorization).scope(filter, true);
  }
}