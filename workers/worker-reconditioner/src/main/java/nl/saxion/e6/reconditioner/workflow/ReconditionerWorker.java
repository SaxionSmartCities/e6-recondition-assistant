package nl.saxion.e6.reconditioner.workflow;

import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Standalone worker for the Reconditioner workflow.
 *
 * <p>This worker polls the "reconditioner-task-queue" and executes reconditioning workflows and
 * activities.
 */
public class ReconditionerWorker {

  private static final Logger logger = LoggerFactory.getLogger(ReconditionerWorker.class);

  public static final String TASK_QUEUE = "reconditioner-task-queue";
  private static final String TEMPORAL_SERVICE_ADDRESS =
      System.getenv().getOrDefault("TEMPORAL_ADDRESS", "localhost:7233");

  public static void main(String[] args) {
    WorkflowServiceStubsOptions options =
        WorkflowServiceStubsOptions.newBuilder().setTarget(TEMPORAL_SERVICE_ADDRESS).build();

    WorkflowServiceStubs service = WorkflowServiceStubs.newServiceStubs(options);
    WorkflowClient client = WorkflowClient.newInstance(service);

    WorkerFactory factory = WorkerFactory.newInstance(client);
    Worker worker = factory.newWorker(TASK_QUEUE);

    worker.registerWorkflowImplementationTypes(ReconditionerWorkflowImpl.class);
    worker.registerActivitiesImplementations(new ReconditionerActivitiesImpl());

    factory.start();
    logger.info("Reconditioner Worker started. Polling task queue: {}", TASK_QUEUE);
  }
}
