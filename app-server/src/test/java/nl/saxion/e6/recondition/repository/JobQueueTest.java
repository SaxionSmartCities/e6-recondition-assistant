package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.Persistence;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobEscalationHistory;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeEvent;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeState;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.JobExecutionState;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.domain.JobStatus;
import org.junit.jupiter.api.Test;

class JobQueueTest {
  @Test
  void filtersAndPagesJobsAndEscalationHistory() throws Exception {
    try (var factory = Persistence.createEntityManagerFactory("job-persistence-test", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"));
         var em = factory.createEntityManager()) {
      var dao = new JobDao();
      var field = JobDao.class.getDeclaredField("em");
      field.setAccessible(true);
      field.set(dao, em);
      var now = OffsetDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
      em.getTransaction().begin();
      var device = new Device(1, "serial", 1);
      var otherDevice = new Device(2, "other", 1);
      em.persist(device);
      em.persist(otherDevice);
      var open = new Job(UUID.randomUUID(), 1, device.getId(), 3, 5, "AWAITING_SUPERVISOR", now);
      var closed = new Job(UUID.randomUUID(), 1, device.getId(), 3, 5, "COMPLETED", now);
      var rejected = new Job(UUID.randomUUID(), 1, device.getId(), 3, 5, "REJECTED", now);
      var other = new Job(UUID.randomUUID(), 2, otherDevice.getId(), 3, 5, "IN_PROGRESS", now);
      em.persist(open); em.persist(closed); em.persist(rejected); em.persist(other);
      em.persist(new JobEscalationHistory(open.getId(), "ESCALATED", "{}", 3, now.minusMinutes(3)));
      em.persist(new JobEscalationHistory(open.getId(), "RESOLVED", "{}", 3, now.minusMinutes(2)));
      em.persist(new JobEscalationHistory(open.getId(), "ESCALATED", "{}", 3, now.minusMinutes(1)));
      em.persist(new JobEscalationHistory(other.getId(), "ESCALATED", "{}", 3, now));
      em.getTransaction().commit();
      var filter = new JobFilter();
      filter.setOrganizationId(1L);
      assertEquals(1, dao.countQueue(filter, false));
      assertEquals(open.getId(), ((Job) dao.queue(filter, new Cursor(10, 0), false).get(0)[0]).getId());
      filter.setExecutionState(JobExecutionState.CLOSED);
      filter.setStatus(List.of(JobStatus.IN_PROGRESS));
      assertEquals(0, dao.countQueue(filter, false));
      filter.setStatus(List.of(JobStatus.COMPLETED));
      assertEquals(1, dao.countQueue(filter, false));
      filter.setStatus(null);
      assertEquals(2, dao.countQueue(filter, false));
      filter.setExecutionState(JobExecutionState.ALL);
      assertEquals(3, dao.countQueue(filter, false));
      filter.setOperatorId(99L);
      assertEquals(0, dao.countQueue(filter, false));
      filter.setOperatorId(3L);
      assertEquals(3, dao.countQueue(filter, false));
      var first = dao.queue(filter, new Cursor(1, 0), false);
      var second = dao.queue(filter, new Cursor(1, 1), false);
      assertEquals(1, first.size());
      assertEquals(1, second.size());
      org.junit.jupiter.api.Assertions.assertNotEquals(((Job) first.get(0)[0]).getId(), ((Job) second.get(0)[0]).getId());
      assertEquals(2, dao.countQueue(filter, true));
      filter.setExecutionState(JobExecutionState.OPEN);
      assertEquals(1, dao.countQueue(filter, true));
      assertEquals(now.minusMinutes(1).toInstant(), ((JobEscalationHistory) dao.queue(filter, new Cursor(10, 0), true).get(0)[2]).getRecordedAt().toInstant());
      filter.setExecutionState(JobExecutionState.CLOSED);
      assertEquals(1, dao.countQueue(filter, true));
      assertEquals(now.minusMinutes(3).toInstant(), ((JobEscalationHistory) dao.queue(filter, new Cursor(10, 0), true).get(0)[2]).getRecordedAt().toInstant());
      em.getTransaction().begin();
      em.persist(new WorkflowRuntimeState(open.getId(), "snapshot", WorkflowLifecycle.IN_PROGRESS, null));
      em.persist(new WorkflowRuntimeEvent(closed.getId(), "ANSWER"));
      em.getTransaction().commit();
      assertEquals(true, dao.hasWorkflowRuntime(open.getId()));
      assertEquals(true, dao.hasWorkflowRuntime(closed.getId()));
      assertEquals(false, dao.hasWorkflowRuntime(rejected.getId()));
      filter.setExecutionState(JobExecutionState.ALL);
      assertEquals(1, dao.countQueue(filter, false));
    }
  }
}