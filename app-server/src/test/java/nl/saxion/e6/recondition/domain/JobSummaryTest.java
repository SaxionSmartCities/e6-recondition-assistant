package nl.saxion.e6.recondition.domain;
import nl.saxion.e6.recondition.domain.projection.JobSummary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import org.junit.jupiter.api.Test;

class JobSummaryTest {

  @Test
  void testNoArgConstructorAndSetters() {
    JobSummary summary = new JobSummary();
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    summary.setJobId("job-123");
    summary.setExecutionStatus(JobExecutionStatus.RUNNING);
    summary.setStartTime(now);
    summary.setExecuteTime(now.plusSeconds(10));
    summary.setCloseTime(now.plusSeconds(300));
    summary.setJobStatus(JobStatus.IN_PROGRESS);
    summary.setDeviceId("DEV-999");
    summary.setDeviceTypeId(10L);
    summary.setDeviceFamily("01");
    summary.setAssignedOperatorId(1L);
    summary.setOrganizationId(2L);

    assertEquals("job-123", summary.getJobId());
    assertEquals(JobExecutionStatus.RUNNING, summary.getExecutionStatus());
    assertEquals(now, summary.getStartTime());
    assertEquals(now.plusSeconds(10), summary.getExecuteTime());
    assertEquals(now.plusSeconds(300), summary.getCloseTime());
    assertEquals(JobStatus.IN_PROGRESS, summary.getJobStatus());
    assertEquals("DEV-999", summary.getDeviceId());
    assertEquals(10L, summary.getDeviceTypeId());
    assertEquals("01", summary.getDeviceFamily());
    assertEquals(1L, summary.getAssignedOperatorId());
    assertEquals(2L, summary.getOrganizationId());
  }

  @Test
  void testEqualsAndHashCode() {
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    JobSummary s1 = new JobSummary();
    s1.setJobId("job-1");
    s1.setStartTime(now);
    s1.setJobStatus(JobStatus.IN_PROGRESS);

    JobSummary s2 = new JobSummary();
    s2.setJobId("job-1");
    s2.setStartTime(now);
    s2.setJobStatus(JobStatus.COMPLETED);

    JobSummary s3 = new JobSummary();
    s3.setJobId("job-2");
    s3.setStartTime(now);
    s3.setJobStatus(JobStatus.IN_PROGRESS);

    assertEquals(s1, s1);
    assertEquals(s1, s2);
    assertNotEquals(s1, s3);
    assertNotEquals(s1, null);
    assertNotEquals(s1, "other");
    assertEquals(s1.hashCode(), s2.hashCode());
  }

  @Test
  void testToString() {
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    JobSummary summary = new JobSummary();
    summary.setJobId("job-1");
    summary.setExecutionStatus(JobExecutionStatus.RUNNING);
    summary.setStartTime(now);

    String str = summary.toString();
    assertNotNull(str);
    assertTrue(str.contains("job-1"));
    assertTrue(str.contains("RUNNING"));
  }
}
