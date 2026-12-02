package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class RuleTypeDefaultsResourceTest {
  @Test
  void defaultsEndpointIsNotExposed() {
    assertFalse(Arrays.stream(RulesResource.class.getMethods())
        .anyMatch(method -> method.getName().equals("listRuleTypeUnacceptableResponseDefaults")));
  }
}
