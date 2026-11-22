package nl.saxion.e6.recondition.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import nl.saxion.e6.recondition.resource.v1.ConfigurationSetsResource;
import nl.saxion.e6.recondition.resource.v1.ConfigurationVersionsResource;
import org.junit.jupiter.api.Test;

class RestApplicationRegistrationTest {
  @Test
  void registersConfigurationWriteResources() {
    var resources = new RestApplication().getClasses();
    assertTrue(resources.contains(ConfigurationSetsResource.class));
    assertTrue(resources.contains(ConfigurationVersionsResource.class));
  }
}