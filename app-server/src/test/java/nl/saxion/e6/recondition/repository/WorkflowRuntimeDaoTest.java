package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.time.OffsetDateTime;
import java.util.List;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobCursor;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEventRuleId;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowInvalidation;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowRuleAnswer;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;

class WorkflowRuntimeDaoTest {
  @Test
  void persistsAndReadsStateAndOrderedEntries() throws Exception {
    var registry = new StandardServiceRegistryBuilder()
        .applySetting("hibernate.connection.driver_class", "org.h2.Driver")
        .applySetting("hibernate.connection.url", "jdbc:h2:mem:workflow_runtime_dao;DB_CLOSE_DELAY=-1")
        .applySetting("hibernate.hbm2ddl.auto", "create-drop").build();
    try (var factory = new MetadataSources(registry).addAnnotatedClass(Job.class).addAnnotatedClass(JobWorkflowEvent.class)
        .addAnnotatedClass(Organization.class).addAnnotatedClass(Device.class)
        .addAnnotatedClass(User.class).addAnnotatedClass(ConfigurationPayload.class)
        .addAnnotatedClass(JobWorkflowRuleAnswer.class)
        .addAnnotatedClass(JobWorkflowInvalidation.class).addAnnotatedClass(JobCursor.class).buildMetadata().buildSessionFactory();
         var em = factory.createEntityManager()) {
      var jobs = new JobDao();
      var events = new JobWorkflowEventDao();
      var outcomes = new JobWorkflowRuleAnswerDao();
      var invalidations = new JobWorkflowInvalidationDao();
      for (var dao : List.of(jobs, events, outcomes, invalidations)) {
        var field = dao.getClass().getDeclaredField("em");
        field.setAccessible(true);
        field.set(dao, em);
      }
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
      var jobEntity = new Job(job, org, device, operator, payload, JobStatus.IN_PROGRESS, OffsetDateTime.now());
      jobEntity.setCursor(first);
      jobEntity.markWorkflowWrite();
      em.persist(jobEntity);
      var constructed = new JobWorkflowEvent(jobEntity, "NOTE");
      assertSame(jobEntity, constructed.getJob());
      em.flush();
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
      assertTrue(jobs.find(job, 999).isEmpty());
      var loadedJob = jobs.find(job, org.getId()).orElseThrow();
      assertEquals(first, loadedJob.getCursor());
      assertEquals(JobStatus.IN_PROGRESS, loadedJob.getStatus());
      assertEquals(payload.getPayload(), loadedJob.getConfigurationPayload().getPayload());
      assertEquals(List.of("ANSWER", "NOTE"), events.findByJob(job).stream().map(e -> e.type()).toList());
      assertEquals(List.of(firstEvent, secondEvent), events.findByJob(job).stream().map(e -> e.id()).toList());
      assertTrue(events.findByJob(2L).isEmpty());
      assertEquals(List.of(answer, other), outcomes.findByEvent(10));
      assertEquals(List.of(first, second), invalidations.findByEvent(10));
      assertTrue(outcomes.findByEvent(11).isEmpty());
      var loadedAnswer = em.find(JobWorkflowRuleAnswer.class, new JobWorkflowEventRuleId(10, first.occurrenceId(), first.ruleId()));
      assertEquals(job, loadedAnswer.getJob().getId());
      assertEquals(WorkflowOutcome.Answer.PASS, loadedAnswer.getAnswer());
      var loadedInvalidation = em.find(JobWorkflowInvalidation.class, new JobWorkflowEventRuleId(10, first.occurrenceId(), first.ruleId()));
      assertEquals(job, loadedInvalidation.getJob().getId());
      var toUpdate = jobs.find(job, org.getId()).orElseThrow();
      toUpdate.setStatus(JobStatus.ON_HOLD);
      toUpdate.setCursor(second);
      em.getTransaction().commit();
      em.clear();
      var state = jobs.find(job, org.getId()).orElseThrow();
      assertEquals(payload.getPayload(), state.getConfigurationPayload().getPayload());
      assertEquals(JobStatus.ON_HOLD, state.getStatus());
      assertEquals(second, state.getCursor());
    } finally {
      StandardServiceRegistryBuilder.destroy(registry);
    }
  }
}