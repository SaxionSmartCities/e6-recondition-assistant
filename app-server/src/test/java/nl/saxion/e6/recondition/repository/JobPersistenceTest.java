package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobAttempt;
import nl.saxion.e6.recondition.domain.entity.JobEscalationHistory;
import nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult;
import nl.saxion.e6.recondition.domain.entity.JobStep;
import org.junit.jupiter.api.Test;

class JobPersistenceTest {
  @Test
  void everyStatusRoundTripsAsItsName() {
    try (var factory = Persistence.createEntityManagerFactory("job-persistence-test", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"));
         var em = factory.createEntityManager()) {
      em.getTransaction().begin();
      var org = JobTestFixtures.organization(em, "statuses");
      var user = JobTestFixtures.user(em, org, "statuses");
      var payload = JobTestFixtures.payload(em, "statuses");
      var device = new Device(org.getId(), "statuses", 1);
      em.persist(device);
      var job = new Job(1L, org, device, user, payload, JobStatus.IN_PROGRESS, OffsetDateTime.now());
      em.persist(job);
      em.getTransaction().commit();
      for (var status : JobStatus.values()) {
        em.getTransaction().begin();
        em.find(Job.class, 1L).setStatus(status);
        em.getTransaction().commit();
        em.clear();
        assertEquals(status, em.find(Job.class, 1L).getStatus());
        assertEquals(status.name(), em.createNativeQuery("select status from job where id = 1").getSingleResult());
        em.clear();
      }
    }
  }
  @Test
  void payloadAssociationIsOrganizationScopedAndSupportsSharing() throws Exception {
    try (var factory = Persistence.createEntityManagerFactory("job-persistence-test", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"))) {
      var em = factory.createEntityManager();
      try {
        var jobs = inject(new JobDao(), em);
        em.getTransaction().begin();
        var org1 = JobTestFixtures.organization(em, "one");
        var org2 = JobTestFixtures.organization(em, "two");
        var user1 = JobTestFixtures.user(em, org1, "one");
        var user2 = JobTestFixtures.user(em, org2, "two");
        var payload1 = JobTestFixtures.payload(em, "one");
        var payload2 = JobTestFixtures.payload(em, "two");
        var device1 = new Device(org1.getId(), "one", 1);
        var device2 = new Device(org2.getId(), "two", 1);
        em.persist(device1); em.persist(device2);
        jobs.save(new Job(1L, org1, device1, user1, payload1, JobStatus.IN_PROGRESS, OffsetDateTime.now()));
        jobs.save(new Job(2L, org2, device2, user2, payload1, JobStatus.IN_PROGRESS, OffsetDateTime.now()));
        jobs.save(new Job(3L, org2, device2, user2, payload2, JobStatus.IN_PROGRESS, OffsetDateTime.now()));
        em.flush();
        assertTrue(jobs.hasPayloadInOrganization(payload1.getId(), org1.getId()));
        assertTrue(jobs.hasPayloadInOrganization(payload1.getId(), org2.getId()));
        assertFalse(jobs.hasPayloadInOrganization(payload2.getId(), org1.getId()));
        assertTrue(jobs.hasPayloadInOrganization(payload2.getId(), org2.getId()));
        assertFalse(jobs.hasPayloadInOrganization(999, org2.getId()));
        em.getTransaction().rollback();
      } finally {
        em.close();
      }
    }
  }
  @Test
  void rollbackDiscardsDeviceJobAndIdempotencyResult() throws Exception {
    try (var factory = Persistence.createEntityManagerFactory("job-persistence-test", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"))) {
      var id = 1L;
      var em = factory.createEntityManager();
      try {
        var devices = inject(new DeviceDao(), em);
        var jobs = inject(new JobDao(), em);
        var history = inject(new JobHistoryDao(), em);
        em.getTransaction().begin();
        var org = JobTestFixtures.organization(em, "rollback");
        var user = JobTestFixtures.user(em, org, "rollback");
        var payload = JobTestFixtures.payload(em, "rollback");
        var device = devices.save(new Device(org.getId(), "rollback", 2));
        jobs.save(new Job(id, org, device, user, payload, JobStatus.IN_PROGRESS, OffsetDateTime.now()));
        history.saveResult(new JobIdempotencyResult(id, "key", "hash", "result"));
        em.flush();
        em.getTransaction().rollback();
      } finally {
        em.close();
      }
      var fresh = factory.createEntityManager();
      try {
        assertTrue(inject(new DeviceDao(), fresh).find(1, "rollback").isEmpty());
        assertTrue(inject(new JobDao(), fresh).find(id).isEmpty());
        assertTrue(inject(new JobHistoryDao(), fresh).result(id, "key").isEmpty());
      } finally {
        fresh.close();
      }
    }
  }
  @Test
  void roundTripsStateAndHistoryAcrossPersistenceContexts() throws Exception {
    try (var factory = Persistence.createEntityManagerFactory("job-persistence-test", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"))) {
      EntityManager em = factory.createEntityManager();
      try {
        DeviceDao devices = inject(new DeviceDao(), em);
        JobDao jobs = inject(new JobDao(), em);
        JobHistoryDao history = inject(new JobHistoryDao(), em);
        long id = 1L;
        em.getTransaction().begin();
        var org = JobTestFixtures.organization(em, "roundtrip");
        var user = JobTestFixtures.user(em, org, "operator");
        var replacement = JobTestFixtures.user(em, org, "replacement");
        var payload = JobTestFixtures.payload(em, "roundtrip");
        Device device = devices.save(new Device(org.getId(), "serial", 2));
        Job job = jobs.save(new Job(id, org, device, user, payload, JobStatus.IN_PROGRESS, OffsetDateTime.now()));
        job.setCurrentAction("action");
        job.setActionRevision(5);
        JobStep step = new JobStep(id, "inspect", 0, "state");
        history.saveStep(step);
        history.appendAttempt(new JobAttempt(step.getId(), 5, "answers", "notes", "photos", "pass", 3, OffsetDateTime.now()));
        history.appendEscalation(new JobEscalationHistory(id, "opened", "detail", 3, OffsetDateTime.now()));
        history.saveResult(new JobIdempotencyResult(id, "key", "hash", "result"));
        em.getTransaction().commit();
        em.clear();
        em.getTransaction().begin();
        assertTrue(devices.find(2, "serial").isEmpty());
        assertTrue(jobs.find(id, 2).isEmpty());
        Job loaded = jobs.lock(id, org.getId()).orElseThrow();
        assertEquals(org.getId(), loaded.getOrganization().getId());
        assertEquals(device.getId(), loaded.getDevice().getId());
        assertEquals(user.getId(), loaded.getOperator().getId());
        assertEquals(payload.getId(), loaded.getConfigurationPayload().getId());
        assertEquals(JobStatus.IN_PROGRESS, loaded.getStatus());
        assertEquals(5, loaded.getActionRevision());
        assertEquals("action", loaded.getCurrentAction());
        assertEquals("notes", history.attempts(history.steps(id).getFirst().getId()).getFirst().getNotes());
        assertEquals("detail", history.escalations(id).getFirst().getDetail());
        assertEquals("hash", history.result(id, "key").orElseThrow().getRequestFingerprint());
        loaded.setOperator(em.getReference(nl.saxion.e6.recondition.domain.entity.User.class, replacement.getId()));
        em.getTransaction().commit();
        em.clear();
        assertEquals(replacement.getId(), jobs.find(id).orElseThrow().getOperator().getId());
      } finally {
        if (em.getTransaction().isActive()) em.getTransaction().rollback();
        em.close();
      }
    }
  }

  private static <T> T inject(T dao, EntityManager em) throws Exception {
    var field = dao.getClass().getDeclaredField("em");
    field.setAccessible(true);
    field.set(dao, em);
    return dao;
  }
}