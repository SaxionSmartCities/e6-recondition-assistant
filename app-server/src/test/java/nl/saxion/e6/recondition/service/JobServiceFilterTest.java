package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionCount;
import io.temporal.client.WorkflowExecutionMetadata;
import io.temporal.common.SearchAttributes;
import java.util.List;
import nl.saxion.e6.recondition.domain.JobExecutionStatus;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobServiceFilterTest {
  @Mock private WorkflowClient client;
  @Mock private WorkflowExecutionCount count;
  @Mock private JobAuthorization authorization;
  @InjectMocks private JobService service;

  @Test
  void offsetIsAPageIndex() {
    var first = mock(WorkflowExecutionMetadata.class);
    var second = mock(WorkflowExecutionMetadata.class);
    when(count.getCount()).thenReturn(2L);
    when(client.countWorkflows(anyString())).thenReturn(count);
    when(client.listExecutions(anyString())).thenReturn(java.util.stream.Stream.of(first, second));
    when(second.getExecution()).thenReturn(WorkflowExecution.newBuilder().setWorkflowId("second").build());
    when(second.getTypedSearchAttributes()).thenReturn(SearchAttributes.newBuilder().build());
    var result = service.listJobs(new JobFilter(), new Cursor(1, 1));
    assertEquals("second", result.getData().get(0).getJobId());
    assertEquals(2L, result.getTotalCount());
    assertEquals(1, result.getOffset());
  }

  @Test
  void emptyEscalationsReturnAnEmptyPage() {
    when(client.countWorkflows(anyString())).thenReturn(count);
    var result = service.listEscalations(new JobFilter(), new Cursor(10, 0));
    assertEquals(List.of(), result.getData());
    assertEquals(0, result.getTotalCount());
  }

  @Test
  void combinesStatusListsWithClosedFilter() {
    when(client.countWorkflows(anyString())).thenReturn(count);
    JobFilter filter = new JobFilter();
    filter.setExecutionStatus(List.of(JobExecutionStatus.CONTINUED_AS_NEW, JobExecutionStatus.TIMED_OUT));
    filter.setStatus(List.of(JobStatus.INTAKE, JobStatus.IN_PROGRESS));
    service.listJobs(filter, new Cursor(10, 0));
    verify(client).countWorkflows("WorkflowType = 'ReconditionerWorkflow'"
        + " AND ExecutionStatus IN ('ContinuedAsNew','TimedOut')"
        + " AND JobStatus IN ('INTAKE','IN_PROGRESS')");
  }

  @Test
  void emptyListsLeaveDefaultOpenFilterUnchanged() {
    when(client.countWorkflows(anyString())).thenReturn(count);
    JobFilter filter = new JobFilter();
    filter.setExecutionStatus(List.of());
    filter.setStatus(List.of());
    service.listJobs(filter, new Cursor(10, 0));
    verify(client).countWorkflows("WorkflowType = 'ReconditionerWorkflow'");
  }
}