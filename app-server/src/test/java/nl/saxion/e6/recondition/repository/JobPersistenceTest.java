package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobAttempt;
import nl.saxion.e6.recondition.domain.entity.JobEscalationHistory;
import nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult;
import nl.saxion.e6.recondition.domain.entity.JobStep;
import org.junit.jupiter.api.Test;

class JobPersistenceTest {
  @Test
  void payloadAssociationIsOrganizationScopedAndSupportsSharing() throws Exception {
    try (var factory = Persistence.createEntityManagerFactory("job-persistence-test", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"))) {
      var em = factory.createEntityManager();
      try {
        var jobs = inject(new JobDao(), em);
        em.getTransaction().begin();
        jobs.save(new Job(UUID.randomUUID(), 1, 1, 3, 42, "INTAKE", OffsetDateTime.now()));
        jobs.save(new Job(UUID.randomUUID(), 2, 2, 4, 42, "INTAKE", OffsetDateTime.now()));
        jobs.save(new Job(UUID.randomUUID(), 2, 2, 4, 43, "INTAKE", OffsetDateTime.now()));
        em.flush();
        assertTrue(jobs.hasPayloadInOrganization(42, 1));
        assertTrue(jobs.hasPayloadInOrganization(42, 2));
        assertFalse(jobs.hasPayloadInOrganization(42, 3));
        assertFalse(jobs.hasPayloadInOrganization(43, 1));
        assertFalse(jobs.hasPayloadInOrganization(44, 2));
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
      var id = UUID.randomUUID();
      var em = factory.createEntityManager();
      try {
        var devices = inject(new DeviceDao(), em);
        var jobs = inject(new JobDao(), em);
        var history = inject(new JobHistoryDao(), em);
        em.getTransaction().begin();
        var device = devices.save(new Device(1, "rollback", 2));
        jobs.save(new Job(id, 1, device.getId(), 3, 4, "INTAKE", OffsetDateTime.now()));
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
        UUID id = UUID.randomUUID();
        em.getTransaction().begin();
        Device device = devices.save(new Device(1, "serial", 2));
        Job job = jobs.save(new Job(id, 1, device.getId(), 3, 4, "INTAKE", OffsetDateTime.now()));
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
        Job loaded = jobs.lock(id, 1).orElseThrow();
        assertEquals(4, loaded.getConfigurationPayloadId());
        assertEquals(5, loaded.getActionRevision());
        assertEquals("action", loaded.getCurrentAction());
        assertEquals("notes", history.attempts(history.steps(id).getFirst().getId()).getFirst().getNotes());
        assertEquals("detail", history.escalations(id).getFirst().getDetail());
        assertEquals("hash", history.result(id, "key").orElseThrow().getRequestFingerprint());
        em.getTransaction().commit();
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