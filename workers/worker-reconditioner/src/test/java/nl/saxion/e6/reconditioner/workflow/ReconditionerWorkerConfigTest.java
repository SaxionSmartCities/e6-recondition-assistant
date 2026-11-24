package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.Test;

class ReconditionerWorkerConfigTest {

  @Test
  void resolvesDefaultWhenAddressIsAbsent() {
    assumeTrue(System.getenv("TEMPORAL_SERVICE_ADDRESS") == null);
    assumeTrue(System.getProperty("temporal.service-address") == null);
    assertEquals("localhost:7233", ReconditionerWorker.temporalServiceAddress());
  }

  @Test
  void resolvesSystemPropertyAndRestoresIt() {
    String previous = System.getProperty("temporal.service-address");
    try {
      System.setProperty("temporal.service-address", "temporal.example:7233");
      assertEquals("temporal.example:7233", ReconditionerWorker.temporalServiceAddress());
    } finally {
      if (previous == null) {
        System.clearProperty("temporal.service-address");
      } else {
        System.setProperty("temporal.service-address", previous);
      }
    }
  }

  @Test
  void resolvesDefaultWhenTaskQueueIsAbsent() {
    assumeTrue(System.getenv("TEMPORAL_TASK_QUEUE") == null);
    assumeTrue(System.getProperty("temporal.task-queue") == null);
    assertEquals("reconditioner-task-queue", ReconditionerWorker.taskQueue());
  }

  @Test
  void resolvesTaskQueueSystemPropertyAndRestoresIt() {
    String previous = System.getProperty("temporal.task-queue");
    try {
      System.setProperty("temporal.task-queue", "custom-task-queue");
      assertEquals("custom-task-queue", ReconditionerWorker.taskQueue());
    } finally {
      if (previous == null) {
        System.clearProperty("temporal.task-queue");
      } else {
        System.setProperty("temporal.task-queue", previous);
      }
    }
  }
}