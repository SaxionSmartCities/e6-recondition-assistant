package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconditionerWorkflowTest {

  private static final String TASK_QUEUE = "reconditioner-workflow-test-queue";

  private TestWorkflowEnvironment testEnv;
  private Worker worker;
  private WorkflowClient client;
  private ReconditionerActivities mockActivities;

  @BeforeEach
  void setUp() {
    TestEnvironmentOptions testEnvOptions =
        TestEnvironmentOptions.newBuilder()
            .registerSearchAttribute(
                JobSearchAttributes.JOB_STATUS.getName(),
                IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
            .registerSearchAttribute(
                JobSearchAttributes.OPERATOR_ID.getName(),
                IndexedValueType.INDEXED_VALUE_TYPE_INT)
            .registerSearchAttribute(
                JobSearchAttributes.ORGANIZATION_ID.getName(),
                IndexedValueType.INDEXED_VALUE_TYPE_INT)
            .registerSearchAttribute(
                JobSearchAttributes.DEVICE_ID.getName(),
                IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
            .registerSearchAttribute(
                JobSearchAttributes.DEVICE_TYPE_ID.getName(),
                IndexedValueType.INDEXED_VALUE_TYPE_INT)
            .registerSearchAttribute(
                JobSearchAttributes.DEVICE_FAMILY.getName(),
                IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
            .build();
    testEnv = TestWorkflowEnvironment.newInstance(testEnvOptions);
    worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ReconditionerWorkflowImpl.class);
    client = testEnv.getWorkflowClient();

    mockActivities = mock(ReconditionerActivities.class);
    worker.registerActivitiesImplementations(mockActivities);
  }

  @AfterEach
  void tearDown() {
    if (testEnv != null) {
      testEnv.close();
    }
  }

  private WorkflowConfig createTestWorkflowConfig() {
    List<WorkflowSectionConfig> sections = new ArrayList<>();

    // Section 1: Intake Photo
    sections.add(
        new WorkflowSectionConfig(
            "initial-evidence",
            "Initial Evidence Photo",
            "PHOTO",
            true,
            1,
            Collections.emptyList()));

    // Section 2: Safety Gate
    WorkflowRuleConfig safetyRule =
        new WorkflowRuleConfig(
            "sg-battery-check",
            "SAFETY_GATE",
            "Battery Swelling Hazard",
            "Is the battery swollen or punctured?",
            Map.of("risk_action", "HARD_STOP"));
    sections.add(
        new WorkflowSectionConfig(
            "safety-gate",
            "Safety Gate",
            "SAFETY_GATE",
            true,
            2,
            List.of(safetyRule)));

    // Section 3: Visual Inspection
    WorkflowRuleConfig inspRule =
        new WorkflowRuleConfig(
            "vi-housing",
            "INSPECTION_POINT",
            "Housing Integrity",
            "Inspect outer casing for cracks",
            Map.of("fixable", true));
    sections.add(
        new WorkflowSectionConfig(
            "visual-inspection",
            "Visual Inspection",
            "INSPECTION_POINT",
            true,
            3,
            List.of(inspRule)));

    // Section 4: Final Quality Gate
    sections.add(
        new WorkflowSectionConfig(
            "final-quality-gate",
            "Final Quality Gate",
            "QUALITY_GATE",
            true,
            4,
            Collections.emptyList()));

    return new WorkflowConfig(1L, 1, "1.0.0", sections);
  }

  @Test
  void testHappyPathWorkflow() {
    when(mockActivities.loadEffectiveConfiguration(anyLong(), any()))
        .thenReturn(createTestWorkflowConfig());

    testEnv.start();

    ReconditionerWorkflow workflow =
        client.newWorkflowStub(
            ReconditionerWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());

    ReconditionerWorkflowInput input =
        new ReconditionerWorkflowInput("job-happy-1", 1L, "SN-12345", 100L, 10L);

    // Start workflow asynchronously
    CompletableFuture<ReconditionerWorkflowOutput> resultFuture =
        WorkflowClient.execute(workflow::run, input);
    testEnv.sleep(java.time.Duration.ofMillis(100));

    // 1. Initial Evidence step
    StepAction action1 = workflow.getCurrentAction();
    assertNotNull(action1);
    assertEquals("initial-evidence", action1.stepKey());
    assertTrue(action1.photoRequired());
    assertEquals(JobStatus.IN_PROGRESS, workflow.getJobStatus());

    // Submit initial photo
    StepAction action2 =
        workflow.submitStepAction(
            new StepSubmission(
                "initial-evidence", 100L, Collections.emptyMap(), List.of("http://storage/photo1.jpg"), null));

    // 2. Safety Gate step
    assertNotNull(action2);
    assertEquals("safety-gate", action2.stepKey());
    assertEquals(1, action2.rules().size());

    // Submit safety gate pass (hazard = false)
    StepAction action3 =
        workflow.submitStepAction(
            new StepSubmission("safety-gate", 100L, Map.of("sg-battery-check", false), null, null));

    // 3. Visual Inspection step
    assertNotNull(action3);
    assertEquals("visual-inspection", action3.stepKey());

    // Submit visual inspection pass
    StepAction action4 =
        workflow.submitStepAction(
            new StepSubmission("visual-inspection", 100L, Map.of("vi-housing", "PASS"), null, null));

    // 4. Final Quality Gate step
    assertNotNull(action4);
    assertEquals("final-quality-gate", action4.stepKey());

    // Submit final quality gate
    StepAction completedAction =
        workflow.submitStepAction(
            new StepSubmission("final-quality-gate", 100L, Collections.emptyMap(), null, null));

    assertNotNull(completedAction);
    assertEquals("job-completed", completedAction.stepKey());
    assertEquals(JobStatus.COMPLETED, completedAction.status());

    // Verify workflow result
    ReconditionerWorkflowOutput output = resultFuture.join();
    assertNotNull(output);
    assertEquals("COMPLETED", output.finalStatus());
    assertEquals("A", output.finalGrade());
    assertEquals(4, output.totalStepsCompleted());

    verify(mockActivities, atLeastOnce()).recordAuditTrail(anyString(), anyString(), anyString(), anyLong(), anyString());
    verify(mockActivities).storeMediaAssetReference("job-happy-1", "initial-evidence", "http://storage/photo1.jpg", "image/jpeg");
  }

  @Test
  void testSafetyGateViolation_HardStopAndSupervisorUnlock() {
    when(mockActivities.loadEffectiveConfiguration(anyLong(), any()))
        .thenReturn(createTestWorkflowConfig());

    testEnv.start();

    ReconditionerWorkflow workflow =
        client.newWorkflowStub(
            ReconditionerWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());

    ReconditionerWorkflowInput input =
        new ReconditionerWorkflowInput("job-safety-1", 1L, "SN-SAFETY", 100L, 10L);

    CompletableFuture<ReconditionerWorkflowOutput> resultFuture =
        WorkflowClient.execute(workflow::run, input);
    testEnv.sleep(java.time.Duration.ofMillis(100));

    // Pass intake
    workflow.submitStepAction(
        new StepSubmission("initial-evidence", 100L, Collections.emptyMap(), List.of("http://storage/photo1.jpg"), null));

    // Submit HAZARD on safety gate
    StepAction lockedAction =
        workflow.submitStepAction(
            new StepSubmission("safety-gate", 100L, Map.of("sg-battery-check", true), null, null));

    assertNotNull(lockedAction);
    assertEquals("safety-escalation-review", lockedAction.stepKey());
    assertEquals(JobStatus.AWAITING_SUPERVISOR, lockedAction.status());
    assertEquals(JobStatus.AWAITING_SUPERVISOR, workflow.getJobStatus());

    // Supervisor unlocks and proceeds
    workflow.resolveEscalation(
        new EscalationResolution(500L, "UNLOCK_AND_PROCEED", "Battery verified safe after secondary test"));
    testEnv.sleep(java.time.Duration.ofMillis(100));

    assertEquals(JobStatus.IN_PROGRESS, workflow.getJobStatus());
    StepAction nextAction = workflow.getCurrentAction();
    assertEquals("visual-inspection", nextAction.stepKey());
  }

  @Test
  void testSafetyGateViolation_SupervisorScrapsDevice() {
    when(mockActivities.loadEffectiveConfiguration(anyLong(), any()))
        .thenReturn(createTestWorkflowConfig());

    testEnv.start();

    ReconditionerWorkflow workflow =
        client.newWorkflowStub(
            ReconditionerWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());

    ReconditionerWorkflowInput input =
        new ReconditionerWorkflowInput("job-scrap-1", 1L, "SN-SCRAP", 100L, 10L);

    CompletableFuture<ReconditionerWorkflowOutput> resultFuture =
        WorkflowClient.execute(workflow::run, input);
    testEnv.sleep(java.time.Duration.ofMillis(100));

    // Pass intake
    workflow.submitStepAction(
        new StepSubmission("initial-evidence", 100L, Collections.emptyMap(), List.of("http://storage/photo1.jpg"), null));

    // Fail safety gate
    workflow.submitStepAction(
        new StepSubmission("safety-gate", 100L, Map.of("sg-battery-check", "FAIL"), null, null));

    // Supervisor decides to scrap
    workflow.resolveEscalation(
        new EscalationResolution(500L, "SCRAP_DEVICE", "Severe puncture detected, non-repairable"));
    testEnv.sleep(java.time.Duration.ofMillis(100));

    ReconditionerWorkflowOutput output = resultFuture.join();
    assertNotNull(output);
    assertEquals("SCRAPPED", output.finalStatus());
  }

  @Test
  void testCorrectiveActionLoopAndRetest() {
    when(mockActivities.loadEffectiveConfiguration(anyLong(), any()))
        .thenReturn(createTestWorkflowConfig());

    testEnv.start();

    ReconditionerWorkflow workflow =
        client.newWorkflowStub(
            ReconditionerWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());

    ReconditionerWorkflowInput input =
        new ReconditionerWorkflowInput("job-corrective-1", 1L, "SN-FIX", 100L, 10L);

    CompletableFuture<ReconditionerWorkflowOutput> resultFuture =
        WorkflowClient.execute(workflow::run, input);
    testEnv.sleep(java.time.Duration.ofMillis(100));

    // Pass intake & safety gate
    workflow.submitStepAction(
        new StepSubmission("initial-evidence", 100L, Collections.emptyMap(), List.of("http://storage/p1.jpg"), null));
    workflow.submitStepAction(
        new StepSubmission("safety-gate", 100L, Map.of("sg-battery-check", false), null, null));

    // Fail visual inspection with fixable defect
    StepAction correctiveAction =
        workflow.submitStepAction(
            new StepSubmission("visual-inspection", 100L, Map.of("vi-housing", "FAIL"), null, null));

    assertNotNull(correctiveAction);
    assertEquals("corrective-actions", correctiveAction.stepKey());

    // Confirm corrective action fix applied
    StepAction retestAction =
        workflow.submitStepAction(
            new StepSubmission("corrective-actions", 100L, Collections.emptyMap(), null, "Housing replaced"));

    assertNotNull(retestAction);
    assertEquals("visual-inspection", retestAction.stepKey());
    assertTrue(retestAction.displayName().contains("Retest"));

    // Submit pass on retest
    StepAction nextAction =
        workflow.submitStepAction(
            new StepSubmission("visual-inspection", 100L, Map.of("vi-housing", "PASS"), null, null));

    assertEquals("final-quality-gate", nextAction.stepKey());
  }

  @Test
  void testValidationMandatoryPhoto() {
    when(mockActivities.loadEffectiveConfiguration(anyLong(), any()))
        .thenReturn(createTestWorkflowConfig());

    testEnv.start();

    ReconditionerWorkflow workflow =
        client.newWorkflowStub(
            ReconditionerWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());

    ReconditionerWorkflowInput input =
        new ReconditionerWorkflowInput("job-val-1", 1L, "SN-VAL", 100L, 10L);

    WorkflowClient.execute(workflow::run, input);
    testEnv.sleep(java.time.Duration.ofMillis(100));

    // Initial evidence requires photo evidence, submitting without asset references should fail validation
    assertThrows(
        WorkflowUpdateException.class,
        () ->
            workflow.submitStepAction(
                new StepSubmission("initial-evidence", 100L, Collections.emptyMap(), Collections.emptyList(), null)));
  }

  @Test
  void testSupervisorRetryStep() {
    when(mockActivities.loadEffectiveConfiguration(anyLong(), any()))
        .thenReturn(createTestWorkflowConfig());

    testEnv.start();

    ReconditionerWorkflow workflow =
        client.newWorkflowStub(
            ReconditionerWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());

    ReconditionerWorkflowInput input =
        new ReconditionerWorkflowInput("job-retry-1", 1L, "SN-RETRY", 100L, 10L);

    WorkflowClient.execute(workflow::run, input);
    testEnv.sleep(java.time.Duration.ofMillis(100));

    workflow.submitStepAction(
        new StepSubmission("initial-evidence", 100L, Collections.emptyMap(), List.of("http://storage/p1.jpg"), null));

    // Trigger safety lock
    workflow.submitStepAction(
        new StepSubmission("safety-gate", 100L, Map.of("sg-battery-check", true), null, null));

    assertEquals(JobStatus.AWAITING_SUPERVISOR, workflow.getJobStatus());

    // Supervisor resolves with RETRY_STEP
    workflow.resolveEscalation(
        new EscalationResolution(500L, "RETRY_STEP", "Repeat safety checklist"));
    testEnv.sleep(java.time.Duration.ofMillis(100));

    assertEquals(JobStatus.IN_PROGRESS, workflow.getJobStatus());
    assertEquals("safety-gate", workflow.getCurrentAction().stepKey());
  }
}
