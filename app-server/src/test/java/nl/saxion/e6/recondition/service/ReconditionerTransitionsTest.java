package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.UnacceptableOutcomeType;
import nl.saxion.e6.recondition.service.ReconditionerTransitions.State;
import nl.saxion.e6.recondition.domain.workflow.EscalationResolution;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;
import org.junit.jupiter.api.Test;

class ReconditionerTransitionsTest {
  @Test
  void correctionRequiresExplicitChoiceAcrossUnlimitedRetests() throws Exception {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, true, "Fix", null,
        null, false);
    var config = new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    var state = ReconditionerTransitions.start("job", config);
    var initial = state;
    assertThrows(IllegalStateException.class, () -> submit(config, initial, false));
    for (int i = 0; i < 6; i++) {
      state = ReconditionerTransitions.submit(config, state, new StepSubmission("inspection", 1L, Map.of("check", false), null, null, state.action().actionRevision(), false, "CORRECT_AND_RETEST"));
      state = ReconditionerTransitions.submit(config, state, new StepSubmission("corrective-actions", 1L, Map.of("corrective-fix-confirm", true), null, null, state.action().actionRevision()));
      state = new com.fasterxml.jackson.databind.ObjectMapper().readValue(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(state), State.class);
      var retry = state;
      assertThrows(IllegalStateException.class, () -> submit(config, retry, false));
      assertEquals(JobStatus.IN_PROGRESS, state.status());
    }
    assertEquals(JobStatus.COMPLETED, submit(config, state, true).status());
  }

  @Test
  void repeatedFailedRetestsRespectAlternativeResponsesAndEvidence() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, true, "Fix",
        PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME, null, false);
    var config = new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    var state = ReconditionerTransitions.start("job", config);
    for (int i = 0; i < 5; i++) {
      state = ReconditionerTransitions.submit(config, state, new StepSubmission("inspection", 1L, Map.of("check", false),
          List.of("photo"), null, state.action().actionRevision(), false, "CORRECT_AND_RETEST"));
      state = submit(config, state, true);
    }
    var retest = state;
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, retest,
        new StepSubmission("inspection", 1L, Map.of("check", false), null, null, retest.action().actionRevision(), false, "ESCALATE")));
    for (var response : List.of("HOLD", "SCRAP", "REJECT", "ESCALATE")) {
      var result = ReconditionerTransitions.submit(config, retest, new StepSubmission("inspection", 1L,
          Map.of("check", false), List.of("photo"), null, retest.action().actionRevision(), false, response));
      assertEquals(switch (response) {
        case "HOLD" -> JobStatus.ON_HOLD;
        case "SCRAP" -> JobStatus.SCRAPPED;
        case "REJECT" -> JobStatus.REJECTED;
        default -> JobStatus.ESCALATED;
      }, result.status());
    }
    assertEquals(JobStatus.SAFETY_STOP, ReconditionerTransitions.submit(config, retest,
        new StepSubmission("inspection", 1L, Map.of("check", false), List.of("photo"), null,
            retest.action().actionRevision(), true, "SCRAP")).status());
  }

  @Test
  void correctionSurvivesHoldAndWorksInNextSectionOccurrence() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, true, "Fix", null,
        null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("inspection", "First", "INSPECTION_POINT", List.of(rule)),
        new WorkflowSectionConfig("inspection", "Second", "INSPECTION_POINT", List.of(rule))));
    var state = correct(config, ReconditionerTransitions.start("job", config));
    state = ReconditionerTransitions.pause(state, state.action().actionRevision());
    state = ReconditionerTransitions.resume(state, state.action().actionRevision());
    assertTrue(state.corrective());
    state = submit(config, state, true);
    state = ReconditionerTransitions.submit(config, state, new StepSubmission("inspection", 1L, Map.of("check", false), null, null,
        state.action().actionRevision(), false, "HOLD"));
    state = ReconditionerTransitions.resume(state, state.action().actionRevision());
    assertTrue(state.retest());
    state = submit(config, state, true);
    assertEquals("Second", state.action().currentSection());
    assertTrue(correct(config, state).corrective());
  }

  @Test
  void correctionRejectsUnpinnedAndIneligibleRules() {
    for (var rule : List.of(
        new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, false, "Fix", null, null, false),
        new WorkflowRuleConfig("check", "APPROVED_ACTION", "Check", "", false, true, "Fix", null, null, false))) {
      var config = new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection", rule.ruleType(), List.of(rule))));
      var state = ReconditionerTransitions.start("job", config);
      assertThrows(IllegalArgumentException.class, () -> correct(config, state));
    }
  }
  @Test
  void fixableInspectionCanBeCorrectedWithBlankInstructions() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, true, " ", null,
        null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    assertTrue(correct(config, ReconditionerTransitions.start("job", config)).corrective());
  }
  @Test
  void safetyHoldRewindsOnlyCreditedProgressInCurrentOccurrenceAcrossPersistence() throws Exception {
    var first = new WorkflowRuleConfig("one", "SAFETY_GATE", "One", "", false, false, null, null);
    var second = new WorkflowRuleConfig("two", "SAFETY_GATE", "Two", "", false, false, null, null,
        null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("gate-1", "Gate", "SAFETY_GATE", List.of(first, second)),
        new WorkflowSectionConfig("gate-2", "Gate", "SAFETY_GATE", List.of(first, second))));
    var state = ReconditionerTransitions.start("job", config);
    for (String section : List.of("gate-1", "gate-2")) {
      int prior = section.equals("gate-1") ? 0 : 2;
      state = ReconditionerTransitions.submit(config, state,
          new StepSubmission(section, 1L, Map.of("one", false), null, null, state.action().actionRevision()));
      assertEquals(prior + 1, state.completed());
      for (int i = 0; i < 2; i++) {
        state = ReconditionerTransitions.submit(config, state,
            new StepSubmission(section, 1L, Map.of("two", true), null, null, state.action().actionRevision(), false, "HOLD"));
        assertEquals(prior, state.completed());
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        state = mapper.readValue(mapper.writeValueAsString(state), State.class);
        state = ReconditionerTransitions.resume(state, state.action().actionRevision());
        state = ReconditionerTransitions.submit(config, state,
            new StepSubmission(section, 1L, Map.of("one", false), null, null, state.action().actionRevision()));
        assertEquals(prior + 1, state.completed());
      }
      state = ReconditionerTransitions.submit(config, state,
          new StepSubmission(section, 1L, Map.of("two", false), null, null, state.action().actionRevision()));
      assertEquals(prior + 2, state.completed());
    }
    assertEquals(JobStatus.COMPLETED, state.status());
  }

  @Test
  void safetyHoldDoesNotSubtractSupervisorSkippedRules() {
    var locked = new WorkflowRuleConfig("locked", "SAFETY_GATE", "Locked", "", true, false, null, null);
    var hold = new WorkflowRuleConfig("hold", "SAFETY_GATE", "Hold", "", false, false, null, null,
        null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("gate", "Gate", "SAFETY_GATE", List.of(locked, hold))));
    var state = ReconditionerTransitions.start("job", config);
    state = ReconditionerTransitions.submit(config, state,
        new StepSubmission("gate", 1L, Map.of("locked", true), null, null, state.action().actionRevision()));
    state = ReconditionerTransitions.resolve(config, state, new EscalationResolution(1L, "UNLOCK_AND_PROCEED", "checked"));
    state = ReconditionerTransitions.submit(config, state,
        new StepSubmission("gate", 1L, Map.of("hold", true), null, null, state.action().actionRevision(), false, "HOLD"));
    assertEquals(0, state.completed());
    assertEquals(0, state.rule());
  }

  @Test
  void pauseResumeChecksRevisionAndPreservesCurrentAction() {
    var config = config("INSPECTION_POINT", false, null, null, null);
    var start = ReconditionerTransitions.start("job", config);
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.pause(start, 2));
    var held = ReconditionerTransitions.pause(start, 1);
    assertEquals(JobStatus.ON_HOLD, held.status());
    assertEquals(2, held.action().actionRevision());
    assertThrows(IllegalStateException.class, () -> ReconditionerTransitions.pause(held, 2));
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.resume(held, 1));
    var resumed = ReconditionerTransitions.resume(held, 2);
    assertEquals(JobStatus.IN_PROGRESS, resumed.status());
    assertEquals(3, resumed.action().actionRevision());
    assertEquals(start.action().rules(), resumed.action().rules());
  }

  @Test
  void safetyGateHoldResetsOnlyCurrentSectionAndHazardsAndLocksWin() {
    var first = new WorkflowRuleConfig("one", "SAFETY_GATE", "One", "", false, false, null, null);
    var second = new WorkflowRuleConfig("two", "SAFETY_GATE", "Two", "", false, false, null, null,
        null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("gate", "Gate", "SAFETY_GATE", List.of(first, second))));
    var start = ReconditionerTransitions.start("job", config);
    var next = ReconditionerTransitions.submit(config, start,
        new StepSubmission("gate", 1L, Map.of("one", false), null, null, 1L));
    var hazard = ReconditionerTransitions.submit(config, next,
        new StepSubmission("gate", 1L, Map.of("two", true), null, null, 2L, true, "HOLD"));
    assertEquals(JobStatus.SAFETY_STOP, hazard.status());
    assertThrows(IllegalStateException.class, () -> ReconditionerTransitions.resume(hazard, hazard.action().actionRevision()));
    var held = ReconditionerTransitions.submit(config, next,
        new StepSubmission("gate", 1L, Map.of("two", true), null, null, 2L, false, "HOLD"));
    var resumed = ReconditionerTransitions.resume(held, held.action().actionRevision());
    assertEquals("one", resumed.action().rules().get(0).ruleKey());
    assertEquals(0, resumed.rule());
    var locked = new WorkflowRuleConfig("two", "SAFETY_GATE", "Two", "", true, false, null, null,
        null, false);
    var lockedConfig = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("gate", "Gate", "SAFETY_GATE", List.of(locked))));
    var lockedResult = ReconditionerTransitions.submit(lockedConfig, ReconditionerTransitions.start("job", lockedConfig),
        new StepSubmission("gate", 1L, Map.of("two", true), null, null, 1L, false, "HOLD"));
    assertEquals(JobStatus.AWAITING_SUPERVISOR, lockedResult.status());
    assertThrows(IllegalStateException.class, () -> ReconditionerTransitions.resume(lockedResult, lockedResult.action().actionRevision()));
  }

  @Test
  void responsesMustBePinnedAndUnacceptable() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, false,
        null, PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME, null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    var start = ReconditionerTransitions.start("job", config);
    assertEquals(JobStatus.SCRAPPED, ReconditionerTransitions.submit(config, start,
        new StepSubmission("inspection", 1L, Map.of("check", false), List.of("photo"), null, 1L, false, "SCRAP")).status());
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, start,
        new StepSubmission("inspection", 1L, Map.of("check", true), null, null, 1L, false, "HOLD")));
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, start,
        new StepSubmission("inspection", 1L, Map.of("check", false), null, null, 1L, false, "HOLD")));
  }
  @Test
  void pinnedHoldScrapAndRejectRespectSafetyAndLockPrecedence() {
    for (var response : List.of("HOLD", "SCRAP", "REJECT")) {
      var rule = new WorkflowRuleConfig("check", "SAFETY_GATE", "Check", "", false, false,
          null, null, null, false);
      var config = new WorkflowConfig(1L, "1", List.of(
          new WorkflowSectionConfig("gate", "Gate", "SAFETY_GATE", List.of(rule))));
      var initial = ReconditionerTransitions.start("job", config);
      var result = ReconditionerTransitions.submit(config, initial,
          new StepSubmission("gate", 1L, Map.of("check", true), null, null, 1L, false, response));
      assertEquals(switch (response) {
        case "HOLD" -> JobStatus.ON_HOLD;
        case "SCRAP" -> JobStatus.SCRAPPED;
        default -> JobStatus.REJECTED;
      }, result.status());
    }
  }
  @Test
  void operatorHazardAndEscalationRespectPinnedPolicy() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, true,
        "Repair", null, null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    var initial = ReconditionerTransitions.start("job", config);
    var hazard = ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 1L, Map.of("check", false), null, null, 1L, true, null));
    assertEquals(JobStatus.SAFETY_STOP, hazard.status());
    assertEquals("check", hazard.action().rules().get(0).ruleKey());
    var escalation = new StepSubmission("inspection", 1L, Map.of("check", false), null, null, 1L, false, "ESCALATE");
    assertEquals(JobStatus.ESCALATED, ReconditionerTransitions.submit(config, initial, escalation).status());
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 1L, Map.of("check", true), null, null, 1L, false, "ESCALATE")));
    assertEquals(JobStatus.ON_HOLD, ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 1L, Map.of("check", false), null, null, 1L, false, "HOLD")).status());
    var denied = new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection",
        "INSPECTION_POINT", List.of(new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "",
            false, false, null, null, null, false)))));
    assertEquals(JobStatus.ESCALATED, ReconditionerTransitions.submit(denied,
        ReconditionerTransitions.start("job", denied), escalation).status());
    var locked = new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection",
        "INSPECTION_POINT", List.of(new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "",
            true, false, null, null, null, false)))));
    assertEquals(JobStatus.AWAITING_SUPERVISOR, ReconditionerTransitions.submit(locked,
        ReconditionerTransitions.start("job", locked), escalation).status());
  }
  @Test
  void hazardRequiresValidUnacceptableRuleAndEvidence() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, true,
        "Repair", PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME, null, false);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    var initial = ReconditionerTransitions.start("job", config);
    for (var answers : List.of(Map.<String, Object>of(), Map.<String, Object>of("check", "invalid"),
        Map.<String, Object>of("check", true), Map.<String, Object>of("other", false))) {
      assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, initial,
          new StepSubmission("inspection", 1L, answers, List.of("asset"), null, 1L, true, null)));
    }
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 1L, Map.of("check", false), null, null, 1L, true, null)));
    var stopped = ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 1L, Map.of("check", false), List.of("asset"), null, 1L, true, null));
    assertEquals(JobStatus.SAFETY_STOP, stopped.status());
    assertEquals("check", stopped.action().rules().get(0).ruleKey());

    var corrective = ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 1L, Map.of("check", false), List.of("asset"), null, 1L, false, "CORRECT_AND_RETEST"));
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, corrective,
        new StepSubmission(corrective.action().stepKey(), corrective.action().actionRevision(),
            Map.of("corrective-fix-confirm", true), null, null, 1L, true, null)));
    var photo = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("photo", "Photo", "PHOTO", List.of())));
    var section = ReconditionerTransitions.start("job", photo);
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(photo, section,
        new StepSubmission("photo", 1L, Map.of(), List.of("asset"), null, 1L, true, null)));
  }

  @Test
  void markedSafetyFailureStopsRegardlessOfLockAndAllowedResponses() {
    for (boolean locked : List.of(false, true)) {
      var rule = new WorkflowRuleConfig("check", "SAFETY_GATE", "Check", "", locked, false,
          null, null, null, true);
      var config = new WorkflowConfig(1L, "1", List.of(
          new WorkflowSectionConfig("gate", "Gate", "SAFETY_GATE", List.of(rule))));
      var initial = ReconditionerTransitions.start("job", config);
      var stopped = ReconditionerTransitions.submit(config, initial,
          new StepSubmission("gate", 1L, Map.of("check", true), null, null, 1L, false, "ESCALATE"));
      assertEquals(JobStatus.SAFETY_STOP, stopped.status());
      assertEquals("gate", stopped.action().currentSectionKey());
      assertEquals("check", stopped.action().rules().get(0).ruleKey());
    }
  }
  @Test
  void safetyRelatedInspectionStopsBeforeLockOrCorrectionAndCanRetry() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", true, true,
        "Repair", null, null, true);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    var initial = ReconditionerTransitions.start("job", config);
    var stopped = submit(config, initial, false);
    assertEquals(true, initial.action().rules().get(0).safetyRelated());
    assertEquals(true, stopped.action().rules().get(0).safetyRelated());
    assertEquals(JobStatus.SAFETY_STOP, stopped.status());
    assertEquals("inspection", stopped.action().currentSectionKey());
    assertEquals("check", stopped.action().rules().get(0).ruleKey());
    assertThrows(IllegalStateException.class, () -> submit(config, stopped, true));
    assertSame(stopped, ReconditionerTransitions.resolve(config, stopped,
        new EscalationResolution(1L, "RETRY_STEP", " ")));
    var retried = ReconditionerTransitions.resolve(config, stopped,
        new EscalationResolution(1L, "RETRY_STEP", "reviewed"));
    assertEquals(JobStatus.IN_PROGRESS, retried.status());
    assertEquals(JobStatus.COMPLETED, submit(config, retried, true).status());
  }
  @Test
  void repeatedSectionKeepsPinnedOccurrenceThroughLockAndScrap() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", true, null, null, null);
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("repeat", "First", "INSPECTION_POINT", List.of(rule)),
        new WorkflowSectionConfig("repeat", "Second", "INSPECTION_POINT", List.of(rule))));
    var first = ReconditionerTransitions.start("job", config);
    assertEquals("First", first.action().currentSection());
    var second = submit(config, first, true);
    assertEquals("repeat", second.action().currentSectionKey());
    assertEquals("Second", second.action().currentSection());
    var locked = submit(config, second, false);
    assertEquals("Second", locked.action().currentSection());
    var scrapped = ReconditionerTransitions.resolve(config, locked,
        new EscalationResolution(1L, "SCRAP_DEVICE", "unsafe"));
    assertEquals("Second", scrapped.action().currentSection());
    var retry = ReconditionerTransitions.resolve(config, locked,
        new EscalationResolution(1L, "RETRY_STEP", "reviewed"));
    var completed = submit(config, retry, true);
    assertEquals(null, completed.action().currentSection());
  }
  private WorkflowConfig config(String type, Boolean risk, Boolean fixable, String corrective, PhotoRequiredType photo) {
    return new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("inspection", "Inspection",
        type, true, 1, List.of(new WorkflowRuleConfig("check", type, "Check", "", risk, fixable, corrective, photo,
            null, false)))));
  }

  private State correct(WorkflowConfig config, State state) {
    return ReconditionerTransitions.submit(config, state, new StepSubmission(state.action().stepKey(), 1L,
        Map.of(state.action().rules().get(0).ruleKey(), false), null, null, state.action().actionRevision(), false, "CORRECT_AND_RETEST"));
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
  void pinnedResponsesSurviveRetryWithoutChangingOutcomeHandling() {
    var rule = new WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", true, null, null,
        null, "Call a technician");
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", List.of(rule))));
    var initial = ReconditionerTransitions.start("job", config);
    assertEquals("Call a technician", initial.action().rules().get(0).lockedOutcomeMessage());
    var locked = submit(config, initial, false);
    assertEquals(JobStatus.AWAITING_SUPERVISOR, locked.status());
    assertEquals("Call a technician", locked.action().rules().get(0).lockedOutcomeMessage());
    assertEquals(initial.action().rules(), locked.action().rules());
    assertThrows(IllegalStateException.class, () -> submit(config, locked, true));
    var retry = ReconditionerTransitions.resolve(config, locked, new EscalationResolution(1L, "RETRY_STEP", "reviewed"));
    assertEquals("Call a technician", retry.action().rules().get(0).lockedOutcomeMessage());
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
  void approvedActionUnacceptableResponsesRespectPolicyAndEvidence() {
    for (var response : List.of(UnacceptableOutcomeType.HOLD, UnacceptableOutcomeType.SCRAP, UnacceptableOutcomeType.REJECT)) {
      var rule = new WorkflowRuleConfig("repair", "APPROVED_ACTION", "Repair", "Replace seal", false, false, null,
          PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME, null, false);
      var config = new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("repair", "Repair", "APPROVED_ACTION", List.of(rule))));
      var start = ReconditionerTransitions.start("job", config);
      var missingPhoto = new StepSubmission("repair", 1L, Map.of("repair", false), null, null, 1L, false, response.name());
      assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, start, missingPhoto));
      var submission = new StepSubmission("repair", 1L, Map.of("repair", false), List.of("asset"), null, 1L, false, response.name());
      var next = ReconditionerTransitions.submit(config, start, submission);
      assertEquals(switch (response) { case HOLD -> JobStatus.ON_HOLD; case SCRAP -> JobStatus.SCRAPPED; default -> JobStatus.REJECTED; }, next.status());
      assertEquals(2, next.action().actionRevision());
      assertEquals(0, next.completed());
      assertEquals(JobStatus.ESCALATED, ReconditionerTransitions.submit(config, start,
          new StepSubmission("repair", 1L, Map.of("repair", false), List.of("asset"), null, 1L, false, "ESCALATE")).status());
      assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, start,
          new StepSubmission("repair", 1L, Map.of("repair", false), List.of("asset"), null, 1L, false, "INVALID")));
      assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, start,
          new StepSubmission("repair", 1L, Map.of("repair", false), List.of("asset"), null, 1L, false, "CORRECT_AND_RETEST")));
      assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, start,
          new StepSubmission("repair", 1L, Map.of("repair", false), List.of("asset"), null, 1L, false, null)));
    }
  }

  @Test
  void approvedActionHazardSafetyAndLockTakePrecedence() {
    for (int policy = 0; policy < 3; policy++) {
      var rule = new WorkflowRuleConfig("repair", "APPROVED_ACTION", "Repair", "", policy == 2, false, null, null,
          null, policy == 1);
      var config = new WorkflowConfig(1L, "1", List.of(new WorkflowSectionConfig("repair", "Repair", "APPROVED_ACTION", List.of(rule))));
      var start = ReconditionerTransitions.start("job", config);
      var next = ReconditionerTransitions.submit(config, start,
          new StepSubmission("repair", 1L, Map.of("repair", false), null, null, 1L, policy == 0, "HOLD"));
      assertEquals(policy == 2 ? JobStatus.AWAITING_SUPERVISOR : JobStatus.SAFETY_STOP, next.status());
    }
  }

  @Test
  void correctiveRetestAndCompletion() {
    WorkflowConfig config = config("INSPECTION_POINT", false, true, "Repair", null);
    State start = ReconditionerTransitions.start("job", config);
    assertEquals(true, start.action().rules().get(0).fixable());
    assertEquals("Repair", start.action().rules().get(0).correctiveAction());
    State corrective = correct(config, start);
    assertEquals("corrective-actions", corrective.action().stepKey());
    assertEquals("Repair", corrective.action().rules().get(0).description());
    assertThrows(IllegalArgumentException.class, () -> submit(config, corrective, false));
    assertThrows(IllegalArgumentException.class, () -> ReconditionerTransitions.submit(config, corrective,
        new StepSubmission(corrective.action().stepKey(), 1L, Map.of("corrective-fix-confirm", true),
            null, null, corrective.action().actionRevision(), false, "HOLD")));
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
    assertEquals(start.action().rules(), locked.action().rules());
    assertSame(locked, ReconditionerTransitions.resolve(config, locked, new EscalationResolution(1L, "RETRY_STEP", " ")));
    State retry = ReconditionerTransitions.resolve(config, locked, new EscalationResolution(1L, "RETRY_STEP", "checked"));
    assertEquals(JobStatus.IN_PROGRESS, retry.status());
    assertEquals(3, retry.action().actionRevision());
    State scrapped = ReconditionerTransitions.resolve(config, locked,
        new EscalationResolution(1L, "SCRAP_DEVICE", "unsafe"));
    assertEquals(JobStatus.SCRAPPED, scrapped.status());
    assertTrue(scrapped.action().rules().isEmpty());
    State complete = ReconditionerTransitions.resolve(config, locked, new EscalationResolution(1L, "UNLOCK_AND_PROCEED", "safe"));
    assertEquals(JobStatus.COMPLETED, complete.status());
    assertTrue(complete.action().rules().isEmpty());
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
  void fixableInspectionCanBeCorrectedWithoutInstructions() {
    WorkflowConfig config = config("INSPECTION_POINT", false, true, null, null);
    State corrective = correct(config, ReconditionerTransitions.start("job", config));
    assertEquals("corrective-actions", corrective.action().stepKey());
    assertEquals(JobStatus.COMPLETED, submit(config, submit(config, corrective, true), true).status());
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
    State repair = correct(fixable, ReconditionerTransitions.start("job", fixable));
    State retest = submit(fixable, repair, true);
    assertThrows(IllegalStateException.class, () -> submit(fixable, retest, false));
    assertEquals(JobStatus.COMPLETED, submit(fixable, retest, true).status());
  }
}