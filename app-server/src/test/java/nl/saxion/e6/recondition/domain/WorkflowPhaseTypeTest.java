package nl.saxion.e6.recondition.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WorkflowPhaseTypeTest {
  @Test
  void mapsEveryPhaseToItsRuleType() {
    assertEquals(RuleType.SAFETY_GATE, WorkflowPhaseType.SAFETY_CHECK.getRuleType());
    assertEquals(RuleType.INSPECTION_POINT, WorkflowPhaseType.INSPECTION.getRuleType());
    assertEquals(RuleType.APPROVED_ACTION, WorkflowPhaseType.ACTION.getRuleType());
    assertEquals(3, WorkflowPhaseType.values().length);
  }
}