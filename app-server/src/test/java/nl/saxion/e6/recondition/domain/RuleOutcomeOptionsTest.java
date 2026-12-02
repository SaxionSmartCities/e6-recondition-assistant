package nl.saxion.e6.recondition.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import nl.saxion.e6.recondition.domain.entity.Rule;
import org.junit.jupiter.api.Test;

class RuleOutcomeOptionsTest {
  @Test
  void ruleDoesNotExposeResponseDefaults() {
    var names = Arrays.stream(Rule.class.getMethods()).map(java.lang.reflect.Method::getName).toList();
    assertFalse(names.contains("outcomeOptionsFor"));
    assertFalse(names.contains("getUnacceptableOutcomeOptions"));
    assertFalse(names.contains("getAllowedUnacceptableResponses"));
  }
}
