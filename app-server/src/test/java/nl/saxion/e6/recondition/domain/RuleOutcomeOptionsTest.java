package nl.saxion.e6.recondition.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashSet;
import java.util.Set;

import nl.saxion.e6.recondition.domain.entity.Rule;
import org.junit.jupiter.api.Test;

class RuleOutcomeOptionsTest {
  @Test
  void overridesAreDefensiveValidatedAndCanBeReset() {
    Rule rule = new Rule();
    rule.setRuleType(RuleType.INSPECTION_POINT);
    assertNull(rule.getUnacceptableResponseOverride());
    assertEquals(Set.of(rule.getUnacceptableOutcomeOptions()), rule.getAllowedUnacceptableResponses());
    var selected = new HashSet<>(Set.of(UnacceptableOutcomeType.REJECT));
    rule.setAllowedUnacceptableResponses(selected);
    selected.clear();
    assertEquals(Set.of(UnacceptableOutcomeType.REJECT), rule.getUnacceptableResponseOverride());
    assertThrows(UnsupportedOperationException.class, () -> rule.getUnacceptableResponseOverride().clear());
    assertThrows(IllegalArgumentException.class, () -> rule.setRuleType(RuleType.SAFETY_GATE));
    assertEquals(RuleType.INSPECTION_POINT, rule.getRuleType());
    assertThrows(IllegalArgumentException.class, () -> rule.setAllowedUnacceptableResponses(Set.of()));
    rule.setAllowedUnacceptableResponses(null);
    assertNull(rule.getUnacceptableResponseOverride());
    rule.setRuleType(RuleType.SAFETY_GATE);
    assertThrows(IllegalArgumentException.class, () -> rule.setAllowedUnacceptableResponses(Set.of(UnacceptableOutcomeType.REJECT)));
  }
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