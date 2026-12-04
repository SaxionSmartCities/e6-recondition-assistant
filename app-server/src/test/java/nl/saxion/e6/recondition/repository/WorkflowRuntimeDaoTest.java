package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeEvent;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeInvalidation;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeOutcome;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeState;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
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
    try (var factory = new MetadataSources(registry).addAnnotatedClass(Job.class).addAnnotatedClass(WorkflowRuntimeEvent.class)
        .addAnnotatedClass(WorkflowRuntimeState.class).addAnnotatedClass(WorkflowRuntimeOutcome.class)
        .addAnnotatedClass(WorkflowRuntimeInvalidation.class).buildMetadata().buildSessionFactory();
        var em = factory.createEntityManager()) {
      var states = new WorkflowRuntimeStateDao();
      var events = new WorkflowRuntimeEventDao();
      var outcomes = new WorkflowRuntimeOutcomeDao();
      var invalidations = new WorkflowRuntimeInvalidationDao();
      for (var dao : List.of(states, events, outcomes, invalidations)) {
        var field = dao.getClass().getDeclaredField("em");
        field.setAccessible(true);
        field.set(dao, em);
      }
      var job = UUID.randomUUID();
      var first = new WorkflowCursor("a", "z");
      var second = new WorkflowCursor("b", "a");
      var answer = new WorkflowOutcome(first, WorkflowOutcome.Answer.PASS);
      var other = new WorkflowOutcome(second, WorkflowOutcome.Answer.FAIL);
      em.getTransaction().begin();
      em.persist(new Job(job, 42, 1, 1, 1, "IN_PROGRESS", OffsetDateTime.now()));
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
      assertTrue(states.find(job, 43).isEmpty());
      assertEquals(first, states.find(job, 42).orElseThrow().cursor());
      assertEquals(List.of("ANSWER", "NOTE"), events.findByJob(job).stream().map(e -> e.type()).toList());
      assertEquals(List.of(firstEvent, secondEvent), events.findByJob(job).stream().map(e -> e.id()).toList());
      assertTrue(events.findByJob(UUID.randomUUID()).isEmpty());
      assertEquals(List.of(answer, other), outcomes.findByEvent(10));
      assertEquals(List.of(first, second), invalidations.findByEvent(10));
      assertTrue(outcomes.findByEvent(11).isEmpty());
      states.upsert(job, "replacement", WorkflowLifecycle.ON_HOLD, null);
      em.getTransaction().commit();
      em.clear();
      var state = states.find(job, 42).orElseThrow();
      assertEquals("original", state.snapshot());
      assertEquals(WorkflowLifecycle.ON_HOLD, state.lifecycle());
      assertNull(state.cursor());
    } finally {
      StandardServiceRegistryBuilder.destroy(registry);
    }
  }
}