package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.Test;

class ReconditionerWorkerConfigTest {

  @Test
  void resolvesDefaultWhenAddressIsAbsent() {
    assumeTrue(System.getenv("TEMPORAL_ADDRESS") == null);
    assumeTrue(System.getProperty("TEMPORAL_ADDRESS") == null);
    assertEquals("localhost:7233", ReconditionerWorker.temporalServiceAddress());
  }

  @Test
  void resolvesSystemPropertyAndRestoresIt() {
    String previous = System.getProperty("TEMPORAL_ADDRESS");
    try {
      System.setProperty("TEMPORAL_ADDRESS", "temporal.example:7233");
      assertEquals("temporal.example:7233", ReconditionerWorker.temporalServiceAddress());
    } finally {
      if (previous == null) {
        System.clearProperty("TEMPORAL_ADDRESS");
      } else {
        System.setProperty("TEMPORAL_ADDRESS", previous);
      }
    }
  }

  @Test
  void resolvesDefaultWhenTaskQueueIsAbsent() {
    assumeTrue(System.getenv("TASK_QUEUE") == null);
    assumeTrue(System.getProperty("TASK_QUEUE") == null);
    assertEquals("reconditioner-task-queue", ReconditionerWorker.taskQueue());
  }

  @Test
  void resolvesTaskQueueSystemPropertyAndRestoresIt() {
    String previous = System.getProperty("TASK_QUEUE");
    try {
      System.setProperty("TASK_QUEUE", "custom-task-queue");
      assertEquals("custom-task-queue", ReconditionerWorker.taskQueue());
    } finally {
      if (previous == null) {
        System.clearProperty("TASK_QUEUE");
      } else {
        System.setProperty("TASK_QUEUE", previous);
      }
    }
  }
}