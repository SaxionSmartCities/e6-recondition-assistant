package nl.saxion.e6.reconditioner.workflow;

import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import jakarta.enterprise.inject.se.SeContainer;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import nl.saxion.e6.reconditioner.auth.KeycloakTokenService;
import nl.saxion.e6.reconditioner.client.ApiClientProducer;
import org.eclipse.microprofile.config.ConfigProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Standalone worker for the Reconditioner workflow.
 *
 * <p>This worker polls the configured task queue and executes reconditioning workflows and
 * activities.
 */
public class ReconditionerWorker {

  private static final Logger logger = LoggerFactory.getLogger(ReconditionerWorker.class);

  static String temporalServiceAddress() {
    return ConfigProvider.getConfig()
        .getOptionalValue("temporal.service-address", String.class)
        .orElse("localhost:7233");
  }

  static String taskQueue() {
    return ConfigProvider.getConfig()
            .getOptionalValue("temporal.task-queue", String.class)
            .orElse("reconditioning-task-queue");
  }

  public static void main(String[] args) {
    logger.info("Initializing CDI container for Reconditioner Worker...");
    SeContainer container =
        SeContainerInitializer.newInstance()
            .addPackages(true, ReconditionerWorker.class, ApiClientProducer.class, KeycloakTokenService.class)
            .initialize();

    ReconditionerActivities activities = container.select(ReconditionerActivitiesImpl.class).get();

    WorkflowServiceStubsOptions options =
        WorkflowServiceStubsOptions.newBuilder().setTarget(temporalServiceAddress()).build();

    WorkflowServiceStubs service = WorkflowServiceStubs.newServiceStubs(options);
    WorkflowClient client = WorkflowClient.newInstance(service);

    WorkerFactory factory = WorkerFactory.newInstance(client);
    String taskQueue = taskQueue();
    Worker worker = factory.newWorker(taskQueue);

    worker.registerWorkflowImplementationTypes(ReconditionerWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities);

    // Clean shutdown hook for both Temporal and CDI
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      logger.info("Stopping worker factory and CDI container...");
      factory.shutdown();
      container.close();
    }));

    factory.start();
    logger.info("Reconditioner Worker started. Polling task queue: {}", taskQueue);
    // main thread returns; JVM stays alive due to WorkerFactory non-daemon threads

  }
}
