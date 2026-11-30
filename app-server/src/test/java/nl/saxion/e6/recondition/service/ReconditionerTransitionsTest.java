package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.service.ReconditionerTransitions.State;
import nl.saxion.e6.recondition.domain.workflow.EscalationResolution;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;
import org.junit.jupiter.api.Test;

class ReconditionerTransitionsTest {
  private WorkflowConfig config(String type, Boolean risk, Boolean fixable, String corrective, PhotoRequiredType photo) {
    return new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection",
        type, true, 1, List.of(new WorkflowRuleConfig("check", type, "Check", "", risk, fixable, corrective, photo)))));
  }

  private State submit(WorkflowConfig config, State state, Object value) {
    return ReconditionerTransitions.submit(config, state, new StepSubmission(state.action().stepKey(), 1L,
        Map.of(state.action().rules().get(0).ruleKey(), value), null, null, state.action().actionRevision()));
  }

  private State submitWithPhoto(WorkflowConfig config, State state, Object value) {
    return ReconditionerTransitions.submit(config, state, new StepSubmission(state.action().stepKey(), 1L,
        Map.of(state.action().rules().get(0).ruleKey(), value), List.of("asset"), null,
        state.action().actionRevision()));
  }

  @Test
  void photoPoliciesDependOnOutcome() {
    WorkflowConfig always = config("INSPECTION_POINT", null, null, null, PhotoRequiredType.YES);
    State initial = ReconditionerTransitions.start("job", always);
    assertTrue(initial.action().photoRequired());
    assertThrows(IllegalArgumentException.class, () -> submit(always, initial, true));
    assertEquals(JobStatus.COMPLETED, submitWithPhoto(always, initial, true).status());

    WorkflowConfig conditional = config("INSPECTION_POINT", true, null, null, PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME);
    State inspection = ReconditionerTransitions.start("job", conditional);
    assertEquals(false, inspection.action().photoRequired());
    assertEquals(JobStatus.COMPLETED, submit(conditional, inspection, true).status());
    assertThrows(IllegalArgumentException.class, () -> submit(conditional, inspection, false));
    assertEquals(JobStatus.AWAITING_SUPERVISOR, submitWithPhoto(conditional, inspection, false).status());

    WorkflowConfig safety = config("SAFETY_GATE", true, null, null, PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME);
    State gate = ReconditionerTransitions.start("job", safety);
    assertEquals(JobStatus.COMPLETED, submit(safety, gate, false).status());
    assertThrows(IllegalArgumentException.class, () -> submit(safety, gate, true));
    assertEquals(JobStatus.AWAITING_SUPERVISOR, submitWithPhoto(safety, gate, true).status());

    WorkflowConfig never = config("INSPECTION_POINT", true, null, null, PhotoRequiredType.NO);
    assertEquals(JobStatus.AWAITING_SUPERVISOR, submit(never, ReconditionerTransitions.start("job", never), false).status());
  }

  @Test
  void approvedActionExposesInstructionsAndRequiresConfirmation() {
    WorkflowRuleConfig rule = new WorkflowRuleConfig("repair", "APPROVED_ACTION", "Repair", "Replace the seal", null, null, null, null);
    WorkflowConfig config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("repair", "Repair", "APPROVED_ACTION", true, 1, List.of(rule))));
    State initial = ReconditionerTransitions.start("job", config);
    assertEquals("ACTION_CONFIRM", initial.action().stepType());
    assertEquals("Replace the seal", initial.action().instructionText());
    assertEquals("Replace the seal", initial.action().rules().get(0).description());
    assertThrows(IllegalArgumentException.class, () -> submit(config, initial, false));
    assertEquals(JobStatus.COMPLETED, submit(config, initial, true).status());
  }

  @Test
  void correctiveRetestAndCompletion() {
    WorkflowConfig config = config("INSPECTION_POINT", false, true, "Repair", null);
    State start = ReconditionerTransitions.start("job", config);
    assertEquals(true, start.action().rules().get(0).fixable());
    assertEquals("Repair", start.action().rules().get(0).correctiveAction());
    State corrective = submit(config, start, false);
    assertEquals("corrective-actions", corrective.action().stepKey());
    assertEquals("Repair", corrective.action().rules().get(0).description());
    assertThrows(IllegalArgumentException.class, () -> submit(config, corrective, false));
    State retest = submit(config, corrective, true);
    assertTrue(retest.action().displayName().startsWith("Retest:"));
    State complete = submit(config, retest, true);
    assertEquals(JobStatus.COMPLETED, complete.status());
    assertEquals(1, complete.completed());
    assertEquals(4, complete.action().actionRevision());
    assertThrows(IllegalStateException.class, () -> submit(config, retest, false));
  }

  @Test
  void inspectionLockTakesPrecedenceOverRepair() {
    WorkflowConfig config = config("INSPECTION_POINT", true, true, "Repair", null);
    assertEquals(JobStatus.AWAITING_SUPERVISOR,
        submit(config, ReconditionerTransitions.start("job", config), false).status());
  }

  @Test
  void safetyAndResolution() {
    WorkflowConfig config = config("SAFETY_GATE", true, null, null, null);
    State start = ReconditionerTransitions.start("job", config);
    State locked = submit(config, start, true);
    assertEquals(JobStatus.AWAITING_SUPERVISOR, locked.status());
    assertSame(locked, ReconditionerTransitions.resolve(config, locked, new EscalationResolution(1L, "RETRY_STEP", " ")));
    State retry = ReconditionerTransitions.resolve(config, locked, new EscalationResolution(1L, "RETRY_STEP", "checked"));
    assertEquals(JobStatus.IN_PROGRESS, retry.status());
    assertEquals(3, retry.action().actionRevision());
    assertEquals(JobStatus.SCRAPPED, ReconditionerTransitions.resolve(config, locked,
        new EscalationResolution(1L, "SCRAP_DEVICE", "unsafe")).status());
    State complete = ReconditionerTransitions.resolve(config, locked, new EscalationResolution(1L, "UNLOCK_AND_PROCEED", "safe"));
    assertEquals(JobStatus.COMPLETED, complete.status());
    assertEquals(0, complete.completed());
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, retry,
        new StepSubmission("inspection", 1L, Map.of("check", false), null, null, 1L)));
  }

  @Test
  void missingCorrectiveInstruction() {
    WorkflowConfig nonfixable = config("INSPECTION_POINT", true, true, null, null);
    assertEquals(JobStatus.AWAITING_SUPERVISOR, submit(nonfixable, ReconditionerTransitions.start("job", nonfixable), false).status());
  }

  @Test
  void sectionOnlyEvidenceAndMultipleRules() {
    WorkflowSectionConfig photo = new WorkflowSectionConfig("evidence", "Evidence", "PHOTO", true, 0, List.of());
    WorkflowSectionConfig inspection = new WorkflowSectionConfig("checks", "Checks", "INSPECTION_POINT", true, 1,
        List.of(new WorkflowRuleConfig("one", "INSPECTION_POINT", "One", "", null, null, null, null),
            new WorkflowRuleConfig("two", "INSPECTION_POINT", "Two", "", null, null, null, null)));
    WorkflowConfig config = new WorkflowConfig(1L, "1", List.of(photo, inspection));
    State initial = ReconditionerTransitions.start("job", config);
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, initial,
        new StepSubmission("evidence", 1L, Map.of(), List.of(), null, 1L)));
    State first = ReconditionerTransitions.submit(config, initial,
        new StepSubmission("evidence", 1L, Map.of(), List.of("asset"), null, 1L));
    assertEquals("one", first.action().rules().get(0).ruleKey());
    State second = submit(config, first, true);
    assertEquals("two", second.action().rules().get(0).ruleKey());
    assertEquals(3, submit(config, second, true).completed());
  }

  @Test
  void unacceptableOutcomesFailClosedWithoutLockAndRepairStillWorks() {
    WorkflowConfig safety = config("SAFETY_GATE", false, null, null, null);
    State gate = ReconditionerTransitions.start("job", safety);
    assertEquals(false, gate.action().rules().get(0).lockJobOnUnacceptableOutcome());
    assertThrows(IllegalStateException.class, () -> submit(safety, gate, true));
    assertEquals(JobStatus.IN_PROGRESS, gate.status());
    assertEquals(0, gate.completed());

    WorkflowConfig inspection = config("INSPECTION_POINT", false, null, null, null);
    State check = ReconditionerTransitions.start("job", inspection);
    assertThrows(IllegalStateException.class, () -> submit(inspection, check, false));
    assertEquals(JobStatus.COMPLETED, submit(inspection, check, true).status());

    WorkflowConfig fixable = config("INSPECTION_POINT", false, true, "Repair", null);
    State repair = submit(fixable, ReconditionerTransitions.start("job", fixable), false);
    State retest = submit(fixable, repair, true);
    assertThrows(IllegalStateException.class, () -> submit(fixable, retest, false));
    assertEquals(JobStatus.COMPLETED, submit(fixable, retest, true).status());
  }
}