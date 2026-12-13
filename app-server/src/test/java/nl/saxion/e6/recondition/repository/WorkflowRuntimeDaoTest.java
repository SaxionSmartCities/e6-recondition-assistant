package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobCursor;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowInvalidation;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowRuleAnswer;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowState;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;

class WorkflowRuntimeDaoTest {
  @Test
  void upsertLocksJobBeforeAccessingStateEvenWhenJobIsMissing() throws Exception {
    var states = new JobWorkflowStateDao();
    var jobs = mock(JobDao.class);
    var em = mock(EntityManager.class);
    var jobsField = JobWorkflowStateDao.class.getDeclaredField("jobs");
    jobsField.setAccessible(true);
    jobsField.set(states, jobs);
    var emField = JobWorkflowStateDao.class.getDeclaredField("em");
    emField.setAccessible(true);
    emField.set(states, em);
    var job = 1L;
    when(jobs.lock(job)).thenReturn(java.util.Optional.empty());

    states.upsert(job, "snapshot", WorkflowLifecycle.IN_PROGRESS, null);

    var order = inOrder(jobs, em);
    order.verify(jobs).lock(job);
    order.verify(em).find(JobWorkflowState.class, job);
    order.verify(em).persist(any(JobWorkflowState.class));
  }

  @Test
  void persistsAndReadsStateAndOrderedEntries() throws Exception {
    var registry = new StandardServiceRegistryBuilder()
        .applySetting("hibernate.connection.driver_class", "org.h2.Driver")
        .applySetting("hibernate.connection.url", "jdbc:h2:mem:workflow_runtime_dao;DB_CLOSE_DELAY=-1")
        .applySetting("hibernate.hbm2ddl.auto", "create-drop").build();
    try (var factory = new MetadataSources(registry).addAnnotatedClass(Job.class).addAnnotatedClass(JobWorkflowEvent.class)
        .addAnnotatedClass(Organization.class).addAnnotatedClass(Device.class)
        .addAnnotatedClass(User.class).addAnnotatedClass(ConfigurationPayload.class)
        .addAnnotatedClass(JobWorkflowState.class).addAnnotatedClass(JobWorkflowRuleAnswer.class)
        .addAnnotatedClass(JobWorkflowInvalidation.class).addAnnotatedClass(JobCursor.class).buildMetadata().buildSessionFactory();
         var em = factory.createEntityManager()) {
      var states = new JobWorkflowStateDao();
      var jobs = new JobDao();
      var events = new JobWorkflowEventDao();
      var outcomes = new JobWorkflowRuleAnswerDao();
      var invalidations = new JobWorkflowInvalidationDao();
      for (var dao : List.of(states, jobs, events, outcomes, invalidations)) {
        var field = dao.getClass().getDeclaredField("em");
        field.setAccessible(true);
        field.set(dao, em);
      }
      var jobsField = JobWorkflowStateDao.class.getDeclaredField("jobs");
      jobsField.setAccessible(true);
      jobsField.set(states, jobs);
      var job = 1L;
      var first = new WorkflowCursor("a", "z");
      var second = new WorkflowCursor("b", "a");
      var answer = new WorkflowOutcome(first, WorkflowOutcome.Answer.PASS);
      var other = new WorkflowOutcome(second, WorkflowOutcome.Answer.FAIL);
      em.getTransaction().begin();
      var org = JobTestFixtures.organization(em, "runtime");
      var operator = JobTestFixtures.user(em, org, "runtime");
      var payload = JobTestFixtures.payload(em, "runtime");
      var device = new Device(org.getId(), "runtime", 1);
      em.persist(device);
      var jobEntity = new Job(job, org, device, operator, payload, nl.saxion.e6.recondition.domain.JobStatus.IN_PROGRESS, OffsetDateTime.now());
      em.persist(jobEntity);
      var constructed = new JobWorkflowEvent(jobEntity, "NOTE");
      assertSame(jobEntity, constructed.getJob());
      em.flush();
      states.upsert(job, "original", WorkflowLifecycle.IN_PROGRESS, first);
      long firstEvent = events.append(job, "ANSWER");
      long secondEvent = events.append(job, "NOTE");
      outcomes.append(10, job, other);
      outcomes.append(10, job, answer);
      invalidations.append(10, job, second);
      invalidations.append(10, job, first);
      em.getTransaction().commit();
      em.clear();

      em.getTransaction().begin();
      assertEquals(job, em.find(JobWorkflowEvent.class, firstEvent).getJob().getId());
      assertTrue(states.find(job, 999).isEmpty());
      assertEquals(first, states.find(job, org.getId()).orElseThrow().cursor());
      assertEquals(List.of("ANSWER", "NOTE"), events.findByJob(job).stream().map(e -> e.type()).toList());
      assertEquals(List.of(firstEvent, secondEvent), events.findByJob(job).stream().map(e -> e.id()).toList());
      assertTrue(events.findByJob(2L).isEmpty());
      assertEquals(List.of(answer, other), outcomes.findByEvent(10));
      assertEquals(List.of(first, second), invalidations.findByEvent(10));
      assertTrue(outcomes.findByEvent(11).isEmpty());
      states.upsert(job, "replacement", WorkflowLifecycle.ON_HOLD, null);
      em.getTransaction().commit();
      em.clear();
      var state = states.find(job, org.getId()).orElseThrow();
      assertEquals("original", state.snapshot());
      assertEquals(WorkflowLifecycle.ON_HOLD, state.lifecycle());
      assertNull(state.cursor());
    } finally {
      StandardServiceRegistryBuilder.destroy(registry);
    }
  }
}