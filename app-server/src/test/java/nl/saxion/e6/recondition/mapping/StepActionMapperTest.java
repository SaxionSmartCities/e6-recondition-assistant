package nl.saxion.e6.recondition.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.workflow.StepAction;
import nl.saxion.e6.recondition.domain.workflow.StepRulePrompt;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class StepActionMapperTest {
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