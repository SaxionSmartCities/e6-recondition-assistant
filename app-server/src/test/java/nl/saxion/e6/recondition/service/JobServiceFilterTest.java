package nl.saxion.e6.recondition.service;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionCount;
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
  @InjectMocks private JobService service;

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