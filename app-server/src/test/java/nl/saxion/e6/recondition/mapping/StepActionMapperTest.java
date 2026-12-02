package nl.saxion.e6.recondition.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.workflow.StepAction;
import nl.saxion.e6.recondition.domain.workflow.StepRulePrompt;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;
import nl.saxion.e6.recondition.service.ReconditionerTransitions;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class StepActionMapperTest {
  @Test
  void lockedActionSurvivesSerializationAndMapsPinnedResponses() throws Exception {
    var rule = new WorkflowRuleConfig("failed", "SAFETY_GATE", "Safety check", "Details",
        true, null, null, null, "Contact support");
    var config = new WorkflowConfig(1L, "1", List.of(
        new WorkflowSectionConfig("safety", "Safety", "SAFETY_GATE", List.of(rule))));
    var initial = ReconditionerTransitions.start("job", config);
    var locked = ReconditionerTransitions.submit(config, initial,
        new StepSubmission("safety", 1L, Map.of("failed", true), null, null, initial.action().actionRevision()));
    var objectMapper = new ObjectMapper();
    var restored = objectMapper.readValue(objectMapper.writeValueAsString(locked.action()), StepAction.class);
    assertEquals(locked.action(), restored);
    var mapper = Mappers.getMapper(StepActionMapper.class);
    var field = mapper.getClass().getDeclaredField("stepRulePromptMapper");
    field.setAccessible(true);
    field.set(mapper, Mappers.getMapper(StepRulePromptMapper.class));
    var mapped = objectMapper.valueToTree(mapper.map(restored));
    assertEquals("safety", mapped.path("currentSectionKey").textValue());
    assertEquals("Safety", mapped.path("currentSection").textValue());
    var json = mapped.path("rules").get(0);
    assertEquals("failed", json.path("ruleKey").textValue());
    assertEquals("Contact support", json.path("lockedOutcomeMessage").textValue());
    assertFalse(json.has("allowedUnacceptableResponses"));
  }
  @Test
  void mapsTypedRuleFieldsToJson() throws Exception {
    var mapper = Mappers.getMapper(StepActionMapper.class);
    var field = mapper.getClass().getDeclaredField("stepRulePromptMapper");
    field.setAccessible(true);
    field.set(mapper, Mappers.getMapper(StepRulePromptMapper.class));
    var prompt = new StepRulePrompt("check", "INSPECTION_POINT", "Check", "Details",
        true, true, "Repair", PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME);
    var action = new StepAction("job", "step", "Step", "Instructions", "CHECKLIST",
        true, false, List.of(prompt), JobStatus.IN_PROGRESS, null, 1L);
    var json = new ObjectMapper().valueToTree(mapper.map(action)).path("rules").get(0);
    assertTrue(json.path("lockJobOnUnacceptableOutcome").booleanValue());
    assertFalse(json.has("riskAction"));
    assertTrue(json.path("fixable").isBoolean());
    assertTrue(json.path("fixable").booleanValue());
    assertEquals("Repair", json.path("correctiveAction").textValue());
    assertEquals("ON_UNACCEPTABLE_OUTCOME", json.path("photoRequired").textValue());
    assertFalse(json.has("allowedUnacceptableResponses"));
    assertFalse(json.has("metadata"));
  }
}