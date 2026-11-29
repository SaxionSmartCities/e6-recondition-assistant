package nl.saxion.e6.recondition.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import nl.saxion.e6.recondition.domain.entity.Rule;
import org.junit.jupiter.api.Test;

class RuleOutcomeOptionsTest {
  @Test
  void returnsOptionsForEachRuleType() {
    Rule rule = new Rule();
    assertArrayEquals(new UnacceptableOutcomeType[0], rule.getUnacceptableOutcomeOptions());

    rule.setRuleType(RuleType.SAFETY_GATE);
    assertArrayEquals(
        new UnacceptableOutcomeType[] {
          UnacceptableOutcomeType.ESCALATE, UnacceptableOutcomeType.HOLD, UnacceptableOutcomeType.SCRAP
        },
        rule.getUnacceptableOutcomeOptions());

    rule.setRuleType(RuleType.INSPECTION_POINT);
    assertArrayEquals(
        new UnacceptableOutcomeType[] {
          UnacceptableOutcomeType.ESCALATE,
          UnacceptableOutcomeType.SCRAP,
          UnacceptableOutcomeType.CORRECT_AND_RETEST,
          UnacceptableOutcomeType.HOLD,
          UnacceptableOutcomeType.REJECT
        },
        rule.getUnacceptableOutcomeOptions());

    rule.setRuleType(RuleType.APPROVED_ACTION);
    UnacceptableOutcomeType[] expected = {
      UnacceptableOutcomeType.ESCALATE,
      UnacceptableOutcomeType.HOLD,
      UnacceptableOutcomeType.REJECT,
      UnacceptableOutcomeType.SCRAP
    };
    assertArrayEquals(expected, rule.getUnacceptableOutcomeOptions());
    rule.getUnacceptableOutcomeOptions()[0] = UnacceptableOutcomeType.SCRAP;
    assertArrayEquals(expected, rule.getUnacceptableOutcomeOptions());
  }
}