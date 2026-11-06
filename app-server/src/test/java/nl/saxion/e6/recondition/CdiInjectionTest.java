package nl.saxion.e6.recondition;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.inject.Inject;
import jakarta.validation.Validator;
import nl.saxion.e6.recondition.config.Resources;
import org.jboss.weld.junit5.WeldInitiator;
import org.jboss.weld.junit5.WeldJunit5Extension;
import org.jboss.weld.junit5.WeldSetup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;

@ExtendWith(WeldJunit5Extension.class)
public class CdiInjectionTest {

  @WeldSetup
  public WeldInitiator weld = WeldInitiator.from(Resources.class).build();

  @Inject private Logger logger;
  @Inject private Validator validator;
  @Inject private ObjectMapper objectMapper;

  @Test
  public void testCdiInjection() {
    assertNotNull(logger, "Logger should be injected");
    assertNotNull(validator, "Validator should be injected");
    assertNotNull(objectMapper, "ObjectMapper should be injected");
    logger.info("Weld CDI injection test running successfully!");
  }
}
