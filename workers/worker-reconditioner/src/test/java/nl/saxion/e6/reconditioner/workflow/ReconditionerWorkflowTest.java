package nl.saxion.e6.reconditioner.workflow;

import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.client.WorkflowUpdateStage;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.testing.WorkflowReplayer;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

class ReconditionerWorkflowTest {
    private static final String TASK_QUEUE = "reconditioner-workflow-test-queue";
    private TestWorkflowEnvironment testEnv;
    private Worker worker;
    private WorkflowClient client;
    private ReconditionerActivities activities;

    @BeforeEach
    void setUp() {
        TestEnvironmentOptions options =
                TestEnvironmentOptions.newBuilder()
                        .registerSearchAttribute(JobSearchAttributes.JOB_STATUS.getName(), IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
                        .registerSearchAttribute(JobSearchAttributes.OPERATOR_ID.getName(), IndexedValueType.INDEXED_VALUE_TYPE_INT)
                        .registerSearchAttribute(JobSearchAttributes.ORGANIZATION_ID.getName(), IndexedValueType.INDEXED_VALUE_TYPE_INT)
                        .registerSearchAttribute(JobSearchAttributes.DEVICE_ID.getName(), IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
                        .registerSearchAttribute(JobSearchAttributes.DEVICE_TYPE_ID.getName(), IndexedValueType.INDEXED_VALUE_TYPE_INT)
                        .registerSearchAttribute(JobSearchAttributes.DEVICE_FAMILY.getName(), IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD)
                        .build();
        testEnv = TestWorkflowEnvironment.newInstance(options);
        worker = testEnv.newWorker(TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(ReconditionerWorkflowImpl.class);
        activities = mock(ReconditionerActivities.class);
        worker.registerActivitiesImplementations(activities);
        client = testEnv.getWorkflowClient();
    }

    @AfterEach
    void tearDown() {
        testEnv.close();
    }

    private static WorkflowRuleConfig rule(String key, String type, Map<String, Object> metadata) {
        return new WorkflowRuleConfig(key, type, key, "Question for " + key, metadata);
    }

    private static WorkflowSectionConfig section(String key, String type, WorkflowRuleConfig... rules) {
        return new WorkflowSectionConfig(key, key, type, true, 1, List.of(rules));
    }

    private static WorkflowRuleConfig safety(String key) {
        return rule(key, "SAFETY_GATE", Map.of("risk_action", "LOCK_JOB"));
    }

    private static WorkflowRuleConfig inspection(String key) {
        return rule(key, "INSPECTION_POINT", Map.of("fixable", true, "corrective_action", "Repair " + key));
    }

    private ReconditionerWorkflow start(WorkflowSectionConfig... sections) {
        when(activities.loadConfigurationSnapshot(42L))
                .thenReturn(new WorkflowConfig(1L, 1, "1.0.0", List.of(sections)));
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(
                ReconditionerWorkflow.class, WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        StepAction initial = null;
        for (int i = 0; i < 100 && initial == null; i++) {
            initial = workflow.getCurrentAction();
            if (initial == null) {
                testEnv.sleep(Duration.ofMillis(100));
            }
        }
        assertNotNull(initial, "workflow did not prepare its initial action");
        return workflow;
    }

    private static StepSubmission submission(StepAction action, Map<String, Object> answers, List<String> assets) {
        return new StepSubmission(action.stepKey(), 100L, answers, assets, null, action.actionRevision());
    }

    private static StepAction submit(ReconditionerWorkflow workflow, StepAction action, Map<String, Object> answers) {
        return workflow.submitStepAction(submission(action, answers, null));
    }

    private static StepSubmissionResult submitWithId(ReconditionerWorkflow workflow, String id, StepSubmission request) {
        UpdateOptions<StepSubmissionResult> options = UpdateOptions.<StepSubmissionResult>newBuilder()
                .setUpdateName("submitStepActionIdempotently")
                .setUpdateId(id)
                .setWaitForStage(WorkflowUpdateStage.COMPLETED)
                .setResultClass(StepSubmissionResult.class)
                .build();
        return WorkflowStub.fromTyped(workflow).startUpdate(options, request).getResult();
    }

    private static void assertRule(StepAction action, String section, String rule) {
        assertEquals(section, action.stepKey());
        assertEquals(1, action.rules().size());
        assertEquals(rule, action.rules().get(0).ruleKey());
    }

    @Test
    void retriesPinnedSnapshotRatherThanCurrentConfiguration() {
        WorkflowConfig pinned = new WorkflowConfig(1L, 1, "1.0", List.of(section("pinned", "SAFETY_GATE", safety("old"))));
        when(activities.loadConfigurationSnapshot(42L)).thenThrow(new RuntimeException("transient"))
                .thenReturn(pinned);
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(ReconditionerWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        testEnv.sleep(Duration.ofSeconds(5));
        assertRule(workflow.getCurrentAction(), "pinned", "old");
        verify(activities, org.mockito.Mockito.times(2)).loadConfigurationSnapshot(42L);
    }

    @Test
    void runningJobKeepsPinnedSnapshotWhenCurrentConfigurationChanges() {
        WorkflowConfig pinned = new WorkflowConfig(1L, 1, "1.0", List.of(
                section("pinned", "SAFETY_GATE", safety("first"), safety("second"))));
        java.util.concurrent.atomic.AtomicReference<WorkflowConfig> current = new java.util.concurrent.atomic.AtomicReference<>(pinned);
        when(activities.loadConfigurationSnapshot(42L)).thenAnswer(invocation -> pinned);
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(ReconditionerWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        testEnv.sleep(Duration.ofSeconds(1));
        current.set(new WorkflowConfig(2L, 2, "1.0", List.of(section("new", "SAFETY_GATE", safety("changed")))));
        assertNotEquals(pinned, current.get());
        StepAction next = submit(workflow, workflow.getCurrentAction(), Map.of("first", false));
        assertRule(next, "pinned", "second");
        verify(activities).loadConfigurationSnapshot(42L);
    }

    @Test
    void missingPayloadIdFailsBeforeCallingActivity() {
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(ReconditionerWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, null));
        assertThrows(io.temporal.client.WorkflowFailedException.class,
                () -> WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class));
        org.mockito.Mockito.verifyNoInteractions(activities);
    }

    @Test
    void missingSnapshotFailsWithoutRetryOrFallback() {
        when(activities.loadConfigurationSnapshot(42L)).thenThrow(
                io.temporal.failure.ApplicationFailure.newNonRetryableFailure("Snapshot 42 missing", "MissingConfiguration"));
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(ReconditionerWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        io.temporal.client.WorkflowFailedException failure = assertThrows(io.temporal.client.WorkflowFailedException.class,
                () -> WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class));
        assertTrue(failure.getCause().getCause().getMessage().contains("Snapshot 42 missing"));
        verify(activities, org.mockito.Mockito.times(1)).loadConfigurationSnapshot(42L);
        verify(activities).recordAuditTrail("job-1", "job-init", "JOB_STARTED", 100L, "{\"deviceIdentifier\":\"SN-1\"}");
        org.mockito.Mockito.verifyNoMoreInteractions(activities);
    }

    @Test
    void orderedRulesResumeAndCompleteWithSectionOnlyActions() {
        ReconditionerWorkflow workflow = start(
                section("initial-evidence", "PHOTO"),
                section("safety", "SAFETY_GATE", safety("battery"), safety("cable")),
                section("inspection", "INSPECTION_POINT", inspection("housing"), inspection("screen")),
                section("final", "QUALITY_GATE"));
        StepAction photo = workflow.getCurrentAction();
        assertTrue(photo.photoRequired());
        StepAction first = workflow.submitStepAction(submission(photo, Map.of(), List.of("http://storage/photo.jpg")));
        assertRule(first, "safety", "battery");
        StepAction second = submit(workflow, first, Map.of("battery", false));
        assertRule(second, "safety", "cable");
        assertEquals(second, workflow.getCurrentAction());
        assertNotEquals(first.actionRevision(), second.actionRevision());
        StepAction third = submit(workflow, second, Map.of("cable", false));
        assertRule(third, "inspection", "housing");
        StepAction fourth = submit(workflow, third, Map.of("housing", true));
        assertRule(fourth, "inspection", "screen");
        StepAction last = submit(workflow, fourth, Map.of("screen", true));
        assertEquals("final", last.stepKey());
        assertTrue(last.rules().isEmpty());
        StepAction completed = submit(workflow, last, Map.of());
        assertEquals(JobStatus.COMPLETED, completed.status());
        ReconditionerWorkflowOutput output = WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class);
        assertEquals("COMPLETED", output.finalStatus());
        assertNull(output.finalGrade());
        verify(activities).storeMediaAssetReference("job-1", "initial-evidence", "http://storage/photo.jpg", "image/jpeg");
    }

    @Test
    void safetyLocksImmediatelyAndUnlockContinuesAtNextRule() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("battery"), safety("cable")));
        StepAction first = workflow.getCurrentAction();
        StepAction locked = submit(workflow, first, Map.of("battery", true));
        assertEquals(JobStatus.AWAITING_SUPERVISOR, locked.status());
        assertEquals("safety-escalation-review", locked.stepKey());
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, locked, Map.of()));
        workflow.resolveEscalation(new EscalationResolution(500L, "UNLOCK_AND_PROCEED", "Verified safe"));
        testEnv.sleep(Duration.ofMillis(100));
        assertRule(workflow.getCurrentAction(), "safety", "cable");
        assertEquals(JobStatus.IN_PROGRESS, workflow.getJobStatus());
    }

    @Test
    void supervisorCanScrapAfterSafetyViolation() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("battery")));
        submit(workflow, workflow.getCurrentAction(), Map.of("battery", true));
        workflow.resolveEscalation(new EscalationResolution(500L, "SCRAP_DEVICE", "Unsafe"));
        assertEquals("SCRAPPED", WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class).finalStatus());
    }

    @Test
    void rejectsMissingExtraWrongAndStaleAnswersWithoutAdvancing() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("first"), safety("second")));
        StepAction first = workflow.getCurrentAction();
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, first, Map.of()));
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, first, Map.of("second", false)));
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, first, Map.of("first", false, "second", false)));
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, first, Map.of("first", "unknown")));
        assertEquals(first, workflow.getCurrentAction());
        StepAction second = submit(workflow, first, Map.of("first", false));
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, first, Map.of("first", false)));
        assertEquals(second, workflow.getCurrentAction());
    }

    @Test
    void concurrentSubmissionsCannotAdvanceTwoRules() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("first"), safety("second")));
        StepAction first = workflow.getCurrentAction();
        StepSubmission request = submission(first, Map.of("first", false), null);
        CompletableFuture<Boolean> one = CompletableFuture.supplyAsync(() -> trySubmit(workflow, request));
        CompletableFuture<Boolean> two = CompletableFuture.supplyAsync(() -> trySubmit(workflow, request));
        assertTrue(one.join() || two.join());
        two.join();
        assertRule(workflow.getCurrentAction(), "safety", "second");
    }

    @Test
    void duplicateUpdateIdReturnsOriginalEnvelopeEvenForChangedPayload() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("first"), safety("second"), safety("third")));
        StepSubmission original = submission(workflow.getCurrentAction(), Map.of("first", false), null);
        StepSubmissionResult result = submitWithId(workflow, "same-id", original);
        assertEquals(original, result.submission());
        assertNull(result.errorType());
        assertRule(result.action(), "safety", "second");
        assertEquals(result, submitWithId(workflow, "same-id", original));

        StepSubmissionResult next = submitWithId(workflow, "next-id", submission(result.action(), Map.of("second", false), null));
        assertRule(next.action(), "safety", "third");
        StepSubmission changed = submission(workflow.getCurrentAction(), Map.of("third", false), null);
        StepSubmissionResult duplicate = submitWithId(workflow, "same-id", changed);
        assertEquals(result, duplicate);
        assertNotEquals(changed, duplicate.submission());
        assertEquals(next.action(), workflow.getCurrentAction());
    }

    @Test
    void differentUpdateIdsCompeteForSameActionRevision() throws Exception {
        CountDownLatch auditStarted = new CountDownLatch(1);
        CountDownLatch releaseAudit = new CountDownLatch(1);
        doAnswer(invocation -> {
            if ("STEP_COMPLETED".equals(invocation.getArgument(2))) {
                auditStarted.countDown();
                if (!releaseAudit.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to release audit");
                }
            }
            return null;
        }).when(activities).recordAuditTrail(any(), any(), any(), any(), any());
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("first"), safety("second")));
        StepSubmission request = submission(workflow.getCurrentAction(), Map.of("first", false), null);
        CompletableFuture<StepSubmissionResult> first = CompletableFuture.supplyAsync(() -> submitWithId(workflow, "first-id", request));
        try {
            assertTrue(auditStarted.await(10, TimeUnit.SECONDS));
            StepSubmissionResult competing = submitWithId(workflow, "second-id", request);
            assertEquals(request, competing.submission());
            assertEquals("ActionInProgress", competing.errorType());
            assertNull(competing.action());
            assertEquals(competing, submitWithId(workflow, "second-id", request));
        } finally {
            releaseAudit.countDown();
        }
        StepSubmissionResult accepted = first.get(10, TimeUnit.SECONDS);
        assertNull(accepted.errorType());
        assertRule(accepted.action(), "safety", "second");
        StepSubmissionResult stale = submitWithId(workflow, "third-id", request);
        assertEquals("InvalidStepSubmission", stale.errorType());
        assertNull(stale.action());
        assertEquals(accepted.action(), workflow.getCurrentAction());
    }

    private static boolean trySubmit(ReconditionerWorkflow workflow, StepSubmission request) {
        try {
            workflow.submitStepAction(request);
            return true;
        } catch (WorkflowUpdateException expected) {
            return false;
        }
    }

    @Test
    void sectionPhotoAndRuleEvidenceAreRequired() {
        ReconditionerWorkflow workflow = start(
                section("intake", "PHOTO"),
                section("inspection", "INSPECTION_POINT", rule("evidence", "INSPECTION_POINT", Map.of("photo_required", true))));
        StepAction photo = workflow.getCurrentAction();
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, photo, Map.of()));
        StepAction evidence = workflow.submitStepAction(submission(photo, Map.of(), List.of("photo")));
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, evidence, Map.of("evidence", true)));
        assertThrows(WorkflowUpdateException.class, () -> workflow.submitStepAction(submission(evidence, Map.of("evidence", true), List.of("photo"))));
        assertEquals(evidence, workflow.getCurrentAction());
    }

    @Test
    void unsupportedRuleAndRiskActionDoNotAdvance() {
        ReconditionerWorkflow workflow = start(section("unknown", "CHECKLIST", rule("unknown", "UNSUPPORTED", Map.of())));
        StepAction action = workflow.getCurrentAction();
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, action, Map.of("unknown", true)));
        assertEquals(action, workflow.getCurrentAction());
    }

    @Test
    void unsupportedSafetyActionBlocksHazard() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", rule("battery", "SAFETY_GATE", Map.of("risk_action", "HARD_STOP"))));
        StepAction action = workflow.getCurrentAction();
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, action, Map.of("battery", true)));
        assertEquals(action, workflow.getCurrentAction());
    }

    @Test
    void missingRepairConfigurationEscalatesInsteadOfInventingARepair() {
        ReconditionerWorkflow workflow = start(section("inspection", "INSPECTION_POINT",
                rule("housing", "INSPECTION_POINT", Map.of())));
        StepAction result = submit(workflow, workflow.getCurrentAction(), Map.of("housing", false));
        assertEquals(JobStatus.AWAITING_SUPERVISOR, result.status());
        assertEquals("escalation-review", result.stepKey());
    }

    @Test
    void emptyRuleSectionDoesNotPassSilently() {
        when(activities.loadConfigurationSnapshot(42L)).thenReturn(new WorkflowConfig(1L, 1, "1.0.0",
                List.of(section("safety", "SAFETY_GATE"))));
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(
                ReconditionerWorkflow.class, WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        WorkflowFailedException failure = assertThrows(WorkflowFailedException.class,
                () -> WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class));
        var cause = (io.temporal.failure.ApplicationFailure) failure.getCause();
        assertEquals("InvalidConfiguration", cause.getType());
        assertTrue(cause.isNonRetryable());
        assertTrue(cause.getOriginalMessage().contains("safety"));
    }

    @Test
    void searchAttributesTrackEscalationRetryAndCompletion() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("battery")));
        submit(workflow, workflow.getCurrentAction(), Map.of("battery", true));
        workflow.resolveEscalation(new EscalationResolution(500L, "RETRY_STEP", "Inspect again"));
        testEnv.sleep(Duration.ofMillis(100));
        submit(workflow, workflow.getCurrentAction(), Map.of("battery", false));
        WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class);
        List<String> statuses = testEnv.getWorkflowExecutionHistory(WorkflowStub.fromTyped(workflow).getExecution())
                .getEvents().stream().filter(event -> event.hasUpsertWorkflowSearchAttributesEventAttributes())
                .map(event -> event.getUpsertWorkflowSearchAttributesEventAttributes().getSearchAttributes()
                        .getIndexedFieldsOrThrow("JobStatus").getData().toStringUtf8())
                .toList();
        assertEquals(List.of("\"IN_PROGRESS\"", "\"AWAITING_SUPERVISOR\"", "\"IN_PROGRESS\"", "\"COMPLETED\""), statuses);
    }

    @Test
    void approvedActionRequiresConfirmation() {
        ReconditionerWorkflow workflow = start(
                section("actions", "APPROVED_ACTION", rule("clean", "APPROVED_ACTION", Map.of())));
        StepAction action = workflow.getCurrentAction();
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, action, Map.of("clean", false)));
        assertEquals(action, workflow.getCurrentAction());
        assertEquals(JobStatus.COMPLETED, submit(workflow, action, Map.of("clean", true)).status());
    }

    @Test
    void statusInfoReportsProgressAndCompletion() {
        ReconditionerWorkflow workflow = start(section("inspection", "INSPECTION_POINT", inspection("first"), inspection("second")));
        StepAction first = workflow.getCurrentAction();
        assertEquals(new JobStatusInfo("job-1", JobStatus.IN_PROGRESS, "inspection", 0, null), workflow.getStatusInfo());
        StepAction second = submit(workflow, first, Map.of("first", true));
        assertEquals(new JobStatusInfo("job-1", JobStatus.IN_PROGRESS, "inspection", 1, null), workflow.getStatusInfo());
        StepAction completed = submit(workflow, second, Map.of("second", true));
        assertEquals(new JobStatusInfo("job-1", JobStatus.COMPLETED, completed.stepKey(), 2, null), workflow.getStatusInfo());
    }

    @Test
    void statusInfoReportsEscalationAndScrapWithoutGrade() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("hazard")));
        StepAction escalation = submit(workflow, workflow.getCurrentAction(), Map.of("hazard", true));
        JobStatusInfo info = workflow.getStatusInfo();
        assertEquals(JobStatus.AWAITING_SUPERVISOR, info.status());
        assertEquals(escalation.stepKey(), info.currentStepKey());
        assertNull(info.finalGrade());
        workflow.resolveEscalation(new EscalationResolution(500L, "SCRAP_DEVICE", "Unsafe"));
        WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class);
        info = workflow.getStatusInfo();
        assertEquals(JobStatus.SCRAPPED, info.status());
        assertEquals("device-scrapped", info.currentStepKey());
        assertNull(info.finalGrade());
    }

    @Test
    void mappedCorrectiveActionDrivesRetestAndCompletion() {
        var apiRule = new nl.saxion.e6.recondition.api.v1.model.Rule()
                .ruleKey("filter").metadata(Map.of("fixable", true, "corrective_action", "Clean the filter"));
        var apiSection = new nl.saxion.e6.recondition.api.v1.model.ConfigurationSection()
                .sectionDefinition(new nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition()
                        .sectionKey("inspection").ruleType(nl.saxion.e6.recondition.api.v1.model.RuleType.INSPECTION_POINT))
                .rules(List.of(apiRule));
        var version = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion()
                .versionNumber(1).schemaVersion("1.0.0").configurationSections(List.of(apiSection));
        WorkflowConfig config = org.mapstruct.factory.Mappers.getMapper(WorkflowConfigMapper.class).toWorkflowConfig(version);
        ReconditionerWorkflow workflow = start(config.sections().get(0));
        StepAction corrective = submit(workflow, workflow.getCurrentAction(), Map.of("filter", false));
        assertEquals("corrective-actions", corrective.stepKey());
        assertTrue(corrective.rules().get(0).description().contains("Clean the filter"));
        StepAction retest = submit(workflow, corrective, Map.of("corrective-fix-confirm", true));
        assertRule(retest, "inspection", "filter");
        assertEquals(JobStatus.COMPLETED, submit(workflow, retest, Map.of("filter", true)).status());
    }

    @Test
    void correctiveRetestReturnsToFailedRuleAndThenContinues() throws Exception {
        ReconditionerWorkflow workflow = start(section("inspection", "INSPECTION_POINT", inspection("first"), inspection("second")));
        StepAction second = submit(workflow, workflow.getCurrentAction(), Map.of("first", true));
        assertEquals(1, workflow.getStatusInfo().totalStepsCompleted());
        StepAction corrective = submit(workflow, second, Map.of("second", false));
        assertEquals(1, workflow.getStatusInfo().totalStepsCompleted());
        assertEquals("corrective-actions", corrective.stepKey());
        StepAction retest = submit(workflow, corrective, Map.of("corrective-fix-confirm", true));
        assertEquals(1, workflow.getStatusInfo().totalStepsCompleted());
        assertRule(retest, "inspection", "second");
        assertTrue(retest.displayName().contains("Retest"));
        assertNotEquals(second.actionRevision(), retest.actionRevision());
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, second, Map.of("second", true)));
        assertEquals(JobStatus.COMPLETED, submit(workflow, retest, Map.of("second", true)).status());
        assertEquals(2, WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class).totalStepsCompleted());
        WorkflowReplayer.replayWorkflowExecution(
                testEnv.getWorkflowExecutionHistory(WorkflowStub.fromTyped(workflow).getExecution()),
                ReconditionerWorkflowImpl.class);
    }

    @Test
    void repeatedDefectEscalatesInsteadOfRestartingCorrectiveLoop() {
        ReconditionerWorkflow workflow = start(section("inspection", "INSPECTION_POINT", inspection("housing")));
        StepAction corrective = submit(workflow, workflow.getCurrentAction(), Map.of("housing", false));
        assertEquals(0, workflow.getStatusInfo().totalStepsCompleted());
        StepAction retest = submit(workflow, corrective, Map.of("corrective-fix-confirm", true));
        StepAction escalation = submit(workflow, retest, Map.of("housing", false));
        assertEquals(JobStatus.AWAITING_SUPERVISOR, escalation.status());
        assertEquals("escalation-review", escalation.stepKey());
        assertEquals(0, workflow.getStatusInfo().totalStepsCompleted());
    }

    @Test
    void retryRestoresLockedRuleWithoutReusingItsAnswer() {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("first"), safety("second")));
        StepAction second = submit(workflow, workflow.getCurrentAction(), Map.of("first", false));
        submit(workflow, second, Map.of("second", true));
        assertEquals(1, workflow.getStatusInfo().totalStepsCompleted());
        workflow.resolveEscalation(new EscalationResolution(500L, "RETRY_STEP", "Repeat check"));
        testEnv.sleep(Duration.ofMillis(100));
        StepAction retry = workflow.getCurrentAction();
        assertRule(retry, "safety", "second");
        assertNotEquals(second.actionRevision(), retry.actionRevision());
        assertThrows(WorkflowUpdateException.class, () -> submit(workflow, second, Map.of("second", false)));
        assertEquals(JobStatus.COMPLETED, submit(workflow, retry, Map.of("second", false)).status());
        assertEquals(2, WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class).totalStepsCompleted());
    }

    @Test
    void rejectsUnsupportedEmptyLaterSectionDuringInitialization() {
        when(activities.loadConfigurationSnapshot(42L)).thenReturn(new WorkflowConfig(1L, 1, "1.0.0",
                List.of(section("first", "INSPECTION_POINT", inspection("first")), section("empty", "INSPECTION_POINT"))));
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(
                ReconditionerWorkflow.class, WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        WorkflowFailedException failure = assertThrows(WorkflowFailedException.class,
                () -> WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class));
        var cause = (io.temporal.failure.ApplicationFailure) failure.getCause();
        assertEquals("InvalidConfiguration", cause.getType());
        assertTrue(cause.isNonRetryable());
        assertTrue(cause.getOriginalMessage().contains("empty"));
        assertTrue(cause.getOriginalMessage().contains("no rules"));
    }

    @Test
    void rejectsEmptyConfiguration() {
        when(activities.loadConfigurationSnapshot(42L)).thenReturn(new WorkflowConfig(1L, 1, "1.0.0", List.of()));
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(
                ReconditionerWorkflow.class, WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        WorkflowFailedException failure = assertThrows(WorkflowFailedException.class,
                () -> WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class));
        var cause = (io.temporal.failure.ApplicationFailure) failure.getCause();
        assertEquals("MissingConfiguration", cause.getType());
        assertTrue(cause.isNonRetryable());
    }

    @Test
    void retriesSnapshotLoadAndKeepsLoadedConfiguration() throws Exception {
        WorkflowConfig pinned = new WorkflowConfig(null, 1, "1.0.0",
                List.of(section("inspection", "INSPECTION_POINT", inspection("first"), inspection("second"))),
                List.of(10L, 20L));
        when(activities.loadConfigurationSnapshot(42L))
                .thenThrow(new RuntimeException("temporary failure"))
                .thenReturn(pinned);
        testEnv.start();
        ReconditionerWorkflow workflow = client.newWorkflowStub(
                ReconditionerWorkflow.class, WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
        WorkflowClient.start(workflow::run, new ReconditionerWorkflowInput("job-1", 1L, "SN-1", 100L, 10L, 42L));
        StepAction initial = null;
        for (int i = 0; i < 100 && initial == null; i++) {
            initial = workflow.getCurrentAction();
            if (initial == null) testEnv.sleep(Duration.ofMillis(100));
        }
        assertNotNull(initial);
        assertRule(initial, "inspection", "first");
        when(activities.loadConfigurationSnapshot(42L)).thenReturn(
                new WorkflowConfig(99L, 2, "1.0.0", List.of(section("changed", "INSPECTION_POINT", inspection("new")))));
        StepAction second = submit(workflow, initial, Map.of("first", true));
        assertRule(second, "inspection", "second");
        assertEquals(JobStatus.COMPLETED, submit(workflow, second, Map.of("second", true)).status());
        verify(activities, times(2)).loadConfigurationSnapshot(42L);
        var resultPayload = testEnv.getWorkflowExecutionHistory(WorkflowStub.fromTyped(workflow).getExecution())
                .getEvents().stream()
                .filter(event -> event.hasActivityTaskCompletedEventAttributes()
                        && event.getActivityTaskCompletedEventAttributes().getResult().getPayloadsCount() > 0)
                .findFirst().orElseThrow().getActivityTaskCompletedEventAttributes().getResult().getPayloads(0);
        WorkflowConfig recorded = new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(resultPayload.getData().toStringUtf8(), WorkflowConfig.class);
        assertEquals(List.of(10L, 20L), recorded.sourceVersionIds());
        assertNull(recorded.configurationVersionId());
    }

    @Test
    void replaysNewExecutionHistory() throws Exception {
        ReconditionerWorkflow workflow = start(section("safety", "SAFETY_GATE", safety("first"), safety("second")));
        StepAction second = submit(workflow, workflow.getCurrentAction(), Map.of("first", false));
        submit(workflow, second, Map.of("second", false));
        WorkflowStub.fromTyped(workflow).getResult(ReconditionerWorkflowOutput.class);
        WorkflowReplayer.replayWorkflowExecution(
                testEnv.getWorkflowExecutionHistory(WorkflowStub.fromTyped(workflow).getExecution()),
                ReconditionerWorkflowImpl.class);
    }
}
