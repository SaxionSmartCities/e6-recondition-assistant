package nl.saxion.e6.recondition.domain;
import nl.saxion.e6.recondition.domain.projection.EscalationSummary;
import nl.saxion.e6.recondition.domain.projection.JobSummary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import org.junit.jupiter.api.Test;

class EscalationSummaryTest {

  @Test
  void testNoArgConstructorAndSetters() {
    EscalationSummary summary = new EscalationSummary();
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    summary.setJobId("job-esc-1");
    summary.setExecutionStatus(JobExecutionStatus.RUNNING);
    summary.setJobStatus(JobStatus.ESCALATED);
    summary.setStartTime(now);
    summary.setExecuteTime(now.plusSeconds(30));
    summary.setCloseTime(now.plusSeconds(900));
    summary.setDeviceId("DEV-333");
    summary.setDeviceTypeId(50L);
    summary.setDeviceFamily("05");
    summary.setAssignedOperatorId(3L);
    summary.setOrganizationId(10L);
    summary.setEscalationReason("Battery damaged");
    summary.setEscalatedAt(now.plusSeconds(600));
    summary.setFailedRuleId("RULE-BATTERY-01");
    summary.setSeverity("HIGH");
    summary.setEvidencePhotoUrl("https://example.com/battery.png");

    assertEquals("job-esc-1", summary.getJobId());
    assertEquals(JobExecutionStatus.RUNNING, summary.getExecutionStatus());
    assertEquals(JobStatus.ESCALATED, summary.getJobStatus());
    assertEquals(now, summary.getStartTime());
    assertEquals(now.plusSeconds(30), summary.getExecuteTime());
    assertEquals(now.plusSeconds(900), summary.getCloseTime());
    assertEquals("DEV-333", summary.getDeviceId());
    assertEquals(50L, summary.getDeviceTypeId());
    assertEquals("05", summary.getDeviceFamily());
    assertEquals(3L, summary.getAssignedOperatorId());
    assertEquals(10L, summary.getOrganizationId());
    assertEquals("Battery damaged", summary.getEscalationReason());
    assertEquals(now.plusSeconds(600), summary.getEscalatedAt());
    assertEquals("RULE-BATTERY-01", summary.getFailedRuleId());
    assertEquals("HIGH", summary.getSeverity());
    assertEquals("https://example.com/battery.png", summary.getEvidencePhotoUrl());
  }

  @Test
  void testCopyConstructor() {
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    JobSummary job = new JobSummary();
    job.setJobId("job-esc-2");
    job.setExecutionStatus(JobExecutionStatus.RUNNING);
    job.setStartTime(now);
    job.setExecuteTime(now.plusSeconds(30));
    job.setCloseTime(now.plusSeconds(1200));
    job.setJobStatus(JobStatus.AWAITING_SUPERVISOR);
    job.setDeviceId("DEV-444");
    job.setDeviceTypeId(60L);
    job.setDeviceFamily("UNU-05");
    job.setAssignedOperatorId(5L);
    job.setOrganizationId(15L);

    EscalationSummary summary = new EscalationSummary(job);

    assertEquals("job-esc-2", summary.getJobId());
    assertEquals(JobExecutionStatus.RUNNING, summary.getExecutionStatus());
    assertEquals(now, summary.getStartTime());
    assertEquals(now.plusSeconds(30), summary.getExecuteTime());
    assertEquals(now.plusSeconds(1200), summary.getCloseTime());
    assertEquals(JobStatus.AWAITING_SUPERVISOR, summary.getJobStatus());
    assertEquals("DEV-444", summary.getDeviceId());
    assertEquals(60L, summary.getDeviceTypeId());
    assertEquals("UNU-05", summary.getDeviceFamily());
    assertEquals(5L, summary.getAssignedOperatorId());
    assertEquals(15L, summary.getOrganizationId());
    assertNull(summary.getEscalationReason());
    assertNull(summary.getEscalatedAt());
    assertNull(summary.getFailedRuleId());
    assertNull(summary.getSeverity());
    assertNull(summary.getEvidencePhotoUrl());

    EscalationSummary nullSummary = new EscalationSummary(null);
    assertNull(nullSummary.getJobId());
  }

  @Test
  void testEqualsAndHashCode() {
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    EscalationSummary e1 = new EscalationSummary();
    e1.setJobId("job-1");
    e1.setStartTime(now);
    e1.setJobStatus(JobStatus.ESCALATED);
    e1.setEscalationReason("reason 1");

    EscalationSummary e2 = new EscalationSummary();
    e2.setJobId("job-1");
    e2.setStartTime(now);
    e2.setJobStatus(JobStatus.AWAITING_SUPERVISOR);
    e2.setEscalationReason("reason 2");

    EscalationSummary e3 = new EscalationSummary();
    e3.setJobId("job-2");
    e3.setStartTime(now);
    e3.setJobStatus(JobStatus.ESCALATED);

    assertEquals(e1, e1);
    assertEquals(e1, e2);
    assertNotEquals(e1, e3);
    assertNotEquals(e1, null);
    assertNotEquals(e1, "other");
    assertEquals(e1.hashCode(), e2.hashCode());
  }

  @Test
  void testToString() {
    EscalationSummary summary = new EscalationSummary();
    summary.setJobId("job-1");
    summary.setJobStatus(JobStatus.ESCALATED);
    summary.setFailedRuleId("RULE-BATTERY-01");

    String str = summary.toString();
    assertNotNull(str);
    assertTrue(str.contains("job-1"));
    assertTrue(str.contains("ESCALATED"));
    assertTrue(str.contains("RULE-BATTERY-01"));
  }
}
