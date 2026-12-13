package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.Persistence;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowState;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import org.junit.jupiter.api.Test;

class JobQueueTest {
  @Test
  void identifiesWorkflowRuntimeAndWorkflowQueue() throws Exception {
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
      var org = JobTestFixtures.organization(em, "queue");
      var otherOrg = JobTestFixtures.organization(em, "other");
      var operator = JobTestFixtures.user(em, org, "operator");
      var otherOperator = JobTestFixtures.user(em, otherOrg, "other");
      var payload = JobTestFixtures.payload(em, "queue");
      var device = new Device(org.getId(), "serial", 1);
      var otherDevice = new Device(otherOrg.getId(), "other", 1);
      em.persist(device);
      em.persist(otherDevice);
      var open = new Job(1L, org, device, operator, payload, JobStatus.ESCALATED, now);
      var closed = new Job(2L, org, device, operator, payload, JobStatus.COMPLETED, now);
      var rejected = new Job(3L, org, device, operator, payload, JobStatus.TERMINATED, now);
      var other = new Job(4L, otherOrg, otherDevice, otherOperator, payload, JobStatus.IN_PROGRESS, now);
      em.persist(open); em.persist(closed); em.persist(rejected); em.persist(other);
      em.persist(new JobWorkflowState(open.getId(), "snapshot", WorkflowLifecycle.IN_PROGRESS, null));
      em.persist(new JobWorkflowEvent(closed, "ANSWER"));
      em.getTransaction().commit();

      assertTrue(dao.hasWorkflowRuntime(open.getId()));
      assertTrue(dao.hasWorkflowRuntime(closed.getId()));
      assertFalse(dao.hasWorkflowRuntime(rejected.getId()));
      assertFalse(dao.hasWorkflowRuntime(other.getId()));

      var queue = dao.workflowQueue(org.getId(), 0, 10);
      assertEquals(2, queue.size());
      assertEquals(closed.getId(), queue.get(0).getId());
      assertEquals(open.getId(), queue.get(1).getId());
    }
  }
}